package mchorse.bbs_mod.lezylight.shadow;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import net.minecraft.util.math.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Dedicated zoom-in actor shadow tile selection, slot affinity hysteresis, and cone framing.
 */
final class ActorShadowTiles
{
    private static final float ACTOR_FIT_RADIUS = 1.6F;


    static List<double[]> nearestActors(Light light, ShadowStateCache.Persisted saved)
    {
        double candReach = light.range + 1.2D;
        double candReachSq = candReach * candReach;
        List<double[]> result = new ArrayList<>(Light.ACTOR_SLOTS + 1);

        for (ShadowCasters.EntityEntry entity : ShadowCasters.entities())
        {
            if (entity.centerDistSq > 0.02D && entity.centerDistSq <= candReachSq)
            {
                insertCandidate(result, entity.x, entity.centerY, entity.z,
                    entity.centerDistSq, 1D, orderKey(saved, entity.centerDistSq, entity.x, entity.centerY, entity.z));
            }
        }

        for (ShadowCasters.ActorEntry actor : ShadowCasters.actors())
        {
            double dx = actor.tx - light.x;
            double dy = actor.ty - light.y;
            double dz = actor.tz - light.z;
            double d2 = dx * dx + dy * dy + dz * dz;

            if (d2 > 0.02D && d2 <= candReachSq)
            {
                insertCandidate(result, actor.tx, actor.ty, actor.tz,
                    d2, 0D, orderKey(saved, d2, actor.tx, actor.ty, actor.tz));
            }
        }

        for (ShadowCasters.ModelBlockEntry entry : ShadowCasters.modelBlocks())
        {
            BlockPos pos = entry.block.getPos();

            if (pos.equals(light.sourceBlock) || entry.props.getForm() instanceof LightForm)
            {
                continue;
            }

            double ey = entry.y + 0.4D;
            double dx = entry.x - light.x;
            double dy = ey - light.y;
            double dz = entry.z - light.z;
            double d2 = dx * dx + dy * dy + dz * dz;

            if (d2 > 0.02D && d2 <= candReachSq)
            {
                insertCandidate(result, entry.x, ey, entry.z,
                    d2, 0D, orderKey(saved, d2, entry.x, ey, entry.z));
            }
        }

        return result;
    }


    static void assignTargets(ShadowStateCache.Persisted saved, List<double[]> actors, int[] out)
    {
        Arrays.fill(out, -1);

        for (int s = 0; s < Light.ACTOR_SLOTS; s++)
        {
            if (!saved.hasTarget[s])
            {
                continue;
            }

            for (int c = 0; c < actors.size(); c++)
            {
                boolean taken = false;

                for (int earlier = 0; earlier < s; earlier++)
                {
                    if (out[earlier] == c)
                    {
                        taken = true;

                        break;
                    }
                }

                if (taken)
                {
                    continue;
                }

                double[] candidate = actors.get(c);
                double dx = candidate[0] - saved.targetX[s];
                double dy = candidate[1] - saved.targetY[s];
                double dz = candidate[2] - saved.targetZ[s];

                if (dx * dx + dy * dy + dz * dz <= 0.5625D)
                {
                    out[s] = c;
                    saved.targetX[s] = candidate[0];
                    saved.targetY[s] = candidate[1];
                    saved.targetZ[s] = candidate[2];

                    break;
                }
            }
        }

        for (int c = 0; c < actors.size(); c++)
        {
            boolean claimed = false;

            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (out[s] == c)
                {
                    claimed = true;

                    break;
                }
            }

            if (claimed)
            {
                continue;
            }

            int slot = -1;

            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (out[s] == -1)
                {
                    slot = s;

                    break;
                }
            }

            if (slot < 0)
            {
                break;
            }

            double[] candidate = actors.get(c);

            out[slot] = c;
            saved.hasTarget[slot] = true;
            saved.targetX[slot] = candidate[0];
            saved.targetY[slot] = candidate[1];
            saved.targetZ[slot] = candidate[2];
            saved.snapValid[slot] = false;
        }

        for (int s = 0; s < Light.ACTOR_SLOTS; s++)
        {
            if (out[s] == -1)
            {
                saved.hasTarget[s] = false;
                saved.snapValid[s] = false;
            }
        }
    }


    static SlotCone computeCone(OccluderCache.Entry occluders, Light light, ShadowStateCache.Persisted saved,
        int slot, double ax, double ay, double az)
    {
        double dx = ax - light.x;
        double dy = ay - light.y;
        double dz = az - light.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (dist < ACTOR_FIT_RADIUS * 0.1F)
        {
            return null;
        }

        float fit = ACTOR_FIT_RADIUS * LezyLightAPI.actorFitScale();

        if (!saved.snapValid[slot])
        {
            saved.snapX[slot] = ax;
            saved.snapY[slot] = ay;
            saved.snapZ[slot] = az;
            saved.snapDist[slot] = dist;
            saved.snapValid[slot] = true;
        }
        else
        {
            double hx = ax - saved.snapX[slot];
            double hy = ay - saved.snapY[slot];
            double hz = az - saved.snapZ[slot];
            double drift = Math.sqrt(hx * hx + hy * hy + hz * hz);
            double deadzone = 0.25D * fit;

            if (drift > deadzone)
            {
                double pull = (drift - deadzone) / drift;

                saved.snapX[slot] += hx * pull;
                saved.snapY[slot] += hy * pull;
                saved.snapZ[slot] += hz * pull;
            }

            double dDist = dist - saved.snapDist[slot];
            double distDeadzone = 0.15D * fit;

            if (Math.abs(dDist) > distDeadzone)
            {
                saved.snapDist[slot] += Math.signum(dDist) * (Math.abs(dDist) - distDeadzone);
            }
        }

        double distQ = saved.snapDist[slot];
        float near = Math.max(0.3F, (float) distQ - fit * 1.5F);
        float far = Math.max((float) distQ + fit * 2F, Math.min(light.range, (float) distQ + fit * 8F));
        float half = (float) Math.atan(fit / distQ) * 1.25F;

        half = Math.max((float) Math.toRadians(5D), Math.min((float) Math.toRadians(85D), half));

        double qx = saved.snapX[slot];
        double qy = saved.snapY[slot];
        double qz = saved.snapZ[slot];

        Matrix4f projection = new Matrix4f().perspective(half * 2F, 1F, near, far);
        Vector3f dir = new Vector3f((float) (qx - light.x), (float) (qy - light.y), (float) (qz - light.z)).normalize();
        Vector3f up = Math.abs(dir.y) > 0.99F ? new Vector3f(0F, 0F, 1F) : new Vector3f(0F, 1F, 0F);
        float lx = (float) (light.x - occluders.originX);
        float ly = (float) (light.y - occluders.originY);
        float lz = (float) (light.z - occluders.originZ);
        Matrix4f view = new Matrix4f().lookAt(
            lx, ly, lz,
            lx + dir.x, ly + dir.y, lz + dir.z,
            up.x, up.y, up.z);

        return new SlotCone(view, projection, near, far, (float) Math.tan(half), dist, distQ);
    }


    private static void insertCandidate(List<double[]> list, double x, double y, double z,
        double d2, double cls, double orderD2)
    {
        int i = 0;

        while (i < list.size() && (list.get(i)[4] < cls || (list.get(i)[4] == cls && list.get(i)[5] <= orderD2)))
        {
            i++;
        }

        if (i < Light.ACTOR_SLOTS)
        {
            list.add(i, new double[] {x, y, z, d2, cls, orderD2});

            if (list.size() > Light.ACTOR_SLOTS)
            {
                list.remove(list.size() - 1);
            }
        }
    }


    private static double orderKey(ShadowStateCache.Persisted saved, double d2, double x, double y, double z)
    {
        if (saved != null)
        {
            for (int s = 0; s < Light.ACTOR_SLOTS; s++)
            {
                if (!saved.hasTarget[s])
                {
                    continue;
                }

                double dx = x - saved.targetX[s];
                double dy = y - saved.targetY[s];
                double dz = z - saved.targetZ[s];

                if (dx * dx + dy * dy + dz * dz <= 0.5625D)
                {
                    return d2 * 0.8D;
                }
            }
        }

        return d2;
    }


    private ActorShadowTiles()
    {}


    static final class SlotCone
    {
        final Matrix4f view;
        final Matrix4f projection;
        final float near;
        final float far;
        final float tanHalf;
        final double dist;
        final double snappedDist;


        SlotCone(Matrix4f view, Matrix4f projection, float near, float far, float tanHalf,
            double dist, double snappedDist)
        {
            this.view = view;
            this.projection = projection;
            this.near = near;
            this.far = far;
            this.tanHalf = tanHalf;
            this.dist = dist;
            this.snappedDist = snappedDist;
        }
    }
}
