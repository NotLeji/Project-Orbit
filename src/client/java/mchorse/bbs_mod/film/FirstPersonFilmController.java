package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

public class FirstPersonFilmController extends WorldFilmController
{
    public FirstPersonFilmController(Film film)
    {
        super(film);
    }

    @Override
    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            super.renderEntity(context, replay, entity);

            return;
        }

        if (replay.fp.get())
        {
            return;
        }

        if (PovFirstPersonModel.isPlaybackHiddenOrFirstPerson(replay))
        {
            PovPlaybackContext playback = PovPlaybackContext.getActive();
            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, 0F);

            if (PovFirstPersonModel.isFirstPersonModelActive(playback.povClip, cursor - playback.povClip.tick.get(), replay, replay.getTick(cursor)))
            {
                try (PovFirstPersonModel.Scope ignored = PovFirstPersonModel.suppressHead(entity.getForm()))
                {
                    super.renderEntity(context, replay, entity);
                }
            }

            return;
        }

        super.renderEntity(context, replay, entity);
    }
}