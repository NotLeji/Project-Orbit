package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;

import java.util.List;
import java.util.Set;

/**
 * Replay-category membership helpers shared across light group masks and filters.
 */
public final class ActorCategories
{
    /**
     * Returns the normalized category string for replay {@code index}, or empty string.
     */
    public static String categoryOf(BaseFilmController controller, int index)
    {
        if (controller == null || controller.film == null)
        {
            return "";
        }

        List<Replay> replays = controller.film.replays.getList();

        if (index < 0 || index >= replays.size())
        {
            return "";
        }

        return Replay.normalizeCategory(replays.get(index).category.get());
    }


    /**
     * Returns the normalized category string for replay {@code replayId}, or empty string.
     */
    public static String categoryOf(BaseFilmController controller, String replayId)
    {
        if (controller == null || controller.film == null || replayId == null)
        {
            return "";
        }

        for (Replay replay : controller.film.replays.getList())
        {
            if (replayId.equals(replay.getId()))
            {
                return Replay.normalizeCategory(replay.category.get());
            }
        }

        return "";
    }


    /**
     * Returns whether a lamp with {@code groups} filter set is allowed to light {@code category}.
     */
    public static boolean allowed(Set<String> groups, String category)
    {
        return groups.isEmpty() || groups.contains(category);
    }


    private ActorCategories()
    {}
}
