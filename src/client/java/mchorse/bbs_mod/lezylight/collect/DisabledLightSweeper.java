package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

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

        UIFilmPanel panel = editorPanel();
        Film editor = panel != null && panel.getData() instanceof Film film ? film : null;

        sweepFilm(editor);

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            sweepFilm(controller.film);
        }
    }


    private static UIFilmPanel editorPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null || UIScreen.getCurrentMenu() != dashboard)
        {
            return null;
        }

        return dashboard.getPanel(UIFilmPanel.class);
    }


    private static void sweepFilm(Film film)
    {
        if (film == null)
        {
            return;
        }

        for (Replay replay : film.replays.getList())
        {
            mintTree(replay.form.get());

            if (!replay.enabled.get())
            {
                clearTree(replay.form.get());
            }
        }
    }


    private static void mintTree(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (form instanceof LightForm lightForm)
        {
            lightForm.ensureVfxId();
        }

        for (BodyPart part : form.parts.getList())
        {
            mintTree(part.getForm());
        }
    }


    private static void clearTree(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (form instanceof LightForm lightForm)
        {
            LightRegistry.clearByFormId(lightForm.ensureVfxId());
        }

        for (BodyPart part : form.parts.getList())
        {
            clearTree(part.getForm());
        }
    }


    private DisabledLightSweeper()
    {}
}
