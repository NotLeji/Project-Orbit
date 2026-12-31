package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.ProjectEntityRenderer;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.ProjectControllerContext;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.hand.PovHandPicking;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.ValueOnionSkin;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import java.util.List;
import java.util.Map;

public class ProjectEditorController extends BaseProjectController
{
    public UIProjectController controller;

    private int lastTick;
    private boolean fractionalPreview;

    /**
     * Resolves preview interpolation so stopped timelines never leak raw world tickDelta
     * into form tracks or entity lerping (even when Freeze when paused is turned off).
     */
    public static float resolvePreviewTransition(boolean controllingCurrent, boolean running, boolean playing, float runnerTransition, float rawTransition, float pausedTransition)
    {
        if (controllingCurrent)
        {
            return running ? runnerTransition : rawTransition;
        }

        return running && playing ? runnerTransition : pausedTransition;
    }


    public ProjectEditorController(Project film, UIProjectController controller)
    {
        super(film);

        this.controller = controller;
    }

    @Override
    public Map<String, Integer> getActors()
    {
        return this.controller.getActors();
    }

    @Override
    public int getTick()
    {
        return this.controller.panel.getCursor();
    }

    @Override
    protected void updateEntities(int ticks)
    {
        ticks = this.getTick() + (this.controller.panel.getRunner().isRunning() ? 1 : 0);

        super.updateEntities(ticks);

        this.lastTick = ticks;
    }

    @Override
    protected void updateEntityAndForm(IEntity entity, int tick)
    {
        boolean isPlaying = this.controller.isPlaying();
        boolean isActor = !(entity instanceof MCEntity);

        if (isPlaying && isActor)
        {
            super.updateEntityAndForm(entity, tick);
        }
    }

    @Override
    protected void applyReplay(Character replay, int ticks, IEntity entity)
    {
        List<String> groups = this.controller.getRecordingGroups();
        boolean isPlaying = this.controller.isPlaying();
        boolean isActor = !(entity instanceof MCEntity);

        if (entity != this.controller.getControlled() || (this.controller.isRecording() && this.controller.getRecordingCountdown() <= 0 && groups != null))
        {
            replay.keyframes.apply(ticks, entity, entity == this.controller.getControlled() ? groups : null);
            LookTrack.applyLiveLookAt(replay, this.replays(), ticks, entity, entity == this.controller.getControlled() ? groups : null);
            replay.applyClientActions(ticks, entity, this.film);
        }

        if (entity == this.controller.getControlled() && this.controller.isRecording() && this.controller.panel.getRunner().isRunning())
        {
            replay.keyframes.record(this.controller.panel.getCursor(), entity, groups);
        }

        boolean running = this.controller.panel.getRunner().isRunning();

        ticks = this.getTick() + (running ? 1 : 0);

        /* Special pausing logic: always snap prev* when the runner is stopped so
         * CharacterKeyframes.apply's x(tick - 1) never renders at lerp(prev, cur, 0F),
         * even when Freeze when paused is turned off. */
        if (!running && isActor)
        {
            entity.setPrevX(entity.getX());
            entity.setPrevY(entity.getY());
            entity.setPrevZ(entity.getZ());
            entity.setPrevYaw(entity.getYaw());
            entity.setPrevHeadYaw(entity.getHeadYaw());
            entity.setPrevBodyYaw(entity.getBodyYaw());
            entity.setPrevPitch(entity.getPitch());

            if (!isPlaying)
            {
                /* Signed, not absolute: only a forward jump has intermediate ticks to replay. This loop is
                 * the only thing that grows an actor age while the film is paused, so it IS the simulation
                 * clock here - taking the absolute value made a backward scrub advance physics FORWARD by
                 * the distance scrubbed, and every scrub back lurched the chains. */
                int diff = ticks - this.lastTick;

                while (diff > 0)
                {
                    entity.update();

                    if (entity.getForm() != null)
                    {
                        entity.getForm().update(entity);
                    }

                    diff -= 1;
                }
            }
        }
    }

    @Override
    protected float getTransition(IEntity entity, float transition)
    {
        boolean controllingCurrent = this.isCurrent(entity) && this.controller.isControlling();
        boolean running = this.controller.panel.isRunning();
        boolean playing = this.controller.isPlaying();

        return resolvePreviewTransition(
            controllingCurrent,
            running,
            playing,
            this.controller.panel.getRunner().getTransition(transition),
            transition,
            this.controller.panel.getRunner().getTransition(0F)
        );
    }

    @Override
    public void startRenderFrame(float transition)
    {
        boolean fractional = this.controller.panel.getRunner().getTransition(0F) != 0F;

        if (this.film != null && !this.controller.isPlaying() && (fractional || this.fractionalPreview))
        {
            /* Seeking inside one tick does not advance the simulation. Sample the actor's
             * movement as well as its form on every frame, without replaying actions. */
            List<Character> replays = this.film.replays.getList();

            for (int i = 0; i < replays.size(); i++)
            {
                Character replay = replays.get(i);
                IEntity entity = this.entities.get(replay.getId());

                if (entity != null && entity != this.controller.getControlled() && this.canUpdate(i, replay, entity, UpdateMode.PROPERTIES))
                {
                    float tick = replay.getTick(this.getTick()) + this.getTransition(entity, transition);

                    replay.keyframes.apply(tick, entity);
                    entity.setPrevX(entity.getX());
                    entity.setPrevY(entity.getY());
                    entity.setPrevZ(entity.getZ());
                    entity.setPrevYaw(entity.getYaw());
                    entity.setPrevHeadYaw(entity.getHeadYaw());
                    entity.setPrevBodyYaw(entity.getBodyYaw());
                    entity.setPrevPitch(entity.getPitch());
                }
            }
        }

        this.fractionalPreview = fractional;
        super.startRenderFrame(transition);
    }

    @Override
    protected boolean canUpdate(int i, Character replay, IEntity entity, UpdateMode updateMode)
    {
        int mode = this.controller.getRenderPovMode();

        return super.canUpdate(i, replay, entity, updateMode)
            || (mode != UIProjectController.CAMERA_MODE_FIRST_PERSON && mode != UIProjectController.CAMERA_MODE_POV)
            || !this.isCurrent(entity)
            || !this.controller.isRenderOrbitEnabled();
    }

    @Override
    public boolean protectsFromEvaluationBudget(Character replay, IEntity entity)
    {
        /* The controlled actor is driven by the player, and while recording by the recorder's
         * keyframe sampling. The selected replay(s) in the editor (which Orbit View or mass-move
         * follow) and paused timeline scrubs must also keep evaluating so they never freeze out of sight. */
        return this.controller.isRecording()
            || entity == this.controller.getControlled()
            || entity == this.controller.getCurrentEntity()
            || this.controller.isReplaySelected(replay)
            || (this.getTick() != this.lastTick && !this.controller.isPlaying());
    }

    @Override
    protected void renderEntity(WorldRenderContext context, Character replay, IEntity entity)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            super.renderEntity(context, replay, entity);

            return;
        }

        boolean current = this.isCurrent(entity);
        PovVisibility visibility = this.resolvePovVisibility(replay, entity, this.controller.getRenderSlot());

        if (visibility.firstPersonModel())
        {
            try (PovFirstPersonModel.Scope ignored = PovFirstPersonModel.suppressHead(entity.getForm()))
            {
                super.renderEntity(context, replay, entity);
            }
        }
        else if (!visibility.hidden())
        {
            super.renderEntity(context, replay, entity);
        }
        else if (visibility.renderWorldHands())
        {
            float tickDelta = context.tickCounter().getTickDelta(false);
            float cursor = PovPlaybackContext.getRunnerCursor(this.controller.panel.getRunner(), tickDelta);
            float transition = entity == this.controller.getControlled()
                ? this.getTransition(entity, tickDelta)
                : cursor - (int) Math.floor(cursor);
            PovClip activeClip = visibility.activeClip();
            boolean handsActive = PovHandRenderer.areHandsActive(activeClip, replay, cursor);
            boolean cameraShake = activeClip == null || activeClip.cameraShake.get();

            if (handsActive)
            {
                boolean captureGizmo = current
                    && !this.controller.panel.recorder.isRecording()
                    && this.controller.isRenderingFocusedPane();
                Matrix4f gizmoView = captureGizmo
                    ? new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.matrixStack().peek().getPositionMatrix())
                    : null;

                PovHandRenderer.renderWorldSpace(
                    context,
                    replay,
                    entity,
                    replay.getTick(cursor),
                    transition,
                    !this.controller.isPlaying(),
                    cameraShake,
                    null,
                    captureGizmo ? (baseMatrix) -> PovHandPicking.captureWorldVisualGizmo(this.controller.panel, gizmoView, baseMatrix) : null
                );
            }
        }

        boolean isPlaying = this.controller.isPlaying();
        int ticks = replay.getTick(this.getTick());
        ValueOnionSkin onionSkin = this.controller.getOnionSkin();
        BaseValue value = replay.properties.get(onionSkin.group.get());

        if (value == null)
        {
            value = replay.properties.get("pose");
        }

        if (value instanceof KeyframeChannel<?> pose && entity instanceof StubEntity)
        {
            boolean canRender = onionSkin.enabled.get();

            if (!onionSkin.all.get())
            {
                canRender = canRender && current;
            }

            if (canRender)
            {
                KeyframeSegment<?> segment = pose.findSegment(ticks);

                if (segment != null)
                {
                    BBSProfiler.begin(BBSProfiler.Timer.ONION);
                    this.renderOnion(replay, pose.getKeyframes().indexOf(segment.a), -1, pose, onionSkin.preColor.get(), onionSkin.preFrames.get(), context, isPlaying, entity);
                    this.renderOnion(replay, pose.getKeyframes().indexOf(segment.b), 1, pose, onionSkin.postColor.get(), onionSkin.postFrames.get(), context, isPlaying, entity);
                    BBSProfiler.end(BBSProfiler.Timer.ONION);

                    float tick = ticks + this.getTransition(entity, context.tickCounter().getTickDelta(false));
                    replay.keyframes.apply(isPlaying ? ticks : tick, entity);
                    LookTrack.applyLiveLookAt(replay, this.replays(), isPlaying ? this.getTick() : this.getTick() + this.getTransition(entity, context.tickCounter().getTickDelta(false)), entity, null);
                    Form form = entity.getForm();
                    replay.properties.applyProperties(form, tick);

                    /* Back on the current tick after the onion excursion. */
                    RenderFrame.invalidate();

                    if (!isPlaying)
                    {
                        entity.setPrevX(entity.getX());
                        entity.setPrevY(entity.getY());
                        entity.setPrevZ(entity.getZ());
                        entity.setPrevYaw(entity.getYaw());
                        entity.setPrevHeadYaw(entity.getHeadYaw());
                        entity.setPrevBodyYaw(entity.getBodyYaw());
                        entity.setPrevPitch(entity.getPitch());
                    }
                }
            }
        }
    }

    private void renderOnion(Character replay, int index, int direction, KeyframeChannel<?> pose, int color, int frames, WorldRenderContext context, boolean isPlaying, IEntity entity)
    {
        List<? extends Keyframe<?>> keyframes = pose.getKeyframes();
        float alpha = Colors.getA(color);

        for (; CollectionUtils.inRange(keyframes, index) && frames > 0; index += direction)
        {
            Keyframe<?> keyframe = keyframes.get(index);

            if (keyframe.getTick() == this.getTick())
            {
                continue;
            }

            int tick1 = (int) keyframe.getTick();
            replay.keyframes.apply(tick1, entity);
            LookTrack.applyLiveLookAt(replay, this.replays(), tick1, entity, null);
            float tick = (int) keyframe.getTick();
            Form form = entity.getForm();
            replay.properties.applyProperties(form, tick);

            /* This pass re-poses the live entity for another tick; whatever the frame cache
             * holds for it no longer describes what is about to render. */
            RenderFrame.invalidate();

            ProjectEntityRenderer.renderEntity(ProjectControllerContext.instance
                .setup(this.getEntities(), entity, replay, context)
                .color(Colors.setA(color, alpha))
                .transition(0F));

            frames -= 1;
            alpha *= alpha;
        }
    }

    @Override
    protected ProjectControllerContext getFilmControllerContext(WorldRenderContext context, Character replay, IEntity entity)
    {
        boolean recording = this.controller.panel.recorder.isRecording();

        /* One question, asked once. The gizmo only ever belongs to the replay being edited,
         * and only on the focused dual-preview pane so the unfocused pane never overwrites
         * Gizmo.INSTANCE or draws a stray gizmo. When multiple replays are edited together
         * at root level, UIFilmController renders one shared gizmo at the group centroid. */
        ProjectTarget target = this.isCurrent(entity) && !recording && this.controller.isRenderingFocusedPane() && !this.controller.isMultiReplayRootEdit()
            ? this.controller.getEditTarget()
            : ProjectTarget.NONE;

        String aBone2 = replay.axesPreview.get() && !recording ? replay.axesPreviewBone.get() : null;

        return super.getFilmControllerContext(context, replay, entity)
            .transition(this.getTransition(entity, context.tickCounter().getTickDelta(false)))
            .gizmoTarget(target)
            /* The UI camera is copied later in the frame. Use the view that is
             * actually drawing this pass, before any actor transforms go on it. */
            .gizmoView(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.matrixStack().peek().getPositionMatrix()))
            .gizmoViewportHeight(this.controller.panel.preview.getViewport().h)
            .bone2(aBone2, TransformSpace.LOCAL);
    }

    boolean isReplayHiddenInFocusedPane(Character replay, IEntity entity)
    {
        if (replay == null || entity == null)
        {
            return false;
        }

        return this.resolvePovVisibility(replay, entity, this.controller.getFocusedPane()).hidden();
    }


    public boolean isWorldSpacePovHandsActiveInFocusedPane(Character replay, IEntity entity)
    {
        if (replay == null || entity == null)
        {
            return false;
        }

        PovVisibility visibility = this.resolvePovVisibility(replay, entity, this.controller.getFocusedPane());

        return visibility.renderWorldHands() && PovHandRenderer.areHandsActive(visibility.activeClip(), replay, this.getTick());
    }


    private PovVisibility resolvePovVisibility(Character replay, IEntity entity, int slot)
    {
        boolean current = this.isCurrent(entity);
        int mode = this.controller.getPaneMode(slot);
        int tick = this.getTick();
        boolean clipHidesReplay = PovCameraClips.shouldHideReplay(this.film, replay, tick);
        boolean hideFirstPerson = mode == UIProjectController.CAMERA_MODE_FIRST_PERSON && current;
        boolean hidePovMode = mode == UIProjectController.CAMERA_MODE_POV && current;
        boolean hideSelectedPov = hideFirstPerson || hidePovMode;
        boolean hideClipPov = mode == UIProjectController.CAMERA_MODE_CAMERA && clipHidesReplay;
        boolean hideDualPov = false;
        PovClip activeClip = null;

        if (!hideSelectedPov && !hideClipPov && BBSRendering.isDualPreviewActive())
        {
            int otherSlot = slot == 0 ? 1 : 0;
            int otherMode = this.controller.getPaneMode(otherSlot);

            hideDualPov = DualPreviewLayout.shouldHideDualPovReplay(true, otherMode, clipHidesReplay, current);

            if (hideDualPov && this.film != null)
            {
                PovClip candidate = PovCameraClips.getActivePovClip(this.film.camera, tick);

                if (otherMode == UIProjectController.CAMERA_MODE_CAMERA
                    || (candidate != null && PovCameraClips.resolveReplay(this.film, candidate) == replay))
                {
                    activeClip = candidate;
                }
            }
        }

        boolean firstPersonModel = false;

        if (hideClipPov || hidePovMode)
        {
            activeClip = PovFirstPersonModel.resolveActiveEditorClip(this.controller.panel, this.film, replay, tick);
        }

        if ((hideClipPov || hideDualPov || hidePovMode) && activeClip != null)
        {
            if (PovFirstPersonModel.isFirstPersonModelActive(activeClip, tick - activeClip.tick.get(), replay, replay.getTick(tick)))
            {
                firstPersonModel = true;
            }
        }

        boolean hidden = !firstPersonModel && (hideSelectedPov || hideClipPov || hideDualPov);
        boolean renderWorldHands = hidden && (hidePovMode || hideClipPov || hideDualPov);

        return new PovVisibility(firstPersonModel, hidden, renderWorldHands, activeClip);
    }


    private boolean isCurrent(IEntity entity)
    {
        return entity == this.controller.getCurrentEntity();
    }


    private record PovVisibility(boolean firstPersonModel, boolean hidden, boolean renderWorldHands, PovClip activeClip)
    {}
}
