package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

/**
 * Periodically sweeps open editor and playing films to clear lamps belonging to disabled replays.
 */
public final class DisabledLightSweeper
{
    private static final int INTERVAL = 10;

    private static int cooldown;


    /**
     * Sweeps disabled replays every {@link #INTERVAL} frames after {@link LightRegistry#beginFrame()}.
     */
    public static void sweep()
    {
        if (cooldown > 0)
        {
            cooldown--;

            return;
        }

        cooldown = INTERVAL;

        UIFilmPanel panel = FilmLightTracker.openFilmPanel();
        Film editor = panel != null && panel.getData() instanceof Film film ? film : null;

        sweepFilm(editor);

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            sweepFilm(controller.film);
        }
    }


    private static void sweepFilm(Film film)
    {
        if (film == null)
        {
            return;
        }

        for (Replay replay : film.replays.getList())
        {
            boolean enabled = replay.enabled.get();

            FilmLightTracker.walkLightForms(replay.form.get(), (lightForm) ->
            {
                String id = lightForm.ensureVfxId();

                if (!enabled)
                {
                    LightRegistry.clearByFormId(id);
                }
            });
        }
    }


    private DisabledLightSweeper()
    {}
}
