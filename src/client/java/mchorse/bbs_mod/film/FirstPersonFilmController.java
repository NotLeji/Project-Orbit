package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

public class FirstPersonFilmController extends WorldFilmController
{
    public FirstPersonFilmController(Film film)
    {
        super(film);

        this.context.entities.putAll(this.entities);
    }

    @Override
    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        if (replay.fp.get() || PovCameraClips.shouldHideReplay(this.film, replay, this.getTick()))
        {
            return;
        }

        super.renderEntity(context, replay, entity);
    }
}