package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FirstPersonFilmController;
import mchorse.bbs_mod.film.FrozenFilmController;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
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

    public final Film film;
    public final WorldFilmController controller;
    public final PovClip povClip;
    public final Replay replay;
    public final int tick;
    public final float cursor;


    private PovPlaybackContext(Film film, WorldFilmController controller, PovClip povClip, Replay replay, int tick, float cursor)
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
     * Returns the active POV world playback context, or {@code null} if recording or inactive.
     */
    public static PovPlaybackContext getActive()
    {
        if (BBSModClient.getFilms().getRecorder() != null)
        {
            return null;
        }

        for (BaseFilmController base : BBSModClient.getFilms().getControllers())
        {
            if (base instanceof FrozenFilmController || !(base instanceof WorldFilmController world))
            {
                continue;
            }

            Film film = world.film;

            if (film == null)
            {
                continue;
            }

            int tick = world.getTick();
            PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, tick);
            boolean legacyFp = film.hasFirstPerson();
            boolean cameraControlled = BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController play
                && play.getContext() != null
                && play.getContext().clips == film.camera;

            if (legacyFp)
            {
                Replay replay = activeClip != null ? PovCameraClips.resolveReplay(film, activeClip) : film.getFirstPersonReplay();

                if (replay == null)
                {
                    replay = film.getFirstPersonReplay();
                }

                float cursor = getPlaybackCursor(world, 0F);

                return new PovPlaybackContext(film, world, activeClip, replay, tick, cursor);
            }

            if (cameraControlled && activeClip != null)
            {
                Replay replay = PovCameraClips.resolveReplay(film, activeClip);

                if (replay != null)
                {
                    float cursor = getPlaybackCursor(world, 0F);

                    return new PovPlaybackContext(film, world, activeClip, replay, tick, cursor);
                }
            }
        }

        return null;
    }


    /**
     * Computes deterministic F4 playback cursor when exporting, or live {@code tick + tickDelta}.
     */
    public static float getPlaybackCursor(WorldFilmController controller, float tickDelta)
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
