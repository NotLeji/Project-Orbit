package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Tracks active film controllers and clears persisted lamps immediately when a film stops.
 */
public final class FilmLightTracker
{
    private static final int MAX_DEPTH = 16;
    private static final List<BaseFilmController> LAST = new ArrayList<>();


    /**
     * Returns whether a character or group mask re-render pass is currently capturing.
     */
    public static boolean isMaskCapturing()
    {
        return LezyLightRenderer.isMaskCapturing();
    }


    /**
     * Collects every active film controller (playing films, recorder, and open editor controller).
     */
    public static List<BaseFilmController> controllers()
    {
        List<BaseFilmController> controllers = new ArrayList<>();

        try
        {
            controllers.addAll(BBSModClient.getFilms().getControllers());

            Recorder recorder = BBSModClient.getFilms().getRecorder();

            if (recorder != null)
            {
                controllers.add(recorder);
            }

            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

            if (dashboard != null
                && UIScreen.getCurrentMenu() == dashboard
                && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel
                && filmPanel.getController().editorController != null)
            {
                controllers.add(filmPanel.getController().editorController);
            }
        }
        catch (Throwable ignored)
        {}

        return controllers;
    }


    /**
     * Detects departed film controllers and removes their lights before {@link LightRegistry#beginFrame()}.
     */
    public static void beginFrame()
    {
        List<BaseFilmController> current = controllers();

        for (int i = 0; i < LAST.size(); i++)
        {
            BaseFilmController gone = LAST.get(i);

            if (!contains(current, gone))
            {
                dropLights(gone);
            }
        }

        LAST.clear();
        LAST.addAll(current);
    }


    private static boolean contains(List<BaseFilmController> controllers, BaseFilmController controller)
    {
        for (int i = 0; i < controllers.size(); i++)
        {
            if (controllers.get(i) == controller)
            {
                return true;
            }
        }

        return false;
    }


    private static void dropLights(BaseFilmController controller)
    {
        try
        {
            for (IEntity actor : controller.getEntities().values())
            {
                if (actor != null)
                {
                    dropForm(actor.getForm(), 0);
                }
            }
        }
        catch (Throwable ignored)
        {}
    }


    private static void dropForm(Form form, int depth)
    {
        if (form == null || depth > MAX_DEPTH)
        {
            return;
        }

        if (form instanceof LightForm)
        {
            LightRegistry.clearPersisted(form);
        }

        for (BodyPart part : form.parts.getList())
        {
            dropForm(part.getForm(), depth + 1);
        }
    }


    private FilmLightTracker()
    {}
}
