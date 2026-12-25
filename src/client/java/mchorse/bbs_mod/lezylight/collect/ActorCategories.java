package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.replays.Character;

import java.util.Set;

/**
 * Replay-category membership helpers shared across light group masks and filters.
 */
public final class ActorCategories
{
    /**
     * Returns the normalized category string for replay {@code replayId}, or empty string.
     */
    public static String categoryOf(BaseProjectController controller, String replayId)
    {
        if (controller == null || controller.film == null || replayId == null)
        {
            return "";
        }

        for (Character replay : controller.film.replays.getList())
        {
            if (replayId.equals(replay.getId()))
            {
                return Character.normalizeCategory(replay.category.get());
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
