package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.WorldProjectController;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.utils.VideoRecorder;

/**
 * Active world playback snapshot and deterministic F4/F6 video-export clock anchoring.
 */
public class PovPlaybackContext
{
    private static boolean lastRecording;
    private static Object lastController;
    private static int lastCounter;
    private static int exportBaseFrame;
    private static float exportBaseCursor;

    public final Project film;
    public final WorldProjectController controller;
    public final PovClip povClip;
    public final Character replay;
    public final int tick;
    public final float cursor;


    private PovPlaybackContext(Project film, WorldProjectController controller, PovClip povClip, Character replay, int tick, float cursor)
    {
        this.film = film;
        this.controller = controller;
        this.povClip = povClip;
        this.replay = replay;
        this.tick = tick;
        this.cursor = cursor;
    }


    /**
     * Pure deterministic F4 export cursor calculation.
     */
    public static float computeExportCursor(float baseCursor, int baseFrame, int counter, int fps)
    {
        int safeFps = Math.max(1, fps);

        return baseCursor + (counter - baseFrame) * (20F / safeFps);
    }


    /**
     * World-playback POV override is disabled; all POV previews run inside the film/camera editor.
     */
    public static PovPlaybackContext getActive()
    {
        return null;
    }


    /**
     * Computes deterministic F4 playback cursor when exporting, or live {@code tick + tickDelta}.
     */
    public static float getPlaybackCursor(WorldProjectController controller, float tickDelta)
    {
        if (controller == null)
        {
            return 0F;
        }

        float liveCursor = controller.getTick() + (controller.paused ? 0F : tickDelta);

        return resolveExportCursor(controller, liveCursor);
    }


    /**
     * Computes deterministic F4 cursor for editor {@link RunnerCameraController} during export.
     */
    public static float getRunnerCursor(RunnerCameraController controller, float transition)
    {
        if (controller == null)
        {
            return 0F;
        }

        return resolveExportCursor(controller, controller.getCursor(transition));
    }


    private static float resolveExportCursor(Object controller, float liveCursor)
    {
        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();

        if (videoRecorder != null && videoRecorder.isRecording())
        {
            int counter = videoRecorder.getCounter();

            if (!lastRecording || lastController != controller || counter < lastCounter)
            {
                exportBaseFrame = counter;
                exportBaseCursor = liveCursor;
            }

            lastRecording = true;
            lastController = controller;
            lastCounter = counter;

            return computeExportCursor(exportBaseCursor, exportBaseFrame, counter, BBSRendering.getVideoFrameRate());
        }

        lastRecording = false;
        lastController = null;
        lastCounter = 0;

        return liveCursor;
    }
}
