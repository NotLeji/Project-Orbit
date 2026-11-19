package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Tracks active film controllers and clears persisted lamps immediately when a film stops.
 */
public final class FilmLightTracker
{
    private static final int MAX_DEPTH = 16;
    private static final List<BaseFilmController> LAST = new ArrayList<>();


    /**
     * Returns the active open film panel when the dashboard is currently displayed, or {@code null}.
     */
    public static UIFilmPanel openFilmPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null || UIScreen.getCurrentMenu() != dashboard)
        {
            return null;
        }

        return dashboard.getPanel(UIFilmPanel.class);
    }


    /**
     * Visits every {@link LightForm} in {@code form} and its part subtree up to {@value #MAX_DEPTH} levels.
     */
    public static void walkLightForms(Form form, Consumer<LightForm> visitor)
    {
        walkLightForms(form, 0, visitor);
    }


    private static void walkLightForms(Form form, int depth, Consumer<LightForm> visitor)
    {
        if (form == null || depth > MAX_DEPTH)
        {
            return;
        }

        if (form instanceof LightForm lightForm)
        {
            visitor.accept(lightForm);
        }

        for (BodyPart part : form.parts.getList())
        {
            walkLightForms(part.getForm(), depth + 1, visitor);
        }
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

            UIFilmPanel filmPanel = openFilmPanel();

            if (filmPanel != null && filmPanel.getController().editorController != null)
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
                    walkLightForms(actor.getForm(), LightRegistry::clearPersisted);
                }
            }
        }
        catch (Throwable ignored)
        {}
    }


    private FilmLightTracker()
    {}
}
