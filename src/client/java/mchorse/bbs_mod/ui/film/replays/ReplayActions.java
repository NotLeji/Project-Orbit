package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Bulk replay duplication by count, for the crowd scenes a film can need: the number asked for is
 * a target for the whole selection, not a per-replay count.
 *
 * <p>Each picked replay with more than one share gets its own category, and the original moves into
 * it and counts as the first of its share — so a share of 50 means 49 copies, not 50. A remainder
 * that does not divide evenly goes to the earlier picks, one each, so 150 over four is 38,38,37,37
 * rather than a pile on the last one, and a total at or below the pick count leaves every replay
 * where it was.</p>
 *
 * <p>The whole change happens in one unmergeable edit on the film, so the original categories and
 * the new replays go back in a single undo step.</p>
 */
public final class ReplayActions
{
    /**
     * Grows the picked replays into numbered categories until they hold {@code total} replays
     * between them.
     *
     * @return the last copy made, for the caller to scroll to, or null when nothing was made
     */
    public static Replay duplicateToTotal(Film film, List<Replay> selected, int total)
    {
        return duplicateToTotal(film, selected, total, null);
    }


    /**
     * Grows the picked replays into numbered categories until they hold {@code total} replays
     * between them, optionally recording every newly created normalized category in {@code createdCategories}.
     *
     * @return the last copy made, for the caller to scroll to, or null when nothing was made
     */
    public static Replay duplicateToTotal(Film film, List<Replay> selected, int total, List<String> createdCategories)
    {
        if (film == null || selected.isEmpty() || total <= 0)
        {
            return null;
        }

        Replay[] last = new Replay[1];

        BaseValue.edit(film, IValueListener.FLAG_UNMERGEABLE, (edited) ->
        {
            int[] split = shares(selected.size(), total);
            Set<String> used = usedCategories(film);

            for (int i = 0; i < split.length; i++)
            {
                int share = split[i];

                if (share <= 1)
                {
                    continue;
                }

                Replay source = selected.get(i);
                String category = uniqueCategory(used, categoryBase(source.getName()));
                Replay previous = null;

                film.replayCategories.ensure(category);
                source.category.set(category);
                used.add(category);

                if (createdCategories != null)
                {
                    createdCategories.add(category);
                }

                for (int copy = 1; copy < share; copy++)
                {
                    previous = film.replays.addReplay();
                    previous.copy(source);

                    /* A crowd copy is not the one the film is watched through. */
                    previous.fp.set(false);

                    last[0] = previous;
                }
            }
        });

        return last[0];
    }

    /**
     * How {@code total} replays divide between {@code count} picks: the whole part each, and the
     * remainder handed to the earlier picks one apiece. A total below the pick count gives the
     * first picks a single share and the rest none.
     */
    public static int[] shares(int count, int total)
    {
        int[] shares = new int[Math.max(count, 0)];

        if (count <= 0)
        {
            return shares;
        }

        int base = total / count;
        int remainder = total % count;

        for (int i = 0; i < count; i++)
        {
            shares[i] = base + (i < remainder ? 1 : 0);
        }

        return shares;
    }

    /** Categories a new one must not collide with: the empty folders count too. */
    private static Set<String> usedCategories(Film film)
    {
        Set<String> used = new HashSet<>(film.replayCategories.getPaths());

        for (Replay replay : film.replays.getList())
        {
            used.add(Replay.normalizeCategory(replay.category.get()));
        }

        return used;
    }

    /**
     * The picked replay's name flattened into a single folder segment: a model path such as
     * {@code "player/steve"} would otherwise quietly build a folder tree of its own.
     */
    public static String categoryBase(String name)
    {
        String cleaned = name == null ? "" : name.replace('/', ' ').replace('\\', ' ').trim();

        if (cleaned.isEmpty())
        {
            cleaned = "Replay";
        }

        return cleaned + " D #";
    }


    public static String uniqueCategory(Set<String> used, String prefix)
    {
        for (int i = 1; i < 10000; i++)
        {
            String candidate = Replay.normalizeCategory(prefix + i);

            if (!used.contains(candidate))
            {
                return candidate;
            }
        }

        return Replay.normalizeCategory(prefix + System.nanoTime());
    }


    private ReplayActions()
    {}
}
