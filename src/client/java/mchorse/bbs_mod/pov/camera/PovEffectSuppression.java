package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.gui.LiveGuiPreviewRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;

/**
 * Coordinates suppression of duplicate vanilla HUD elements and screen/world overlays
 * whenever BBS POV playback or camera/editor preview is active.
 */
public class PovEffectSuppression
{
    /**
     * Pure gate determining whether vanilla HUD should be hidden.
     */
    public static boolean shouldSuppressHud(boolean recorderActive, boolean playbackActive, boolean f4LiveGuiActive)
    {
        if (recorderActive)
        {
            return f4LiveGuiActive;
        }

        return playbackActive;
    }


    /**
     * Pure gate determining whether vanilla screen/overlay/nausea/floating-item effects should be suppressed.
     */
    public static boolean shouldSuppressEffects(boolean recorderActive, boolean playbackActive, boolean playCameraActive, boolean filmEditorPovActive)
    {
        if (recorderActive)
        {
            return false;
        }

        return playbackActive || playCameraActive || filmEditorPovActive;
    }


    /**
     * Returns whether vanilla HUD rendering should be temporarily suppressed via {@code options.hudHidden}.
     */
    public static boolean shouldSuppressVanillaHud()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean recorderActive = BBSModClient.getFilms().getRecorder() != null;
        boolean playbackActive = PovPlaybackContext.getActive() != null;
        boolean f4LiveGuiActive = mc != null && LiveGuiPreviewRenderer.shouldSuppressDuringF4(mc.currentScreen);

        return shouldSuppressHud(recorderActive, playbackActive, f4LiveGuiActive);
    }


    /**
     * Returns whether vanilla vignette, portal, spyglass, generic overlays, status effects,
     * crosshair, fire/water/wall overlays, floating item, and nausea distortion should be suppressed.
     */
    public static boolean shouldSuppressVanillaEffects()
    {
        boolean recorderActive = BBSModClient.getFilms().getRecorder() != null;
        boolean playbackActive = PovPlaybackContext.getActive() != null;
        boolean playCameraActive = BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController;
        boolean filmEditorPov = isFilmEditorPovActive();

        return shouldSuppressEffects(recorderActive, playbackActive, playCameraActive, filmEditorPov);
    }


    private static boolean isFilmEditorPovActive()
    {
        if (PreviewSnap.active)
        {
            return true;
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            Project film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return false;
            }

            int mode = filmPanel.getController().getRenderPovMode();

            if (mode == UIProjectController.CAMERA_MODE_POV)
            {
                return true;
            }

            if (mode == UIProjectController.CAMERA_MODE_CAMERA)
            {
                float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), 0F);
                PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

                return activeClip != null && PovCameraClips.resolveReplay(film, activeClip) != null;
            }
        }

        return false;
    }
}
