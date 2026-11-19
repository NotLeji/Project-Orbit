package mchorse.bbs_mod.lezylight.shadow;

import mchorse.bbs_mod.lezylight.Light;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

/**
 * Hysteresis-stabilized per-frame shadow caster budget selector.
 */
public final class ShadowBudget
{
    private static final int HOLD_FRAMES = 20;
    private static final int HYSTERESIS_RANKS = 2;
    private static final Map<Long, Integer> HELD = new HashMap<>();


    /**
     * Selects up to {@code budget} light ids from {@code orderedCandidates}, preserving prior winners to avoid popping.
     */
    public static void select(List<Light> orderedCandidates, int budget,
        ToLongFunction<Light> idFn, Set<Long> outSelected)
    {
        outSelected.clear();

        if (budget <= 0 || orderedCandidates.isEmpty())
        {
            HELD.clear();

            return;
        }

        int count = orderedCandidates.size();

        if (budget >= count)
        {
            for (int i = 0; i < count; i++)
            {
                outSelected.add(idFn.applyAsLong(orderedCandidates.get(i)));
            }

            updateHeld(outSelected);

            return;
        }

        /* Pass 1: retain previously shadowed lights while held or within hysteresis rank slack. */
        for (int i = 0; i < count && outSelected.size() < budget; i++)
        {
            long id = idFn.applyAsLong(orderedCandidates.get(i));
            Integer hold = HELD.get(id);

            if (hold != null && (hold > 0 || i < budget + HYSTERESIS_RANKS))
            {
                outSelected.add(id);
            }
        }

        /* Pass 2: fill any remaining budget slots in strict priority order. */
        for (int i = 0; i < count && outSelected.size() < budget; i++)
        {
            long id = idFn.applyAsLong(orderedCandidates.get(i));

            outSelected.add(id);
        }

        updateHeld(outSelected);
    }


    /**
     * Clears retained hysteresis state for headless unit tests.
     */
    public static void resetForTest()
    {
        HELD.clear();
    }


    private static void updateHeld(Set<Long> selected)
    {
        HELD.keySet().retainAll(selected);

        for (Map.Entry<Long, Integer> entry : HELD.entrySet())
        {
            int remaining = entry.getValue();

            if (remaining > 0)
            {
                entry.setValue(remaining - 1);
            }
        }

        for (Long id : selected)
        {
            HELD.putIfAbsent(id, HOLD_FRAMES);
        }
    }


    private ShadowBudget()
    {}
}
