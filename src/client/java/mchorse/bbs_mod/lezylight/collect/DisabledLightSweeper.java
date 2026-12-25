package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.ui.film.UIProjectPanel;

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

        UIProjectPanel panel = ProjectLightTracker.openFilmPanel();
        Project editor = panel != null && panel.getData() instanceof Project film ? film : null;

        sweepFilm(editor);

        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            sweepFilm(controller.film);
        }
    }


    private static void sweepFilm(Project film)
    {
        if (film == null)
        {
            return;
        }

        for (Character replay : film.replays.getList())
        {
            boolean enabled = replay.enabled.get();

            ProjectLightTracker.walkLightForms(replay.form.get(), (lightForm) ->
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
