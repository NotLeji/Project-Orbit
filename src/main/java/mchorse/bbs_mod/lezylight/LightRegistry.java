package mchorse.bbs_mod.lezylight;

import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Per-frame registry gathering authored and programmatic lights with pooling and frustum-cull grace.
 */
public final class LightRegistry
{
    public static final int MAX_LIGHTS = 4096;

    private static final int PERSIST_GRACE = 120;
    private static final boolean DEBUG = System.getProperty("lezylight.persist.debug") != null;
    private static final boolean SWEEP_DEBUG = System.getProperty("lezylight.sweep.debug") != null;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static final List<Light> POOL = new ArrayList<>();
    private static final List<Light> ACTIVE = new ArrayList<>();
    private static final Set<Object> SEEN = new HashSet<>();
    private static final Map<Object, Light> PERSIST = new LinkedHashMap<>();
    private static final Map<Object, Integer> PERSIST_TTL = new HashMap<>();
    private static final List<Light> MERGED = new ArrayList<>();
    private static final List<Light> SORTED = new ArrayList<>();
    private static final Comparator<Light> BY_IMPORTANCE = (a, b) -> Float.compare(b.cachedImportance, a.cachedImportance);

    private static int poolCursor;
    private static int dropped;
    private static int mutation;
    private static int mergedStamp = -1;
    private static List<Light> mergedCache = ACTIVE;
    private static int sortedStamp = -1;
    private static double sortedCamX;
    private static double sortedCamY;
    private static double sortedCamZ;
    private static int clearPendingFrames;
    private static BlockPos killedBlock;
    private static int killedFrames;


    /**
     * Ages persisted entries, refreshes active keyed lights, prunes ghosts, and resets per-frame state.
     */
    public static void beginFrame()
    {
        if (killedFrames > 0 && --killedFrames == 0)
        {
            killedBlock = null;
        }

        if (DEBUG)
        {
            LOG.info("beginFrame start: persist={}, active(prev)={}", PERSIST.size(), ACTIVE.size());
        }

        agePersisted();

        if (clearPendingFrames > 0)
        {
            clearPendingFrames--;
        }
        else
        {
            adoptVolatileKeys();
            refreshPersisted();
            pruneGhosts();
        }

        ACTIVE.clear();
        SEEN.clear();
        poolCursor = 0;
        dropped = 0;
        mutation++;
    }


    /**
     * Takes a pooled light for this frame or returns {@code null} when the ceiling is reached.
     */
    public static Light submit()
    {
        if (ACTIVE.size() >= MAX_LIGHTS)
        {
            dropped++;

            return null;
        }

        Light light;

        if (poolCursor < POOL.size())
        {
            light = POOL.get(poolCursor).reset();
        }
        else
        {
            light = new Light();
            POOL.add(light);
        }

        poolCursor++;
        ACTIVE.add(light);
        mutation++;

        return light;
    }


    /**
     * Submits a deduplicated light identified by {@code key}, returning {@code null} if already present.
     */
    public static Light submit(Object key)
    {
        if (key != null && !SEEN.add(key))
        {
            return null;
        }

        Light light = submit();

        if (light != null)
        {
            light.key = key;
        }

        return light;
    }


    /**
     * Returns an abandoned light back to the pool when discarded immediately after submission.
     */
    public static void discard(Light light)
    {
        if (light == null)
        {
            return;
        }

        int last = ACTIVE.size() - 1;

        if (last >= 0 && ACTIVE.get(last) == light)
        {
            ACTIVE.remove(last);
            poolCursor--;
            mutation++;

            if (light.key != null)
            {
                SEEN.remove(light.key);
            }
        }
    }


    /**
     * Returns all active and persisted lights for this frame.
     */
    public static List<Light> getLights()
    {
        return merged();
    }


    /**
     * Returns at most {@code limit} lights ranked by importance relative to the camera.
     */
    public static List<Light> getLights(double camX, double camY, double camZ, int limit)
    {
        if (limit <= 0)
        {
            return Collections.emptyList();
        }

        List<Light> all = merged();

        if (all.isEmpty())
        {
            return all;
        }

        if (sortedStamp != mutation || sortedCamX != camX || sortedCamY != camY || sortedCamZ != camZ)
        {
            SORTED.clear();

            for (int i = 0; i < all.size(); i++)
            {
                Light light = all.get(i);

                light.cachedImportance = light.importance(camX, camY, camZ);
                SORTED.add(light);
            }

            if (SORTED.size() > 1)
            {
                SORTED.sort(BY_IMPORTANCE);
            }

            sortedStamp = mutation;
            sortedCamX = camX;
            sortedCamY = camY;
            sortedCamZ = camZ;
        }

        return limit >= SORTED.size() ? SORTED : SORTED.subList(0, limit);
    }


    /**
     * Returns how many submissions were refused this frame due to {@link #MAX_LIGHTS}.
     */
    public static int getDropped()
    {
        return dropped;
    }


    /**
     * Returns the count of lights submitted in the current frame.
     */
    public static int getCount()
    {
        return ACTIVE.size();
    }


    /**
     * Returns the persisted light snapshot for {@code key}, or {@code null}.
     */
    public static Light getPersisted(Object key)
    {
        return PERSIST.get(key);
    }


    /**
     * Finds a uniquely matching persisted light by serialized form id.
     */
    public static Light findPersistedByFormId(String formId)
    {
        return findUniqueByFormId(PERSIST.values(), formId);
    }


    /**
     * Finds a uniquely matching active light by serialized form id.
     */
    public static Light findActiveByFormId(String formId)
    {
        return findUniqueByFormId(ACTIVE, formId);
    }


    /**
     * Refreshes grace for {@code key} when already persisted.
     */
    public static void touch(Object key)
    {
        if (PERSIST_TTL.containsKey(key))
        {
            PERSIST_TTL.put(key, PERSIST_GRACE);
        }
    }


    /**
     * Refreshes grace for all persisted lights during preview/editor sessions.
     */
    public static void touchAll()
    {
        for (Map.Entry<Object, Integer> entry : PERSIST_TTL.entrySet())
        {
            entry.setValue(PERSIST_GRACE);
        }
    }


    /**
     * Immediately removes a keyed light from active, merged, and persisted storage.
     */
    public static void clearPersisted(Object key)
    {
        if (DEBUG)
        {
            LOG.info("clearPersisted: {}", keyName(key));
        }

        PERSIST.remove(key);
        PERSIST_TTL.remove(key);
        ACTIVE.removeIf(light -> Objects.equals(light.key, key));
        MERGED.removeIf(light -> Objects.equals(light.key, key));
        mutation++;
    }


    /**
     * Immediately clears all lights associated with {@code formId}.
     */
    public static void clearByFormId(String formId)
    {
        if (formId == null || formId.isEmpty())
        {
            return;
        }

        List<Object> keys = new ArrayList<>();

        for (Map.Entry<Object, Light> entry : PERSIST.entrySet())
        {
            if (formId.equals(entry.getValue().formId))
            {
                keys.add(entry.getKey());
            }
        }

        if (SWEEP_DEBUG || DEBUG)
        {
            LOG.info("clearByFormId: {} -> {} persisted keys", formId, keys.size());
        }

        for (Object key : keys)
        {
            clearPersisted(key);
        }

        ACTIVE.removeIf(light -> formId.equals(light.formId));
        MERGED.removeIf(light -> formId.equals(light.formId));
        mutation++;
    }


    /**
     * Returns whether {@code pos} is in the post-break cooldown window.
     */
    public static boolean isKilled(BlockPos pos)
    {
        return killedFrames > 0 && pos != null && pos.equals(killedBlock);
    }


    /**
     * Clears all lights belonging to the model block at {@code pos} and starts a brief cooldown.
     */
    public static void clearPersistedAtBlock(BlockPos pos)
    {
        for (Iterator<Map.Entry<Object, Light>> it = PERSIST.entrySet().iterator(); it.hasNext(); )
        {
            Map.Entry<Object, Light> entry = it.next();

            if (pos.equals(entry.getValue().sourceBlock))
            {
                PERSIST_TTL.remove(entry.getKey());
                it.remove();
            }
        }

        ACTIVE.removeIf(light -> pos.equals(light.sourceBlock));
        MERGED.removeIf(light -> pos.equals(light.sourceBlock));
        mutation++;

        killedBlock = pos;
        killedFrames = 10;
    }


    /**
     * Clears every persisted light and skips re-persisting stale editor frames briefly.
     */
    public static void clearAllPersisted()
    {
        PERSIST.clear();
        PERSIST_TTL.clear();
        clearPendingFrames = 3;
        mutation++;
    }


    private static void agePersisted()
    {
        for (Iterator<Map.Entry<Object, Integer>> it = PERSIST_TTL.entrySet().iterator(); it.hasNext(); )
        {
            Map.Entry<Object, Integer> entry = it.next();
            int ttl = entry.getValue() - 1;

            if (ttl <= 0)
            {
                PERSIST.remove(entry.getKey());
                it.remove();
            }
            else
            {
                entry.setValue(ttl);
            }
        }
    }


    private static void adoptVolatileKeys()
    {
        for (int i = 0; i < ACTIVE.size(); i++)
        {
            Light light = ACTIVE.get(i);

            if (light.key == null || (light.key instanceof LampKey lampKey && lampKey.stableHost()))
            {
                continue;
            }

            Iterator<Map.Entry<Object, Light>> it = PERSIST.entrySet().iterator();

            while (it.hasNext())
            {
                Map.Entry<Object, Light> entry = it.next();
                Light persisted = entry.getValue();

                if (entry.getKey().equals(light.key)
                    || (entry.getKey() instanceof LampKey lampKey && lampKey.stableHost())
                    || persisted.type != light.type
                    || !withinHalfBlock(persisted, light))
                {
                    continue;
                }

                Object adopted = entry.getKey();

                PERSIST_TTL.remove(adopted);
                it.remove();
                light.key = adopted;
                break;
            }
        }
    }


    private static void refreshPersisted()
    {
        for (int i = 0; i < ACTIVE.size(); i++)
        {
            Light light = ACTIVE.get(i);

            if (light.key == null)
            {
                continue;
            }

            Light copy = PERSIST.get(light.key);

            if (copy == null)
            {
                copy = new Light();
                PERSIST.put(light.key, copy);
            }

            copy.copyFrom(light);
            PERSIST_TTL.put(light.key, PERSIST_GRACE);
        }
    }


    private static void pruneGhosts()
    {
        for (int i = 0; i < ACTIVE.size(); i++)
        {
            Light light = ACTIVE.get(i);

            if (light.key == null)
            {
                continue;
            }

            Iterator<Map.Entry<Object, Light>> it = PERSIST.entrySet().iterator();

            while (it.hasNext())
            {
                Map.Entry<Object, Light> entry = it.next();
                Light persisted = entry.getValue();

                if (entry.getKey().equals(light.key))
                {
                    continue;
                }

                boolean sameSpot = withinHalfBlock(persisted, light);
                boolean recreated = light.formId != null && !light.formId.isEmpty()
                    && light.formId.equals(persisted.formId)
                    && !SEEN.contains(entry.getKey());

                if (sameSpot || recreated)
                {
                    PERSIST_TTL.remove(entry.getKey());
                    it.remove();
                    mutation++;
                }
            }
        }
    }


    private static boolean withinHalfBlock(Light a, Light b)
    {
        return Math.abs(a.x - b.x) < 0.5D
            && Math.abs(a.y - b.y) < 0.5D
            && Math.abs(a.z - b.z) < 0.5D;
    }


    private static List<Light> merged()
    {
        if (mergedStamp == mutation)
        {
            return mergedCache;
        }

        mergedStamp = mutation;

        if (PERSIST.isEmpty())
        {
            mergedCache = ACTIVE;

            return ACTIVE;
        }

        mergedCache = MERGED;
        MERGED.clear();
        MERGED.addAll(ACTIVE);

        for (Map.Entry<Object, Light> entry : PERSIST.entrySet())
        {
            if (SEEN.contains(entry.getKey()))
            {
                continue;
            }

            Light persisted = entry.getValue();

            if (hasActiveAtSamePosition(persisted))
            {
                continue;
            }

            MERGED.add(persisted);
        }

        return MERGED;
    }


    private static boolean hasActiveAtSamePosition(Light light)
    {
        double epsilon = 0.001D;

        for (int i = 0; i < ACTIVE.size(); i++)
        {
            Light other = ACTIVE.get(i);

            if (Math.abs(light.x - other.x) < epsilon
                && Math.abs(light.y - other.y) < epsilon
                && Math.abs(light.z - other.z) < epsilon)
            {
                return true;
            }
        }

        return false;
    }


    private static Light findUniqueByFormId(Iterable<Light> source, String formId)
    {
        if (formId == null || formId.isEmpty())
        {
            return null;
        }

        Light found = null;

        for (Light light : source)
        {
            if (formId.equals(light.formId))
            {
                if (found != null)
                {
                    return null;
                }

                found = light;
            }
        }

        return found;
    }


    private static String keyName(Object key)
    {
        if (key == null)
        {
            return "null";
        }

        if (key instanceof LampKey)
        {
            return key + " (" + key.hashCode() + ")";
        }

        return key.getClass().getSimpleName() + "@" + System.identityHashCode(key);
    }


    private LightRegistry()
    {}
}
