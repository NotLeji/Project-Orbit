package mchorse.bbs_mod.lezylight.shadow;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-frame shadow candidate culling, priority sorting, budgeting, and rebake throttling.
 */
final class ShadowCandidates
{
    private static final int AUTO_SPLIT_THRESHOLD = Integer.getInteger("lezylight.shadow.splitthreshold", 6);
    private static final boolean NO_CULL = System.getProperty("lezylight.opt.nocull") != null;
    private static final boolean NO_LEASE_PRIO = System.getProperty("lezylight.shadow.noleaseprio") != null;
    private static final boolean NO_BUDGET = System.getProperty("lezylight.opt.nobudget") != null;
    private static final boolean NO_DYNCADENCE = System.getProperty("lezylight.shadow.nodyncadence") != null;
    private static final boolean FAST_SHADOWS_PROP = Boolean.getBoolean("lezylight.shadow.fast");

    private static final List<Light> CANDIDATES = new ArrayList<>(64);
    private static final Set<Long> BUDGETED_IDS = new HashSet<>();
    private static final Set<Long> PENDING_IDS = new HashSet<>();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
    private static final Comparator<Light> LEASE_PRIO = ShadowCandidates::compareLeasePriority;

    private static double leaseCamX;
    private static double leaseCamY;
    private static double leaseCamZ;
    private static boolean hasFrustum;
    private static int rebakeBudget;
    private static int mandatoryBudget;
    private static int pending;


    static void setFrustum(Matrix4f viewProj)
    {
        if (viewProj != null)
        {
            FRUSTUM.set(viewProj);
            hasFrustum = true;
        }
        else
        {
            hasFrustum = false;
        }
    }


    static void clearFrustum()
    {
        hasFrustum = false;
    }


    static boolean castsShadow(Light light)
    {
        return light.shadows && light.type != Light.Type.AMBIENT && light.intensity > 0.001F;
    }


    static boolean shouldUseSplit(int mode, boolean dedicatedGpu, int shadowedCount)
    {
        if (FAST_SHADOWS_PROP || mode == LezyLightAPI.OPT_ON)
        {
            return true;
        }

        if (mode == LezyLightAPI.OPT_AUTO)
        {
            return dedicatedGpu || shadowedCount >= AUTO_SPLIT_THRESHOLD;
        }

        return false;
    }


    static boolean isCulled(double camX, double camY, double camZ, Quaternionf rotation, Light light)
    {
        double dx = light.x - camX;
        double dy = light.y - camY;
        double dz = light.z - camZ;
        Vector3f forward = rotation.transform(new Vector3f(0F, 0F, -1F));

        return dx * forward.x + dy * forward.y + dz * forward.z < -light.range;
    }


    static boolean isCulled(double camX, double camY, double camZ, Matrix4f viewProj, Light light)
    {
        if (light.range <= 0F || !Float.isFinite(light.range))
        {
            return false;
        }

        FrustumIntersection frustum = new FrustumIntersection(viewProj);

        return !frustum.testSphere((float) (light.x - camX), (float) (light.y - camY),
            (float) (light.z - camZ), light.range * 1.05F);
    }


    static boolean isCulled(Light light)
    {
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d cam = camera.getPos();

        if (hasFrustum && light.range > 0F && Float.isFinite(light.range))
        {
            return !FRUSTUM.testSphere((float) (light.x - cam.x), (float) (light.y - cam.y),
                (float) (light.z - cam.z), light.range * 1.05F);
        }

        return isCulled(cam.x, cam.y, cam.z, camera.getRotation(), light);
    }


    static boolean isNoCull()
    {
        return NO_CULL;
    }


    static boolean isNoBudget()
    {
        return NO_BUDGET;
    }


    static boolean isCadenceSkip(int frameIndex, long lightId)
    {
        return isCadenceSkip(frameIndex, lightId, LezyLightAPI.dynCadence(),
            LezyLightAPI.isExporting(), NO_DYNCADENCE);
    }


    static boolean isCadenceSkip(int frameIndex, long lightId, int cadence, boolean exporting, boolean noDynCadence)
    {
        return !noDynCadence && !exporting && cadence > 1 && Math.floorMod(frameIndex + (int) lightId, cadence) != 0;
    }


    static int prepare(List<Light> lights, Vec3d cam)
    {
        CANDIDATES.clear();

        float maxPointDist = LezyLightAPI.pointShadowMaxDistance();
        double maxPointDistSq = maxPointDist < Float.MAX_VALUE ? (double) maxPointDist * maxPointDist : Double.MAX_VALUE;

        for (Light light : lights)
        {
            light.shadowTile = -1;
            Arrays.fill(light.actorTile, -1);

            if (!castsShadow(light))
            {
                continue;
            }

            if (!NO_CULL && isCulled(light))
            {
                ShadowStateCache.applyPersisted(light);

                continue;
            }

            if (maxPointDist < Float.MAX_VALUE && ShadowMapper.usesCube(light))
            {
                double dx = light.x - cam.x;
                double dy = light.y - cam.y;
                double dz = light.z - cam.z;

                if (dx * dx + dy * dy + dz * dz > maxPointDistSq)
                {
                    continue;
                }
            }

            CANDIDATES.add(light);
        }

        if (CANDIDATES.isEmpty())
        {
            ShadowBudget.select(Collections.emptyList(), 0, ShadowStateCache::idOf, BUDGETED_IDS);

            return 0;
        }

        if (!NO_LEASE_PRIO && CANDIDATES.size() > 1)
        {
            leaseCamX = cam.x;
            leaseCamY = cam.y;
            leaseCamZ = cam.z;
            CANDIDATES.sort(LEASE_PRIO);
        }

        ShadowBudget.select(CANDIDATES, LezyLightAPI.shadowBudget(), ShadowStateCache::idOf, BUDGETED_IDS);
        CANDIDATES.removeIf(light -> !BUDGETED_IDS.contains(ShadowStateCache.idOf(light)));

        int neededTiles = 0;

        for (Light light : CANDIDATES)
        {
            neededTiles += ShadowMapper.usesCube(light) ? 6 : 1;
        }

        return neededTiles;
    }


    static int count()
    {
        return CANDIDATES.size();
    }


    static void resetRebakeBudgets(boolean exporting, int presetRebake)
    {
        rebakeBudget = exporting ? Integer.MAX_VALUE : presetRebake;
        mandatoryBudget = exporting ? Integer.MAX_VALUE : presetRebake;
    }


    static List<Light> orderedSnapshot()
    {
        List<Light> snapshot = new ArrayList<>(CANDIDATES);

        if (!PENDING_IDS.isEmpty())
        {
            List<Light> ordered = new ArrayList<>(snapshot.size());

            for (Light light : snapshot)
            {
                if (PENDING_IDS.contains(ShadowStateCache.idOf(light)))
                {
                    ordered.add(light);
                }
            }

            for (Light light : snapshot)
            {
                if (!PENDING_IDS.contains(ShadowStateCache.idOf(light)))
                {
                    ordered.add(light);
                }
            }

            snapshot = ordered;
            PENDING_IDS.clear();
        }

        return snapshot;
    }


    static boolean consumeRebakeBudget(long id, boolean mandatory)
    {
        if (mandatory)
        {
            if (mandatoryBudget <= 0)
            {
                PENDING_IDS.add(id);
                pending++;

                return false;
            }

            mandatoryBudget--;

            return true;
        }

        if (rebakeBudget <= 0)
        {
            PENDING_IDS.add(id);
            pending++;

            return false;
        }

        rebakeBudget--;

        return true;
    }


    static void removePending(long lightId)
    {
        PENDING_IDS.remove(lightId);
    }


    static boolean hasPending()
    {
        return !PENDING_IDS.isEmpty();
    }


    static int pendingCount()
    {
        return pending;
    }


    private static int compareLeasePriority(Light a, Light b)
    {
        double dax = a.x - leaseCamX;
        double day = a.y - leaseCamY;
        double daz = a.z - leaseCamZ;
        double dbx = b.x - leaseCamX;
        double dby = b.y - leaseCamY;
        double dbz = b.z - leaseCamZ;
        double pa = (a.intensity * a.range) / Math.max(Math.sqrt(dax * dax + day * day + daz * daz), 1D);
        double pb = (b.intensity * b.range) / Math.max(Math.sqrt(dbx * dbx + dby * dby + dbz * dbz), 1D);

        return Double.compare(pb, pa);
    }


    private ShadowCandidates()
    {}
}
