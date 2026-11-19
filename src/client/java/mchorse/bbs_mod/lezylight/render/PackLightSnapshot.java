package mchorse.bbs_mod.lezylight.render;

import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.iris.PackPatcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Pooled frame-synced light snapshot shared between Iris pack uploads and post air passes.
 */
public final class PackLightSnapshot
{
    private static final List<Light> SNAPSHOT = new ArrayList<>();
    private static final List<Light> POOL = new ArrayList<>();


    /**
     * Clears the cached pack light snapshot.
     */
    public static void clear()
    {
        SNAPSHOT.clear();
    }


    /**
     * Captures the exact light snapshot uploaded for Iris packs so air passes stay frame-synced.
     */
    public static void capture(List<Light> lights)
    {
        SNAPSHOT.clear();

        int used = 0;

        for (Light light : lights)
        {
            if (!VolumetricPass.volumetricEligible(light) && !DustPass.eligible(light) && !FlarePass.eligible(light))
            {
                continue;
            }

            Light copy;

            if (used < POOL.size())
            {
                copy = POOL.get(used);
            }
            else
            {
                copy = new Light();
                POOL.add(copy);
            }

            used++;
            copy.copyFrom(light);
            copy.shadowTile = light.shadowTile;
            copy.shadowMatrix.set(light.shadowMatrix);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                copy.actorTile[slot] = light.actorTile[slot];
                copy.actorNear[slot] = light.actorNear[slot];
                copy.actorFar[slot] = light.actorFar[slot];
                copy.actorTan[slot] = light.actorTan[slot];
                copy.actorMatrix[slot].set(light.actorMatrix[slot]);
            }

            SNAPSHOT.add(copy);
        }
    }


    /**
     * Returns the frame light list for post air passes (snapshot for patched Iris packs, registry otherwise).
     */
    public static List<Light> activeLights()
    {
        boolean packPatched = IrisCompat.packInUse() && PackPatcher.isCurrentPackPatched();

        return packPatched ? SNAPSHOT : LightRegistry.getLights();
    }


    private PackLightSnapshot()
    {}
}
