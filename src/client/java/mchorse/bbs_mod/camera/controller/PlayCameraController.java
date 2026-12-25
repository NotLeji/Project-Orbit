package mchorse.bbs_mod.camera.controller;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.WorldProjectController;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.utils.clips.Clips;

public class PlayCameraController extends CameraWorkCameraController
{
    private WorldProjectController filmController;
    private int ticks;
    private int duration;

    public PlayCameraController(Clips clips)
    {
        super();

        this.setWork(clips);

        this.duration = clips.calculateDuration();
    }

    public PlayCameraController setFilmController(WorldProjectController filmController)
    {
        this.filmController = filmController;

        return this;
    }

    @Override
    public void setup(Camera camera, float transition)
    {
        if (this.filmController != null)
        {
            this.context.playing = !this.filmController.paused;

            float cursor = PovPlaybackContext.getPlaybackCursor(this.filmController, this.filmController.paused ? 0F : transition);
            int evalTick = (int) Math.floor(cursor);
            float evalFrac = cursor - evalTick;

            this.apply(camera, evalTick, evalFrac);

            return;
        }

        this.apply(camera, this.ticks, transition);
    }

    @Override
    public void update()
    {
        super.update();

        if (this.filmController != null)
        {
            this.ticks = this.filmController.getTick();

            if (this.filmController.hasFinished() || !BBSModClient.getFilms().getControllers().contains(this.filmController))
            {
                this.context.shutdown();
                BBSModClient.getCameraController().remove(this);
            }

            return;
        }

        this.ticks += 1;

        if (this.ticks >= this.duration)
        {
            this.context.shutdown();
            BBSModClient.getCameraController().remove(this);
        }
    }
}