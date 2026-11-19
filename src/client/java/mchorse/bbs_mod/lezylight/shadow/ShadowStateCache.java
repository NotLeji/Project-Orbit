package mchorse.bbs_mod.lezylight.shadow;

import mchorse.bbs_mod.lezylight.Light;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-light cached transform, actor slot hysteresis, and dynamic-caster metadata across frames.
 */
final class ShadowStateCache
{
    private static final Map<Long, Persisted> PERSISTED = new HashMap<>();


    static long idOf(Light light)
    {
        return light.key == null ? System.identityHashCode(light) : light.key.hashCode();
    }


    static long actorId(long lightId, int slot)
    {
        return lightId ^ (0x9E3779B97F4A7C15L * (slot + 1L));
    }


    static Persisted get(long lightId)
    {
        return PERSISTED.get(lightId);
    }


    static Persisted getOrCreate(long lightId)
    {
        return PERSISTED.computeIfAbsent(lightId, (k) -> new Persisted());
    }


    static void applyPersisted(Light light)
    {
        if (light.shadowTile >= 0)
        {
            return;
        }

        Persisted saved = PERSISTED.get(idOf(light));

        if (saved != null)
        {
            light.shadowTile = saved.tile;
            light.shadowMatrix.set(saved.matrix);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                light.actorTile[slot] = saved.actorTile[slot];
                light.actorNear[slot] = saved.actorNear[slot];
                light.actorFar[slot] = saved.actorFar[slot];
                light.actorTan[slot] = saved.actorTan[slot];
                light.actorMatrix[slot].set(saved.actorMatrix[slot]);
            }
        }
    }


    static void forget(long lightId)
    {
        PERSISTED.remove(lightId);

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            ShadowAtlas.release(actorId(lightId, slot));
        }
    }


    static boolean isSameCachedState(Light a, Light b, int tileCount)
    {
        Persisted state = new Persisted();

        state.record(a, tileCount, false, 0, null);

        return state.sameState(b, tileCount);
    }


    static boolean detectCumulativeDriftOnDynamicReuse(double step, int steps)
    {
        Light light = new Light();

        light.type = Light.Type.POINT;
        light.range = 12F;

        Persisted state = new Persisted();

        state.record(light, 6, true, 1, null);

        for (int i = 0; i < steps; i++)
        {
            if (state.sameState(light, 6))
            {
                state.recordDynamic(true, 1, null);
            }

            light.x += step;
        }

        return !state.sameState(light, 6);
    }


    private ShadowStateCache()
    {}


    /**
     * Cached static shadow state and actor slot history for a single light.
     */
    static final class Persisted
    {
        int tile;
        final Matrix4f matrix = new Matrix4f();
        final int[] actorTile = {-1, -1, -1, -1};
        final float[] actorNear = new float[Light.ACTOR_SLOTS];
        final float[] actorFar = new float[Light.ACTOR_SLOTS];
        final float[] actorTan = new float[Light.ACTOR_SLOTS];
        final Matrix4f[] actorMatrix = {new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()};
        final boolean[] hasTarget = new boolean[Light.ACTOR_SLOTS];
        final double[] targetX = new double[Light.ACTOR_SLOTS];
        final double[] targetY = new double[Light.ACTOR_SLOTS];
        final double[] targetZ = new double[Light.ACTOR_SLOTS];
        final boolean[] snapValid = new boolean[Light.ACTOR_SLOTS];
        final double[] snapX = new double[Light.ACTOR_SLOTS];
        final double[] snapY = new double[Light.ACTOR_SLOTS];
        final double[] snapZ = new double[Light.ACTOR_SLOTS];
        final double[] snapDist = new double[Light.ACTOR_SLOTS];

        final int[] lastDynRects = new int[24];
        boolean valid;
        boolean staticValid;
        boolean hadDynamic;
        int lastDynMask;
        int tiles;
        double x;
        double y;
        double z;
        float dirX;
        float dirY;
        float dirZ;
        float range;
        float cosOuter;
        boolean dispersed;
        boolean groupFilter;
        int groupsHash;
        int occludersFrame = -1;
        int lastActorCount = -1;


        boolean sameState(Light light, int tileCount)
        {
            return this.tiles == tileCount
                && Math.abs(this.x - light.x) < 1e-4D
                && Math.abs(this.y - light.y) < 1e-4D
                && Math.abs(this.z - light.z) < 1e-4D
                && Math.abs(this.dirX - light.dirX) < 1e-4F
                && Math.abs(this.dirY - light.dirY) < 1e-4F
                && Math.abs(this.dirZ - light.dirZ) < 1e-4F
                && Math.abs(this.range - light.range) < 1e-4F
                && Math.abs(this.cosOuter - light.cosOuter) < 1e-4F
                && this.dispersed == (light.dispersion > 0.001F)
                && this.groupFilter == light.groupFilter
                && this.groupsHash == light.groups.hashCode();
        }


        void record(Light light, int tileCount, boolean dynamic, int dynMask, int[] dynRects)
        {
            this.valid = true;
            this.recordDynamic(dynamic, dynMask, dynRects);
            this.tiles = tileCount;
            this.x = light.x;
            this.y = light.y;
            this.z = light.z;
            this.dirX = light.dirX;
            this.dirY = light.dirY;
            this.dirZ = light.dirZ;
            this.range = light.range;
            this.cosOuter = light.cosOuter;
            this.dispersed = light.dispersion > 0.001F;
            this.groupFilter = light.groupFilter;
            this.groupsHash = light.groups.hashCode();
        }


        void recordDynamic(boolean dynamic, int dynMask, int[] dynRects)
        {
            this.hadDynamic = dynamic;
            this.lastDynMask = dynMask;

            if (dynamic)
            {
                if (dynRects != null)
                {
                    System.arraycopy(dynRects, 0, this.lastDynRects, 0, 24);
                }
                else
                {
                    for (int f = 0; f < 6; f++)
                    {
                        this.lastDynRects[f * 4] = 0;
                        this.lastDynRects[f * 4 + 1] = 0;
                        this.lastDynRects[f * 4 + 2] = ShadowAtlas.TILE_SIZE;
                        this.lastDynRects[f * 4 + 3] = ShadowAtlas.TILE_SIZE;
                    }
                }
            }
        }
    }
}
