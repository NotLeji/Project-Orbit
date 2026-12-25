package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.interps.Lerps;
import org.joml.Vector3d;

/**
 * Coordinates First-Person Model rendering ({@link PovClip#firstPersonModel}):
 * keeps the camera fixed at eye height, shifts the 3D actor body backward along
 * {@code bodyYaw} (matching {@code tr7zw/FirstPersonModel}), suppresses the head
 * branch and helmet, and hides redundant 2D floating arms.
 */
public class PovFirstPersonModel
{
    public static final double STANDING_BODY_OFFSET = 0.25D;
    public static final double SNEAK_BODY_OFFSET = 0.27D;

    private static final ThreadLocal<Form> SUPPRESSED_HEAD_FORM = new ThreadLocal<>();


    /**
     * Returns whether {@code clip} enables First-Person Model at {@code relativeTick}.
     */
    public static boolean isFirstPersonModelActive(PovClip clip, float relativeTick)
    {
        return clip != null
            && clip.isHeadLookActive(relativeTick)
            && clip.getEffectivePerspective(relativeTick) == 0
            && clip.isFirstPersonModelActive(relativeTick);
    }


    /**
     * Returns whether {@code clip} enables First-Person Model for {@code replay} without being hidden by Spectator mode.
     */
    public static boolean isFirstPersonModelActive(PovClip clip, float relativeTick, Character replay, float exactTick)
    {
        return isFirstPersonModelActive(clip, relativeTick)
            && !PovHudRenderer.isSpectatorMode(clip, relativeTick, replay, exactTick);
    }


    /**
     * Returns whether {@code clip} enables First-Person Model for {@code hud} without being hidden by Spectator mode.
     */
    public static boolean isFirstPersonModelActive(PovClip clip, float relativeTick, RecordedHudData hud, float exactTick)
    {
        return isFirstPersonModelActive(clip, relativeTick)
            && !PovHudRenderer.isSpectatorMode(clip, relativeTick, hud, exactTick);
    }


    private static int getCurrentPovMode(UIProjectController controller)
    {
        return BBSRendering.isRenderingWorld() ? controller.getRenderPovMode() : controller.getPovMode();
    }


    /**
     * Resolves the applicable {@link PovClip} for {@code replay} in editor {@code CAMERA_MODE_CAMERA} or {@code CAMERA_MODE_POV}.
     */
    public static PovClip resolveActiveEditorClip(UIProjectPanel filmPanel, Project film, Character replay, float cursor)
    {
        if (filmPanel == null || film == null)
        {
            return null;
        }

        int mode = getCurrentPovMode(filmPanel.getController());
        int intCursor = (int) Math.floor(cursor);

        if (mode == UIProjectController.CAMERA_MODE_CAMERA)
        {
            PovClip active = PovCameraClips.getActivePovClip(film.camera, intCursor);

            return active != null && PovCameraClips.resolveReplay(film, active) == replay ? active : null;
        }

        if (mode == UIProjectController.CAMERA_MODE_POV)
        {
            PovClip active = PovCameraClips.getActivePovClip(film.camera, intCursor);

            if (active == null && filmPanel.cameraEditor != null && filmPanel.cameraEditor.getClip() instanceof PovClip selected && selected.isInside(intCursor))
            {
                active = selected;
            }

            if (active != null)
            {
                Character target = PovCameraClips.resolveReplay(film, active);

                if (target != null && target != replay)
                {
                    return null;
                }
            }

            return active;
        }

        return null;
    }


    /**
     * Returns whether floating 2D-space first-person hands should be skipped because First-Person Model is active.
     */
    public static boolean shouldSuppressFloatingHands(float tickDelta)
    {
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.povClip != null)
        {
            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, tickDelta);
            float rel = cursor - playback.povClip.tick.get();
            float exactTick = playback.replay != null ? playback.replay.getTick(cursor) : cursor;

            return isFirstPersonModelActive(playback.povClip, rel, playback.replay, exactTick);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel && filmPanel.isVisible())
        {
            Project film = filmPanel.getData();
            int mode = getCurrentPovMode(filmPanel.getController());

            if (film == null || (mode != UIProjectController.CAMERA_MODE_POV && mode != UIProjectController.CAMERA_MODE_CAMERA))
            {
                return false;
            }

            float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);
            Character replay = mode == UIProjectController.CAMERA_MODE_POV
                ? (filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : film.getFirstPersonReplay())
                : PovCameraClips.resolveReplay(film, PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor)));
            PovClip active = resolveActiveEditorClip(filmPanel, film, replay, cursor);
            float exactTick = replay != null ? replay.getTick(cursor) : cursor;

            return active != null && isFirstPersonModelActive(active, cursor - active.tick.get(), replay, exactTick);
        }

        return false;
    }


    /**
     * Computes horizontal world-space body offset (matching {@code tr7zw/FirstPersonModel})
     * shifting the rendered actor backward along interpolated {@code bodyYaw} so the camera remains
     * anchored at the true eye position without lag or head/neck clipping.
     */
    public static Vector3d computeBodyOffset(IEntity entity, float transition)
    {
        if (entity == null)
        {
            return new Vector3d();
        }

        float bodyYaw = (float) Lerps.lerpYaw(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition);

        return computeBodyOffset(bodyYaw, entity.isSneaking());
    }


    /**
     * Pure-math overload shifting the actor backward by {@link #STANDING_BODY_OFFSET} or
     * {@link #SNEAK_BODY_OFFSET} along {@code bodyYaw} in Minecraft world coordinates.
     */
    public static Vector3d computeBodyOffset(float bodyYaw, boolean sneaking)
    {
        double offset = sneaking ? SNEAK_BODY_OFFSET : STANDING_BODY_OFFSET;
        double rad = Math.toRadians(bodyYaw);

        return new Vector3d(offset * Math.sin(rad), 0D, -offset * Math.cos(rad));
    }


    /**
     * Returns whether {@code form} currently has its head branch suppressed during First-Person Model rendering.
     */
    public static boolean isHeadSuppressed(Form form)
    {
        return form != null && form == SUPPRESSED_HEAD_FORM.get();
    }


    /**
     * Scopes head-branch suppression onto {@code form} during an actor render call.
     */
    public static Scope suppressHead(Form form)
    {
        Form previous = SUPPRESSED_HEAD_FORM.get();

        SUPPRESSED_HEAD_FORM.set(form);

        return new Scope(previous);
    }


    /**
     * Checks whether the current camera pass belongs to world film playback (not Iris shadow map/external spectator).
     */
    public static boolean isPlaybackHiddenOrFirstPerson(Character replay)
    {
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback == null || playback.povClip == null || playback.replay != replay)
        {
            return false;
        }

        float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, 0F);
        float rel = cursor - playback.povClip.tick.get();

        return playback.povClip.isHeadLookActive(rel) && playback.povClip.getEffectivePerspective(rel) == 0;
    }


    public static final class Scope implements AutoCloseable
    {
        private final Form previous;


        private Scope(Form previous)
        {
            this.previous = previous;
        }


        @Override
        public void close()
        {
            if (this.previous == null)
            {
                SUPPRESSED_HEAD_FORM.remove();
            }
            else
            {
                SUPPRESSED_HEAD_FORM.set(this.previous);
            }
        }
    }
}
