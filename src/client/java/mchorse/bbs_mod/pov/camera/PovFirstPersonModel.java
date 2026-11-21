package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Coordinates First-Person Model rendering ({@link PovClip#firstPersonModel}):
 * renders the actor's full 3D world body with its head branch suppressed, pushes the
 * first-person eye forward past the neck, and suppresses redundant 2D floating arms.
 */
public class PovFirstPersonModel
{
    public static final double EYE_FORWARD_OFFSET = 0.18D;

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
     * Resolves the applicable {@link PovClip} for {@code replay} in editor {@code CAMERA_MODE_CAMERA} or {@code CAMERA_MODE_POV}.
     */
    public static PovClip resolveActiveEditorClip(UIFilmPanel filmPanel, Film film, Replay replay, float cursor)
    {
        if (filmPanel == null || film == null)
        {
            return null;
        }

        int mode = filmPanel.getController().getPovMode();
        int intCursor = (int) Math.floor(cursor);

        if (mode == UIFilmController.CAMERA_MODE_CAMERA)
        {
            PovClip active = PovCameraClips.getActivePovClip(film.camera, intCursor);

            return active != null && PovCameraClips.resolveReplay(film, active) == replay ? active : null;
        }

        if (mode == UIFilmController.CAMERA_MODE_POV)
        {
            PovClip active = PovCameraClips.getActivePovClip(film.camera, intCursor);

            if (active == null && filmPanel.cameraEditor != null && filmPanel.cameraEditor.getClip() instanceof PovClip selected && selected.isInside(intCursor))
            {
                active = selected;
            }

            if (active != null)
            {
                Replay target = PovCameraClips.resolveReplay(film, active);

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

            return isFirstPersonModelActive(playback.povClip, cursor - playback.povClip.tick.get());
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel && filmPanel.isVisible())
        {
            Film film = filmPanel.getData();
            int mode = filmPanel.getController().getPovMode();

            if (film == null || (mode != UIFilmController.CAMERA_MODE_POV && mode != UIFilmController.CAMERA_MODE_CAMERA))
            {
                return false;
            }

            float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);
            Replay replay = mode == UIFilmController.CAMERA_MODE_POV
                ? (filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : film.getFirstPersonReplay())
                : PovCameraClips.resolveReplay(film, PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor)));
            PovClip active = resolveActiveEditorClip(filmPanel, film, replay, cursor);

            return active != null && isFirstPersonModelActive(active, cursor - active.tick.get());
        }

        return false;
    }


    /**
     * Nudges the first-person eye position slightly forward along horizontal look yaw so looking down
     * reveals chest, arms, and legs cleanly without neck clipping.
     */
    public static void applyEyeOffset(Vector3d eye, float yawDegrees)
    {
        if (eye == null)
        {
            return;
        }

        Vector3f forward = Matrices.rotation(0F, MathUtils.PI - MathUtils.toRad(yawDegrees));

        eye.x += forward.x * EYE_FORWARD_OFFSET;
        eye.z += forward.z * EYE_FORWARD_OFFSET;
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
    public static boolean isPlaybackHiddenOrFirstPerson(Replay replay)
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
