package mchorse.bbs_mod.ui.film.controller;

import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Function;
import mchorse.bbs_mod.api.client.editor.ProjectEditorTool;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.systems.RenderSystem;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.render.GizmoPass;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.pov.camera.PovCameraMode;
import mchorse.bbs_mod.pov.hand.PovHandPicking;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.settings.values.ui.ValueOnionSkin;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.PreviewHud;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.CharacterMultiTransform;
import mchorse.bbs_mod.ui.film.replays.UICharacterList;
import mchorse.bbs_mod.ui.film.replays.UICharacterPropTransform;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditorUtils;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.UIChoiceMenu;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.RayTracing;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

public class UIProjectController extends UIElement implements GizmoViewport
{
    private static final List<Function<UIProjectController, ProjectEditorTool>> TOOL_FACTORIES = new ArrayList<>();
    private final List<ProjectEditorTool> addonTools = new ArrayList<>();

    public static void registerTool(Function<UIProjectController, ProjectEditorTool> factory)
    {
        TOOL_FACTORIES.add(Objects.requireNonNull(factory));
    }

    public static final int CAMERA_MODE_CAMERA = 0;
    public static final int CAMERA_MODE_FREE = 1;
    public static final int CAMERA_MODE_ORBIT = 2;
    public static final int CAMERA_MODE_FIRST_PERSON = 3;
    public static final int CAMERA_MODE_THIRD_PERSON_BACK = 4;
    public static final int CAMERA_MODE_THIRD_PERSON_FRONT = 5;
    public static final int CAMERA_MODE_POV = 6;
    public static final int MODE_COUNT = 7;

    public final UIProjectPanel panel;

    public ProjectEditorController editorController;
    private Map<String, Integer> actors;

    /* Character control */
    private IEntity controlled;

    /** Keying the replay by hand at the cursor. */
    public final ProjectKeyframeInsertion keyframes = new ProjectKeyframeInsertion(this);

    /** Whose motion path stays on screen regardless of the selection. */
    public final MotionPathPin motionPathPin = new MotionPathPin(this);

    /** Extra tracked bones whose motion paths render alongside the main one. */
    public final MotionPathBones motionPathBones = new MotionPathBones();

    /** What the editor draws over the preview. */
    private final ProjectControllerHud hud = new ProjectControllerHud(this);

    /** The mouse while an actor is driven by hand: look around, or a gamepad stick. */
    public final ActorMouseControl mouse = new ActorMouseControl();

    /* Recording state */
    private IEntity previousEntity;
    private Form playerForm;
    private boolean instantKeyframes;

    /** Shooting a take: the countdown, what is being written, and how it is committed. */
    public final ProjectRecordingController recorder = new ProjectRecordingController(this);

    /* Replay and group picking */
    private final GizmoInteraction gizmo = new GizmoInteraction(this);

    /** The pick buffer the viewport is hit-tested against, and what it currently reports. */
    public final ProjectStencilPicker picker = new ProjectStencilPicker(this);

    /** Rubber-band box selection for replays in the viewport while in the Replay Editor tab. */
    public final CharacterViewportMarquee marquee = new CharacterViewportMarquee(this);

    /** Axiom-style cursor raycast replay placement. */
    public final CharacterPlacementTool placement = new CharacterPlacementTool(this);

    public OrbitProjectCameraController orbit;
    public final OrbitViewGizmo orbitGizmo = new OrbitViewGizmo(this);
    private final PreviewPaneState[] panes = new PreviewPaneState[2];
    private int focusedPane;
    private boolean secondaryModeConfigured;
    private int pov;
    private boolean paused;

    private WorldRenderContext worldRenderContext;

    public UIProjectController(UIProjectPanel panel)
    {
        this.panel = panel;

        int initialMode = Math.floorMod(BBSSettings.editorCameraMode.get(), MODE_COUNT);

        this.panes[0] = new PreviewPaneState(this, initialMode);
        this.panes[1] = new PreviewPaneState(this, DualPreviewLayout.defaultSecondaryMode(initialMode));
        this.orbit = this.panes[0].orbit;
        this.setPov(initialMode);

        IKey category = UIKeys.FILM_CONTROLLER_KEYS_CATEGORY;

        Supplier<Boolean> hasActor = () -> this.getCurrentEntity() != null;
        Supplier<Boolean> hasTwoOrMoreReplays = () -> this.panel.getData() != null && this.panel.getData().replays.getList().size() >= 2;

        this.keys().register(Keys.FILM_CONTROLLER_START_RECORDING, this::pickRecording).active(() -> !this.placement.isActive() && hasActor.get()).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_INSERT_FRAME, () ->
        {
            this.keyframes.insertFrame();
            UIUtils.playClick();
        }).active(hasActor).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_CONTROL, this::toggleControl).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_ORBIT_MODE, this::toggleOrbitMode).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TELEPORT_ORBIT, this::teleportOrbitPivotToReplay).strict().active(() -> this.getPovMode() == CAMERA_MODE_ORBIT).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_ATTACH_ORBIT, () ->
        {
            this.toggleOrbitAttachment();
            UIUtils.playClick();
        }).strict().active(() -> this.getPovMode() == CAMERA_MODE_ORBIT).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_ORTHO, () ->
        {
            this.orbit.toggleOrtho();
            UIUtils.playClick();
        }).strict().active(() -> this.getPovMode() == CAMERA_MODE_ORBIT).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_REPLAY_MENU, this::toggleReplayMenu).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_MOVE_REPLAY_TO_CURSOR, () ->
        {
            Area area = this.panel.preview.getViewport();
            UIContext context = this.getContext();
            World world = MinecraftClient.getInstance().world;
            Camera camera = this.panel.getCamera();

            Vector3f rayOffset = new Vector3f();
            Vector3f rayDirection = camera.getMouseRay(context.mouseX, context.mouseY, area.x, area.y, area.w, area.h, rayOffset);

            HitResult result = RayTracing.rayTrace(
                world,
                RayTracing.fromVector3d(new Vector3d(camera.position).add(rayOffset.x, rayOffset.y, rayOffset.z)),
                RayTracing.fromVector3f(rayDirection),
                512F
            );

            if (result.getType() == HitResult.Type.BLOCK)
            {
                this.panel.replayEditor.moveReplay(result.getPos().x, result.getPos().y, result.getPos().z);
            }
        }).active(hasActor).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_RESTART_ACTIONS, this.panel::restartActions).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_ONION_SKIN, () ->
        {
            this.getOnionSkin().enabled.toggle();

            UIUtils.playClick();
        }).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_MOTION_PATH, () ->
        {
            this.getMotionPath().enabled.toggle();

            UIUtils.playClick();
        }).strict().active(() -> !this.panel.hasSelectedClip()).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_MOTION_PATH_PIN, () ->
        {
            this.motionPathPin.toggle();

            UIUtils.playClick();
        }).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_OPEN_REPLAYS, () ->
        {
            this.panel.showPanel(this.panel.replayEditor);
        }).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_PLACEMENT, this.panel::togglePlacementEditor).active(() -> this.panel.getData() != null && !this.panel.isFlying()).category(category);
        this.keys().register(Keys.FILM_PLACEMENT_ROTATE_CW, () -> this.placement.stepRotate(true)).active(this.placement::isActive).category(category);
        this.keys().register(Keys.FILM_PLACEMENT_ROTATE_CCW, () -> this.placement.stepRotate(false)).active(this.placement::isActive).category(category);
        this.keys().register(Keys.FILM_PLACEMENT_BRUSH_DEC, () -> this.placement.adjustBrushSize(-0.5F)).active(this.placement::isActive).category(category);
        this.keys().register(Keys.FILM_PLACEMENT_BRUSH_INC, () -> this.placement.adjustBrushSize(0.5F)).active(this.placement::isActive).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_PREV_REPLAY, () -> this.switchReplay(-1)).active(hasTwoOrMoreReplays).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_NEXT_REPLAY, () -> this.switchReplay(1)).active(hasTwoOrMoreReplays).category(category);

        for (var factory : TOOL_FACTORIES)
        {
            var tool = Objects.requireNonNull(factory.apply(this));
            this.addonTools.add(tool);
            this.add(tool);
        }

        this.noCulling();
    }

    private void switchReplay(int direction)
    {
        List<Character> list = this.panel.getData().replays.getList();

        int index = list.indexOf(this.getReplay());
        int newIndex = MathUtils.cycler(index + direction, list);
        Character replay = list.get(newIndex);

        this.panel.replayEditor.setReplay(replay);
        UIUtils.playClick();
    }

    public boolean isInstantKeyframes()
    {
        return this.instantKeyframes;
    }

    public void toggleInstantKeyframes()
    {
        this.instantKeyframes = !this.instantKeyframes;
    }

    public boolean isPaused()
    {
        return this.paused;
    }

    public void setPaused(boolean paused)
    {
        this.paused = paused;
    }

    void toggleMousePointer(boolean disable)
    {
        ActorMouseControl.togglePointer(disable);
    }

    public ValueOnionSkin getOnionSkin()
    {
        return BBSSettings.editorOnionSkin;
    }

    public ValueMotionPath getMotionPath()
    {
        return BBSSettings.editorMotionPath;
    }

    /** The replay whose motion path is currently shown (pinned if any, otherwise selected). */
    public Character getMotionPathReplay()
    {
        return this.motionPathPin.isPinned() ? this.motionPathPin.getReplay() : this.getReplay();
    }

    /**
     * A motion path target pinned so it keeps showing regardless of what's
     * selected. When nothing is pinned the path follows the selection (the
     * selected replay's bone, or its root coordinates). The pinned replay is
     * held live (not by id), so it self-clears once the replay is gone.
     */
    int getTick()
    {
        return this.panel.getCursor();
    }

    Character getReplay()
    {
        return this.panel.replayEditor.getReplay();
    }

    int getCurrentReplayIndex()
    {
        if (this.panel.getData() == null)
        {
            return -1;
        }

        Character replay = this.getReplay();

        return replay == null ? -1 : this.panel.getData().replays.getList().indexOf(replay);
    }

    public StencilFormFramebuffer getStencil()
    {
        return this.picker.getStencil();
    }

    /** The world render pass in progress, for the companions that draw inside it. */
    WorldRenderContext worldRenderContext()
    {
        return this.worldRenderContext;
    }

    GizmoInteraction gizmo()
    {
        return this.gizmo;
    }

    public IEntity getCurrentEntity()
    {
        Character replay = this.getReplay();

        return replay == null ? null : this.getEntities().get(replay.getId());
    }


    public List<Character> getSelectedReplays()
    {
        if (this.panel == null || this.panel.replayEditor == null || this.panel.replayEditor.replaysList == null)
        {
            return Collections.emptyList();
        }

        return this.panel.replayEditor.replaysList.replays.getSelectedReplays();
    }


    public boolean isReplaySelected(Character replay)
    {
        if (replay == null || this.panel == null || this.panel.replayEditor == null || this.panel.replayEditor.replaysList == null)
        {
            return false;
        }

        return this.panel.replayEditor.replaysList.replays.isReplaySelected(replay);
    }


    /**
     * Whether {@code replay} is enabled, has a live entity, and is visible in the focused pane.
     */
    boolean isReplayLiveInFocusedPane(Character replay, IEntity entity)
    {
        if (replay == null || entity == null || !replay.enabled.get())
        {
            return false;
        }

        return this.editorController == null || !this.editorController.isReplayHiddenInFocusedPane(replay, entity);
    }


    /**
     * Whether two or more selected replays are currently enabled and visible in the focused pane.
     */
    public boolean hasMultipleLiveSelectedReplays()
    {
        List<Character> selected = this.getSelectedReplays();

        if (selected.size() < 2)
        {
            return false;
        }

        int liveCount = 0;

        for (Character replay : selected)
        {
            IEntity entity = this.getEntities().get(replay.getId());

            if (this.isReplayLiveInFocusedPane(replay, entity))
            {
                liveCount += 1;

                if (liveCount >= 2)
                {
                    return true;
                }
            }
        }

        return false;
    }


    /**
     * Whether the editor is currently editing the root placement of two or more live replays
     * simultaneously, which moves the ROOT gizmo to their shared centroid.
     */
    public boolean isMultiReplayRootEdit()
    {
        return this.getEditTarget().is(ProjectTarget.Kind.ROOT) && this.hasMultipleLiveSelectedReplays();
    }


    public Vector3d getMultiReplayCentroid(float transition)
    {
        List<Character> selected = this.getSelectedReplays();
        List<Vector3d> positions = new ArrayList<>();

        for (Character replay : selected)
        {
            IEntity entity = this.getEntities().get(replay.getId());

            if (this.isReplayLiveInFocusedPane(replay, entity))
            {
                positions.add(new Vector3d(
                    Lerps.lerp(entity.getPrevX(), entity.getX(), transition),
                    Lerps.lerp(entity.getPrevY(), entity.getY(), transition),
                    Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition)
                ));
            }
        }

        return positions.isEmpty() ? null : CharacterMultiTransform.computeCentroid(positions);
    }


    public void clearPickCache()
    {
        this.picker.clearCache();
    }

    public int getPovMode()
    {
        return this.getPaneMode(this.getFocusedPane());
    }


    public int getFocusedPane()
    {
        return BBSRendering.isDualPreviewActive() ? this.focusedPane : 0;
    }


    public void setFocusedPane(int slot)
    {
        int target = DualPreviewLayout.clampSlot(slot);

        if (this.focusedPane == target)
        {
            return;
        }

        this.panes[this.focusedPane].setMode(this.pov);
        this.focusedPane = target;
        this.orbit = this.panes[target].orbit;
        this.pov = this.panes[target].pov;
        this.panes[target].setMode(this.pov);
        Gizmo.INSTANCE.forgetPlacement();
        GizmoPass.clearPending();
        this.picker.clearCache();
    }


    public void restoreSecondaryMode(int mode)
    {
        if (mode >= 0)
        {
            int wrapped = Math.floorMod(mode, MODE_COUNT);

            this.panes[1].setMode(wrapped);
            this.secondaryModeConfigured = true;
        }
        else
        {
            this.secondaryModeConfigured = false;
        }
    }


    public void ensureSecondaryPaneInitialized()
    {
        int secondaryMode = DualPreviewLayout.resolveSecondaryMode(this.panes[0].pov, this.panes[1].pov, this.secondaryModeConfigured);

        this.panes[1].setMode(secondaryMode);
        this.secondaryModeConfigured = true;
    }


    public int getPaneMode(int slot)
    {
        int clamped = DualPreviewLayout.clampSlot(slot);

        return clamped == this.focusedPane ? this.pov : this.panes[clamped].pov;
    }


    public void setPaneMode(int slot, int mode)
    {
        int clamped = DualPreviewLayout.clampSlot(slot);
        int wrapped = Math.floorMod(mode, MODE_COUNT);
        PreviewPaneState pane = this.panes[clamped];

        pane.setMode(wrapped);

        if (wrapped == CAMERA_MODE_FREE)
        {
            pane.hasFreeCamera = false;
        }

        if (clamped == this.focusedPane)
        {
            this.pov = wrapped;
        }

        if (clamped == 0)
        {
            BBSSettings.editorCameraMode.set(wrapped);
        }
        else
        {
            this.secondaryModeConfigured = true;

            if (this.panel.getData() != null)
            {
                this.panel.getData().dualPreviewSecondaryMode.set(wrapped);
            }
        }
    }


    public int getRenderSlot()
    {
        return BBSRendering.getActivePreviewSlot();
    }


    public int getRenderPovMode()
    {
        return this.getPaneMode(this.getRenderSlot());
    }


    public boolean isRenderOrbitEnabled()
    {
        return this.panes[this.getRenderSlot()].orbit.enabled;
    }


    public boolean isRenderingFocusedPane()
    {
        return !BBSRendering.isDualPreviewActive() || this.getRenderSlot() == this.focusedPane;
    }


    public boolean shouldPreserveGizmoPlacement()
    {
        return DualPreviewLayout.shouldPreserveGizmoPlacement(
            BBSRendering.isDualPreviewActive(),
            this.getRenderSlot(),
            this.focusedPane,
            this.isCovered()
        );
    }


    public boolean zoomOrbitPane(int slot, double mouseWheel)
    {
        return this.panes[DualPreviewLayout.clampSlot(slot)].orbit.zoom(mouseWheel);
    }

    public void setPov(int pov)
    {
        /* Shift-cycling down from 0 (or a setting saved by an older build) may hand a value
         * outside 0..6; floorMod wraps it instead of letting -1 leak into the settings and
         * unlight every checkmark in the mode menu. */
        this.setPaneMode(this.getFocusedPane(), pov);
    }

    /**
     * Steps the mouse to that mode. Look mode needs the server to run the mod — it turns the
     * real player's head, and a vanilla server would fight the client over it — so off one the
     * walk skips straight to the first stick and says why.
     */
    void setMouseMode(int mode)
    {
        if (!ClientNetwork.isIsBBSModOnServer() && mode == 0)
        {
            mode = 1;

            this.getContext().notifyError(UIKeys.FILM_CONTROLLER_SERVER_WARNING);
        }

        this.mouse.setMode(mode, this.controlled);
    }

    public void createEntities()
    {
        /* Which replay is being puppeteered, noted before the stubs are thrown away. The map is
         * keyed by the replay's stable id, so the control can be handed to the same replay's new
         * body afterwards. Dropping it here instead - and stopping the take with it - was the
         * whole of «the control falls off by itself»: the stubs are rebuilt by things that have
         * nothing to do with the controlled replay, such as another replay's "enabled" toggle, an
         * undo, or the restart that scrubbing triggers. */
        String controlledKey = this.controlled == null ? null : CollectionUtils.getKey(this.getEntities(), this.controlled);

        this.editorController = new ProjectEditorController(this.panel.getData(), this);
        this.editorController.createEntities();

        Map<String, IEntity> entities = this.panel.getRunner().getContext().entities;

        entities.clear();
        entities.putAll(this.editorController.getEntities());

        this.restoreControl(controlledKey);
    }

    /**
     * Hand the control back to the rebuilt body of the replay it was on. Only a replay that is
     * gone or switched off leaves nothing to steer, and only then is the control let go &mdash;
     * along with the player's own form, which the control borrowed.
     */
    private void restoreControl(String key)
    {
        if (key == null)
        {
            return;
        }

        IEntity rebuilt = this.getEntities().get(key);

        if (rebuilt == null)
        {
            if (this.previousEntity != null)
            {
                this.controlled.setForm(this.playerForm);

                this.previousEntity = null;
                this.playerForm = null;
            }

            this.controlled = null;

            this.toggleMousePointer(false);
            this.stopRecording();

            return;
        }

        if (this.previousEntity != null)
        {
            /* Steering through the real player: the player stands in the map in place of the
             * replay's stub, and the fresh stub is what gets put back on release. */
            this.previousEntity = rebuilt;

            this.editorController.getEntities().put(key, this.controlled);
            this.panel.getRunner().getContext().entities.put(key, this.controlled);
        }
        else
        {
            this.controlled = rebuilt;
        }
    }

    public Map<String, IEntity> getEntities()
    {
        return this.editorController == null ? Collections.emptyMap() : this.editorController.getEntities();
    }

    public Map<String, Integer> getActors()
    {
        return this.actors;
    }

    public void updateActors(Map<String, Integer> actors)
    {
        this.actors = actors;
    }

    /* Character control state */

    public IEntity getControlled()
    {
        return this.controlled;
    }

    public boolean isControlling()
    {
        return this.controlled != null;
    }

    public void toggleControl()
    {
        this.panel.exitPlacementEditor();
        this.getContext().unfocus();

        if (this.panel.replayEditor.isVisible())
        {
            this.panel.replayEditor.pickReplayCategory();
        }

        boolean replacePlayer = ClientNetwork.isIsBBSModOnServer();
        Map<String, IEntity> entities = this.getEntities();

        if (this.controlled != null)
        {
            if (replacePlayer && this.previousEntity != null)
            {
                this.controlled.setForm(this.playerForm);

                entities.put(CollectionUtils.getKey(entities, this.controlled), this.previousEntity);
                this.previousEntity = null;
            }

            this.controlled = null;
        }
        else if (this.panel.replayEditor.replaysList.replays.isSelected())
        {
            this.controlled = this.getCurrentEntity();

            if (replacePlayer && this.controlled != null)
            {
                MCEntity player = Morph.getMorph(MinecraftClient.getInstance().player).entity;

                this.playerForm = player.getForm();
                this.previousEntity = this.controlled;

                player.copy(this.controlled);
                PlayerUtils.teleport(this.controlled.getX(), this.controlled.getY(), this.controlled.getZ(), this.controlled.getHeadYaw(), this.controlled.getBodyYaw(), this.controlled.getPitch());
                entities.put(CollectionUtils.getKey(entities, this.controlled), player);

                this.controlled = player;
            }
        }

        this.setMouseMode(this.mouse.getMode());
        this.toggleMousePointer(this.controlled != null);

        if (this.controlled == null && this.isRecording())
        {
            this.stopRecording();
        }
    }

    public boolean canControl()
    {
        UIContext context = this.getContext();

        return this.controlled != null && context != null && !UIOverlay.has(context);
    }

    /* Recording */

    public boolean isRecording()
    {
        return this.recorder.isRecording();
    }

    public int getRecordingCountdown()
    {
        return this.recorder.getRecordingCountdown();
    }

    public List<String> getRecordingGroups()
    {
        return this.recorder.getRecordingGroups();
    }

    public void startRecording(List<String> groups)
    {
        this.panel.exitPlacementEditor();
        this.recorder.startRecording(groups);
    }

    public void stopRecording()
    {
        this.recorder.stopRecording();
    }

    public void pickRecording()
    {
        this.recorder.pickRecording();
    }

    public boolean isPlaying()
    {
        boolean playing = !UIOverlay.has(this.getContext()) && this.panel.isRunning();

        if (this.isPaused())
        {
            playing = true;
        }

        return playing;
    }

    /* Input handling */

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (LightGuideDrag.tryStartFilm(this, context))
        {
            return true;
        }

        for (var tool : this.addonTools) if (tool.click(context)) return true;

        if (this.canControl())
        {
            return true;
        }

        if (this.picker.pickTarget(context))
        {
            return true;
        }

        boolean gizmoShown = this.canShowGizmo();

        /* Gizmo handles beat everything (rendered on top). The trackball
         * sphere is deferred to the very end so its flat screen disc doesn't
         * override actor markers and the viewport's other picks. Both are gated
         * on the gizmo actually being shown — otherwise the sphere grabs clicks
         * even with no bone selected (nothing rendered). */
        if (gizmoShown && this.gizmo.mouseClickedHandle(context))
        {
            return true;
        }

        /* Shift or Alt pick the replay */
        if (context.mouseButton == 0 && this.picker.getHoveredReplayIndex() >= 0)
        {
            if (Window.isShiftPressed() && this.marquee.canStart())
            {
                this.marquee.begin(context, true, this.picker.getHoveredReplayIndex());
            }
            else if (Window.isShiftPressed())
            {
                this.togglePickReplay(this.picker.getHoveredReplayIndex());
            }
            else
            {
                this.pickReplay(this.picker.getHoveredReplayIndex());
            }

            return true;
        }

        if (gizmoShown && this.gizmo.mouseClickedSphere(context))
        {
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.picker.getStencil();
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.panel.lastProjection;
    }

    @Override
    public Area getGizmoArea()
    {
        return this.panel.preview.getViewport();
    }

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        float gizmoTransition = this.panel.getRunner().getTransition(context.getTransition());

        if (PovHandPicking.startGizmo(this.panel, context, stencilIndex, gizmoTransition))
        {
            return true;
        }

        if (!this.getEditTarget().isNone())
        {
            for (var tool : this.addonTools)
            {
                Boolean started = tool.startGizmo(context, stencilIndex);
                if (started != null) return started;
            }
        }

        return UICharactersEditorUtils.startFilmGizmo(this.panel, context, stencilIndex, gizmoTransition);
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {
        if (PovHandPicking.pickViewportForm(this.panel, context, form, bone))
        {
            return;
        }

        this.panel.replayEditor.pickFormWithOffers(context, form, bone);
    }

    private void pickReplay(int index)
    {
        this.panel.replayEditor.setReplay(this.panel.getData().replays.getList().get(index));

        if (!this.panel.replayEditor.isVisible())
        {
            this.panel.showPanel(this.panel.replayEditor);
        }
    }


    void togglePickReplay(int index)
    {
        List<Character> replays = this.panel.getData().replays.getList();

        if (index < 0 || index >= replays.size())
        {
            return;
        }

        Character replay = replays.get(index);

        this.panel.replayEditor.replaysList.replays.toggleReplaySelection(replay);
        this.picker.clearCache();

        if (!this.panel.replayEditor.isVisible())
        {
            this.panel.showPanel(this.panel.replayEditor);
        }

        UIUtils.playClick();
    }

    public void stopGizmoInteraction()
    {
        for (var tool : this.addonTools) tool.stopTool();
        this.gizmo.stop();
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (LightGuideDrag.mouseReleased())
        {
            return true;
        }

        for (var tool : this.addonTools) if (tool.release(context)) return true;

        if (this.canControl())
        {
            return true;
        }

        if (this.marquee.release(context))
        {
            return true;
        }

        boolean consumed = this.gizmo.mouseReleased(context);

        consumed = this.orbitGizmo.mouseReleased(context) || consumed;

        this.stopGizmoInteraction();

        this.placement.consumeOrbitClick(context, this.orbit.wasDragged());
        this.panel.replayEditor.releaseViewport(context, this.orbit.wasDragged());
        this.orbit.stop();

        if (this.panel.isFlying() && context.mouseButton == 2)
        {
            this.panel.dashboard.orbit.release();
        }

        return consumed || super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        for (var tool : this.addonTools) if (tool.key(context)) return true;

        if (this.marquee.isPressed() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.marquee.cancel();

            return true;
        }

        if (this.placement.isActive() && !context.isFocused() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.panel.exitPlacementEditor();

            return true;
        }

        if (this.picker.isPickingTarget() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.picker.cancelTargetPick();

            return true;
        }

        if (context.getKeyAction() == KeyAction.PRESSED
            && !Window.isCtrlPressed()
            && !Window.isShiftPressed()
            && !this.panel.isFlying()
            && this.getCurrentEntity() != null)
        {
            KeyBinding recordKey = BBSModClient.getKeyRecordReplay();

            if (recordKey != null && recordKey.matchesKey(context.getKeyCode(), context.getScanCode()))
            {
                this.pickRecording();

                return true;
            }
        }

        if (this.canControl())
        {
            if (this.isControlling() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
            {
                this.toggleControl();
                UIUtils.playClick();

                return true;
            }
            else if (context.getKeyAction() == KeyAction.PRESSED && context.getKeyCode() >= GLFW.GLFW_KEY_1 && context.getKeyCode() <= GLFW.GLFW_KEY_6)
            {
                /* Switch mouse input mode */
                this.setMouseMode(context.getKeyCode() - GLFW.GLFW_KEY_1);

                return true;
            }

            InputUtil.Key utilKey = InputUtil.fromKeyCode(context.getKeyCode(), context.getScanCode());

            if (this.canControlWithKeyboard(utilKey))
            {
                return true;
            }
        }

        return super.subKeyPressed(context);
    }

    private boolean canControlWithKeyboard(InputUtil.Key utilKey)
    {
        if (!ClientNetwork.isIsBBSModOnServer())
        {
            return false;
        }

        GameOptions options = MinecraftClient.getInstance().options;

        return options.forwardKey.getDefaultKey() == utilKey
            || options.backKey.getDefaultKey() == utilKey
            || options.leftKey.getDefaultKey() == utilKey
            || options.rightKey.getDefaultKey() == utilKey
            || options.sneakKey.getDefaultKey() == utilKey
            || options.sprintKey.getDefaultKey() == utilKey
            || options.jumpKey.getDefaultKey() == utilKey;
    }

    public Icon getOrbitModeIcon()
    {
        return this.getOrbitModeIcon(this.getPovMode());
    }

    /** The camera modes in the order the picker lists them. */
    private static final List<Integer> CAMERA_MODES = List.of(
        CAMERA_MODE_CAMERA, CAMERA_MODE_FREE, CAMERA_MODE_ORBIT, CAMERA_MODE_POV
    );

    public static IKey getOrbitModeLabel(int povMode)
    {
        if (povMode == UIProjectController.CAMERA_MODE_FREE) return UIKeys.FILM_REPLAY_ORBIT_FREE;
        else if (povMode == UIProjectController.CAMERA_MODE_ORBIT) return UIKeys.FILM_REPLAY_ORBIT_ORBIT;
        else if (povMode == UIProjectController.CAMERA_MODE_FIRST_PERSON) return UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON;
        else if (povMode == UIProjectController.CAMERA_MODE_THIRD_PERSON_BACK) return UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK;
        else if (povMode == UIProjectController.CAMERA_MODE_THIRD_PERSON_FRONT) return UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT;
        else if (povMode == UIProjectController.CAMERA_MODE_POV) return UIKeys.FILM_REPLAY_ORBIT_POV;

        return UIKeys.FILM_REPLAY_ORBIT_CAMERA;
    }

    public Icon getOrbitModeIcon(int povMode)
    {
        if (povMode == UIProjectController.CAMERA_MODE_FREE) return Icons.REFRESH;
        else if (povMode == UIProjectController.CAMERA_MODE_ORBIT) return Icons.ORBIT;
        else if (povMode == UIProjectController.CAMERA_MODE_FIRST_PERSON) return Icons.VISIBLE;
        else if (povMode == UIProjectController.CAMERA_MODE_THIRD_PERSON_BACK) return Icons.ARROW_UP;
        else if (povMode == UIProjectController.CAMERA_MODE_THIRD_PERSON_FRONT) return Icons.ARROW_DOWN;
        else if (povMode == UIProjectController.CAMERA_MODE_POV) return Icons.VISIBLE;

        return Icons.CAMERA;
    }

    public void teleportOrbitPivotToReplay()
    {
        this.orbit.teleportPivotToReplay();
    }

    public void toggleOrbitAttachment()
    {
        this.orbit.toggleAttachment();
    }

    public boolean zoomOrbit(double mouseWheel)
    {
        return this.orbit.zoom(mouseWheel);
    }

    public void toggleOrbitMode()
    {
        if (this.controlled != null)
        {
            this.setPov(this.pov + (Window.isShiftPressed() ? -1 : 1));

            return;
        }

        this.openPaneModeMenu(this.getFocusedPane());
    }

    public void openPaneModeMenu(int slot)
    {
        int clamped = DualPreviewLayout.clampSlot(slot);
        int mode = this.getPaneMode(clamped);
        int menuMode = mode == CAMERA_MODE_FIRST_PERSON || mode == CAMERA_MODE_THIRD_PERSON_BACK || mode == CAMERA_MODE_THIRD_PERSON_FRONT
            ? CAMERA_MODE_POV
            : mode;

        UIChoiceMenu.of(CAMERA_MODES)
            .current(menuMode)
            .icon(this::getOrbitModeIcon)
            .label(UIProjectController::getOrbitModeLabel)
            .open(this.getContext(), (selected) -> this.setPaneMode(clamped, selected));
    }

    public void toggleReplayMenu()
    {
        if (this.controlled != null)
        {
            return;
        }

        UISimpleContextMenu menu = new UISimpleContextMenu();

        menu.actions.scroll.scrollItemSize = 30;

        this.getContext().replaceContextMenu((manager) ->
        {
            manager.custom(menu);
            manager.autoKeys();

            for (Character replay : this.panel.getData().replays.getList())
            {
                int color = this.getReplay() == replay ? BBSSettings.primaryColor(0) : 0;

                manager.action(new CharacterContextAction(replay, IKey.raw(replay.getName()), () ->
                {
                    this.panel.replayEditor.setReplay(replay, false, UICharactersEditor.OrbitReaction.SWITCH);

                    UICharacterList list = this.panel.replayEditor.replaysList.replays;

                    list.scrollToReplay(replay);

                    UIUtils.playClick();
                }, color));
            }
        });
    }

    public void handleCamera(Camera camera, float transition)
    {
        int slot = this.getRenderSlot();
        PreviewPaneState pane = this.panes[slot];
        int mode = pane.pov;
        boolean focused = this.isRenderingFocusedPane();

        if (mode == CAMERA_MODE_FREE)
        {
            if ((focused && this.panel.isFlying()) || !pane.hasFreeCamera)
            {
                pane.freeCamera.copy(camera);
                pane.hasFreeCamera = true;
            }
            else
            {
                camera.copy(pane.freeCamera);
            }

            return;
        }

        if (pane.orbit.enabled)
        {
            /* Flight flies the camera, whatever the mode would have done with it: a camera
             * mode that places the camera steps aside, and the orbit only keeps track of
             * where the flight left it, so taking over again neither jumps nor loses its
             * anchor. The FOV is driven live by the flight camera too. */
            if (focused && this.panel.isFlying())
            {
                pane.orbit.follow(camera, transition);

                return;
            }

            if (mode == CAMERA_MODE_ORBIT)
            {
                pane.orbit.setup(camera, transition);
            }
            else
            {
                this.handleFirstThirdPerson(camera, transition, mode);
            }

            camera.fov = BBSSettings.getFov();
        }
    }

    private void handleFirstThirdPerson(Camera camera, float transition, int mode)
    {
        if (mode == CAMERA_MODE_POV)
        {
            PovCameraMode.apply(this, camera, transition);

            return;
        }

        IEntity controller = this.getCurrentEntity();

        if (controller == null)
        {
            return;
        }

        if (mode == CAMERA_MODE_FIRST_PERSON)
        {
            ActorCamera.firstPerson(camera, controller, transition);
        }
        else
        {
            ActorCamera.thirdPerson(camera, controller, transition, mode == CAMERA_MODE_THIRD_PERSON_BACK);
        }
    }

    /* Update */

    public void update()
    {
        Project film = this.panel.getData();

        if (film == null)
        {
            return;
        }

        RunnerCameraController runner = this.panel.getRunner();

        this.recorder.update(runner);

        if (this.editorController != null)
        {
            this.editorController.update();
        }

        if (this.canControl())
        {
            this.updateControls();
        }
    }

    private void updateControls()
    {
        this.mouse.applyTo(this.controlled);

        if (this.instantKeyframes)
        {
            this.keyframes.insertFrame();
        }
    }

    /* Render */

    public void renderHUD(UIContext context, PreviewHud hud, Area navBlock)
    {
        for (var tool : this.addonTools) tool.updateTool(context);
        this.marquee.render(context);
        this.hud.render(context, hud, navBlock);
    }

    public void startRenderFrame(float tickDelta)
    {
        if (this.editorController != null)
        {
            this.editorController.startRenderFrame(tickDelta);
        }
    }

    public void renderFrame(WorldRenderContext context)
    {
        boolean focused = this.isRenderingFocusedPane();
        int renderPovMode = this.getRenderPovMode();

        if (focused)
        {
            this.worldRenderContext = context;
        }

        RenderSystem.enableDepthTest();

        if (this.editorController != null)
        {
            this.editorController.render(context);

            if (focused)
            {
                this.placement.renderGhost(context);
                PovHandPicking.configureHotkeyDrag(this.panel, this.getContext());
            }

            if (renderPovMode != UIProjectController.CAMERA_MODE_CAMERA && renderPovMode != UIProjectController.CAMERA_MODE_POV && BBSSettings.recordingCameraPreview.get())
            {
                Recorder.renderCameraPreview(this.panel.getRunner().getPosition(), context.camera(), context.matrixStack());
            }
        }

        if (focused)
        {
            this.renderOrbitCenterMarker(context);

            if (!this.isRecording() && !this.isCovered() && !BBSRendering.isIrisShadowPass() && UIBaseMenu.shouldRenderAxes())
            {
                this.renderMultiSelectionHighlights(context);

                if (this.isMultiReplayRootEdit() && this.canShowGizmo())
                {
                    this.renderMultiReplayGizmo(context, null);
                }
            }

            ValueMotionPath motionPath = this.getMotionPath();

            if (shouldRenderMotionPath(motionPath.enabled.get(), this.isRecording(), BBSModClient.getVideoRecorder().isRecording(), BBSRendering.isIrisShadowPass(), this.isCovered()))
            {
                boolean pinned = this.motionPathPin.isPinned();
                Character replay = pinned ? this.motionPathPin.getReplay() : this.getReplay();
                ProjectTarget target = pinned ? this.motionPathPin.getTarget() : this.getEditTarget();

                this.motionPathBones.prune(this.panel.getData());

                BBSProfiler.begin(BBSProfiler.Timer.MOTION_PATH);
                MotionPath.render(context, motionPath, this, replay, target, this.motionPathBones.get(replay), replay == null ? 0F : replay.getTick(this.getTick()));
                BBSProfiler.end(BBSProfiler.Timer.MOTION_PATH);
            }

            this.mouse.trackCursor(this.canControl(), ClientNetwork.isIsBBSModOnServer());
        }

        RenderSystem.disableDepthTest();

        if (focused)
        {
            for (ProjectEditorTool tool : this.addonTools)
            {
                tool.renderTool(context);
            }
        }
    }

    public static boolean shouldRenderMotionPath(boolean enabled, boolean actorRecording, boolean videoRecording, boolean irisShadowPass, boolean covered)
    {
        return enabled && !actorRecording && !videoRecording && !irisShadowPass && !covered;
    }


    private void renderOrbitCenterMarker(WorldRenderContext context)
    {
        /* Nothing is turning around it while the camera is being flown. */
        if (this.getPovMode() != CAMERA_MODE_ORBIT || this.panel.isFlying() || !BBSSettings.editorOrbitCenterMarker.get())
        {
            return;
        }

        Vector3d center = this.orbit.getOrbitCenter(this.getCurrentTransition());

        if (center == null)
        {
            return;
        }

        net.minecraft.client.render.Camera camera = context.camera();
        double x = center.x - camera.getPos().x;
        double y = center.y - camera.getPos().y;
        double z = center.z - camera.getPos().z;
        float distanceScale = BBSSettings.getScreenSizeScale((float) Math.sqrt(x * x + y * y + z * z));
        MatrixStack stack = context.matrixStack();

        stack.push();
        stack.translate(x, y, z);
        stack.scale(distanceScale, distanceScale, distanceScale);
        Draw.coolerAxes(stack, 0.12F, 0.007F);
        stack.pop();

        RenderSystem.enableDepthTest();
    }


    /**
     * Draws lightweight wireframe boxes around every selected replay when two or more replays
     * are selected, so the active group is immediately visible in the viewport.
     */
    private void renderMultiSelectionHighlights(WorldRenderContext context)
    {
        List<Character> selected = this.getSelectedReplays();

        if (selected.size() < 2)
        {
            return;
        }

        float transition = this.isPlaying() ? context.tickCounter().getTickDelta(false) : 0F;
        net.minecraft.client.render.Camera camera = context.camera();
        double cx = camera.getPos().x;
        double cy = camera.getPos().y;
        double cz = camera.getPos().z;
        Color accent = Color.rgb(BBSSettings.primaryColor.get());
        MatrixStack stack = context.matrixStack();

        for (Character replay : selected)
        {
            IEntity entity = this.getEntities().get(replay.getId());

            if (!this.isReplayLiveInFocusedPane(replay, entity))
            {
                continue;
            }

            double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition) - cx;
            double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) - cy;
            double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition) - cz;
            AABB box = entity.getPickingHitbox();
            double w = Math.max(CharacterViewportMarquee.MIN_HITBOX_SIZE, box.w);
            double h = Math.max(CharacterViewportMarquee.MIN_HITBOX_SIZE, box.h);
            double d = Math.max(CharacterViewportMarquee.MIN_HITBOX_SIZE, box.d);

            Draw.renderBox(stack, x - w / 2D, y, z - d / 2D, w, h, d, accent.r, accent.g, accent.b, 0.85F);
        }

        RenderSystem.enableDepthTest();
    }


    /**
     * Draws (or stencil-picks) the shared ROOT transform gizmo at the centroid of all selected
     * replays. Uses world-aligned axes so dragging translates cleanly along world X/Y/Z and
     * rotates the group around vertical Y.
     */
    void renderMultiReplayGizmo(WorldRenderContext context, StencilMap stencilMap)
    {
        float transition = this.isPlaying() ? context.tickCounter().getTickDelta(false) : 0F;
        Vector3d centroid = this.getMultiReplayCentroid(transition);

        if (centroid == null)
        {
            return;
        }

        net.minecraft.client.render.Camera camera = context.camera();
        MatrixStack stack = context.matrixStack();
        Matrix4f gizmoView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        TransformSpace space = this.panel.replayEditor.replayTransform.getSpace();

        Gizmo.INSTANCE.setViewportHeight(this.panel.preview.getViewport().h);

        stack.push();
        stack.translate(centroid.x - camera.getPos().x, centroid.y - camera.getPos().y, centroid.z - camera.getPos().z);
        Gizmo.INSTANCE.reorientForSpace(stack, space, gizmoView, new Matrix3f());

        if (stencilMap == null)
        {
            Gizmo.INSTANCE.captureVisual(stack, UICharacterPropTransform.MULTI_MASK);
        }
        else
        {
            Gizmo.INSTANCE.renderStencil(stack, UICharacterPropTransform.MULTI_MASK);
        }

        RenderSystem.enableDepthTest();
        stack.pop();
    }

    private float getCurrentTransition()
    {
        UIContext context = this.getContext();

        return context == null ? 0F : context.getTransition();
    }

    public Pair<String, TransformSpace> getBone()
    {
        if (this.panel.isPovEditorSelected() && this.panel.povEditor != null)
        {
            return this.panel.povEditor.getSelectedTargetBone();
        }

        UIKeyframeEditor keyframeEditor = this.panel.replayEditor.keyframeEditor;

        return keyframeEditor != null ? keyframeEditor.getBone() : null;
    }

    /** Whether the selected keyframe is the form's anchor track, so its transform gets a gizmo. */
    public boolean isAnchorGizmo()
    {
        UIKeyframeEditor keyframeEditor = this.panel.replayEditor.keyframeEditor;

        return keyframeEditor != null && keyframeEditor.isFormAnchorTrack();
    }

    /** The frame the anchor gizmo is placed, drawn and dragged in. */
    public TransformSpace getAnchorSpace()
    {
        UIKeyframeEditor keyframeEditor = this.panel.replayEditor.keyframeEditor;

        return keyframeEditor == null ? TransformSpace.LOCAL : keyframeEditor.getAnchorSpace();
    }

    /**
     * What the editor is editing right now — the ONE place the bone / anchor / replay-root
     * cascade is decided. Every consumer (the gizmo's placement pass, its pick pass, the
     * drag builder, the motion path, the HUD) reads this instead of re-deriving it; a level
     * added here reaches all of them at once, which is the whole point. It used to be four
     * independent derivations, and the one that got missed produced a gizmo that was drawn
     * and could not be clicked.
     *
     * <p>A selected bone wins, then the anchor track, then the replay's placement. Only the
     * last is gated on the replay editor being the chosen one — while the camera timeline is
     * up an actor gizmo would just be in the way, whereas a bone the user explicitly picked
     * stays picked. Chosen, not visible: see {@link UIProjectPanel#isReplayEditorSelected}.
     */
    public ProjectTarget getEditTarget()
    {
        ProjectTarget original = this.getDefaultEditTarget();
        if (original.isNone()) return original;
        for (var tool : this.addonTools)
        {
            ProjectTarget target = tool.target(original);
            if (target != null) return target;
        }
        return original;
    }

    private ProjectTarget getDefaultEditTarget()
    {
        if (this.isRecording() || this.isCovered())
        {
            return ProjectTarget.NONE;
        }

        UICharactersEditor editor = this.panel.replayEditor;

        if (editor != null && this.panel.isReplayEditorSelected() && this.hasMultipleLiveSelectedReplays())
        {
            return ProjectTarget.root(editor.replayTransform.getSpace());
        }

        Pair<String, TransformSpace> bone = this.getBone();

        if (bone != null)
        {
            return ProjectTarget.bone(bone.a, bone.b);
        }

        if (this.isAnchorGizmo())
        {
            return ProjectTarget.anchor(this.getAnchorSpace());
        }

        Character replay = editor == null ? null : editor.getReplay();

        if (editor != null
            && this.panel.isReplayEditorSelected()
            && replay != null
            && replay.enabled.get()
            && this.getCurrentEntity() != null)
        {
            return ProjectTarget.root(editor.replayTransform.getSpace());
        }

        return ProjectTarget.NONE;
    }

    /**
     * Whether the film's own viewport is hidden behind a full-screen editor. The form editor
     * ({@link UIFormPalette}) is not a dashboard panel of its own — it is added as a full-size
     * CHILD of the film panel's container — so the film stays the dashboard's current panel and
     * keeps running its world pass underneath. Left ungated it goes on placing and drawing its
     * gizmo behind the form editor, and since {@link Gizmo} is a
     * singleton the two then take turns over one captured placement: the film's bone shows up in
     * the middle of the form editor's scene.
     *
     * <p>Answered here rather than at the draw, so the film stops CLAIMING the gizmo at all — no
     * placement, no visual, no pick — instead of every consumer having to remember.
     */
    boolean isCovered()
    {
        UIElement root = this.panel.getRoot();

        return root != null && !root.getChildren(UIFormPalette.class).isEmpty();
    }

    /**
     * Whether the preview gizmo is actually drawn right now — the same gate the
     * renderer uses ({@link BaseProjectController#render}): axes enabled and something
     * selected. The gizmo interaction must honour it, or its trackball sphere keeps
     * grabbing clicks (and blocking actor markers) after a keyframe is deselected and
     * nothing is rendered.
     */
    boolean canShowGizmo()
    {
        if (this.placement.isActive())
        {
            return false;
        }

        if (!this.picker.isPickingTarget()
            && UIBaseMenu.shouldRenderAxes()
            && !this.isRecording()
            && !this.isCovered()
            && PovHandPicking.isPovGizmoActive(this.panel)
            && this.panel.isPovEditorSelected()
            && this.panel.povEditor != null
            && this.panel.povEditor.getEditableTransform() != null)
        {
            return true;
        }

        if (!this.isMultiReplayRootEdit()
            && this.editorController != null
            && this.editorController.isReplayHiddenInFocusedPane(this.getReplay(), this.getCurrentEntity()))
        {
            return false;
        }

        return !this.picker.isPickingTarget() && UIBaseMenu.shouldRenderAxes() && !this.getEditTarget().isNone();
    }

}
