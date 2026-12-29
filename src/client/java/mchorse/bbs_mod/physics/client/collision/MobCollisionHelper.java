package mchorse.bbs_mod.physics.client.collision;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobRig;
import mchorse.bbs_mod.forms.renderers.mob.MobRigMatrices;
import mchorse.bbs_mod.forms.renderers.mob.MobStandIn;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto-measures per-limb bounding boxes and parent-child joint pivots for any native
 * {@link MobForm} directly from its {@link MobRig} and {@link ModelPart} cuboids,
 * requiring zero manual collision markup.
 */
public final class MobCollisionHelper
{
    /**
     * Measures limb boxes for {@code form} in form-local coordinate space.
     */
    public static List<LimbBox> measureLimbs(MobForm form, float transition)
    {
        List<LimbBox> result = new ArrayList<>();
        MobStandIn standIn = new MobStandIn();
        Entity entity = standIn.ensure(form.mobID.get(), form.mobNBT.get(), form.slim.get(), form.isPlayer());

        if (entity == null)
        {
            return result;
        }

        FormRenderer<?> rawRenderer = FormUtilsClient.getRenderer(form);
        MobRig rig = rawRenderer instanceof MobFormRenderer mobRenderer ? mobRenderer.getRig() : null;

        if (rig == null)
        {
            return result;
        }

        MatrixCache cache = new MatrixCache();

        MobRigMatrices.evaluate(entity, rig, form.pose.get(), form.poseOverlay.get(), transition, cache);

        MatrixStack stack = new MatrixStack();

        for (ModelPart part : rig.ordered())
        {
            String name = rig.name(part);
            MatrixCacheEntry entry = cache.get(name);

            if (entry.matrix() == null)
            {
                continue;
            }

            float[] mm = new float[]
            {
                Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
            };

            stack.push();
            stack.peek().getPositionMatrix().set(entry.matrix());
            part.forEachCuboid(stack, (m, path, idx, cuboid) ->
            {
                float x0 = cuboid.minX / 16F;
                float y0 = cuboid.minY / 16F;
                float z0 = cuboid.minZ / 16F;
                float x1 = cuboid.maxX / 16F;
                float y1 = cuboid.maxY / 16F;
                float z1 = cuboid.maxZ / 16F;
                Matrix4f mat = m.getPositionMatrix();
                Vector3f v = new Vector3f();

                for (int cx = 0; cx < 2; cx++)
                {
                    for (int cy = 0; cy < 2; cy++)
                    {
                        for (int cz = 0; cz < 2; cz++)
                        {
                            v.set(cx == 0 ? x0 : x1, cy == 0 ? y0 : y1, cz == 0 ? z0 : z1);
                            mat.transformPosition(v);
                            mm[0] = Math.min(mm[0], v.x);
                            mm[1] = Math.min(mm[1], v.y);
                            mm[2] = Math.min(mm[2], v.z);
                            mm[3] = Math.max(mm[3], v.x);
                            mm[4] = Math.max(mm[4], v.y);
                            mm[5] = Math.max(mm[5], v.z);
                        }
                    }
                }
            });
            stack.pop();

            if (!Float.isFinite(mm[0]))
            {
                continue;
            }

            Vector3f center = new Vector3f((mm[0] + mm[3]) * 0.5F, (mm[1] + mm[4]) * 0.5F, (mm[2] + mm[5]) * 0.5F);
            Vector3f halfExtents = new Vector3f(
                Math.max(0.05F, (mm[3] - mm[0]) * 0.5F),
                Math.max(0.05F, (mm[4] - mm[1]) * 0.5F),
                Math.max(0.05F, (mm[5] - mm[2]) * 0.5F)
            );
            Vector3f pivot = entry.origin() != null ? entry.origin().getTranslation(new Vector3f()) : new Vector3f(center);
            String parent = rig.getParentGroupKey(name);

            result.add(new LimbBox(name, parent == null ? "" : parent, center, halfExtents, pivot));
        }

        return result;
    }


    private MobCollisionHelper()
    {}


    public record LimbBox(String name, String parentName, Vector3f center, Vector3f halfExtents, Vector3f pivot)
    {}
}
