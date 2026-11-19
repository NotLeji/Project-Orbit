package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects animated glass {@link BlockForm} oriented bounding boxes per frame for spectral dispersion.
 */
public final class GlassFormCollector
{
    private static final List<GlassBox> BOXES = new ArrayList<>();
    private static final Set<Object> SEEN = new HashSet<>();


    /**
     * Clears collected glass boxes at the start of each frame.
     */
    public static void beginFrame()
    {
        BOXES.clear();
        SEEN.clear();
    }


    /**
     * Returns all glass form boxes collected during the current frame.
     */
    public static List<GlassBox> getBoxes()
    {
        return BOXES;
    }


    /**
     * Records a block form's oriented box if it represents transmissive glass.
     */
    public static void collect(BlockForm form, FormRenderingContext context)
    {
        if (form == null || context == null || !form.visible.get())
        {
            return;
        }

        BlockState state = form.blockState.get();
        float[] tint = state == null ? null : GlassDispersion.tintOf(state.getBlock());

        if (tint == null || LezyLightRenderer.isShadowPassActive())
        {
            return;
        }

        if (context.ui || context.type == FormRenderType.PREVIEW || context.stencilMap != null || context.isPicking())
        {
            return;
        }

        try
        {
            if (BBSRendering.isIrisShadowPass())
            {
                return;
            }
        }
        catch (Throwable ignored)
        {}

        if (!SEEN.add(form))
        {
            return;
        }

        boolean modelBlock = context.type == FormRenderType.MODEL_BLOCK;
        Matrix4f matrix = (!modelBlock && context.world != null ? context.world : context.stack).peek().getPositionMatrix();
        GlassBox box = new GlassBox();

        if (modelBlock)
        {
            Vec3d cameraPos = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();

            box.matrix.translation((float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z).mul(matrix);
        }
        else
        {
            box.matrix.set(matrix);
        }

        box.inverse.set(box.matrix).invert();
        box.tintR = tint[0];
        box.tintG = tint[1];
        box.tintB = tint[2];
        BOXES.add(box);
    }


    /**
     * Finds the nearest intersection between a ray and any collected glass box, or {@code null}.
     */
    public static FormHit intersect(Vec3d origin, Vec3d direction, double maxDistance)
    {
        FormHit best = null;

        for (GlassBox box : BOXES)
        {
            FormHit hit = intersectBox(box, origin, direction, maxDistance, best);

            if (hit != null)
            {
                best = hit;
            }
        }

        return best;
    }


    private static FormHit intersectBox(GlassBox box, Vec3d origin, Vec3d direction, double maxDistance, FormHit best)
    {
        Vector4f localOrigin = box.inverse.transform(new Vector4f((float) origin.x, (float) origin.y, (float) origin.z, 1F));
        Vector4f localDir = box.inverse.transform(new Vector4f((float) direction.x, (float) direction.y, (float) direction.z, 0F));
        double tEnter = -Double.MAX_VALUE;
        double tExit = Double.MAX_VALUE;
        int enterAxis = -1;
        boolean enterPositive = false;

        for (int axis = 0; axis < 3; axis++)
        {
            double o = axis == 0 ? localOrigin.x : (axis == 1 ? localOrigin.y : localOrigin.z);
            double d = axis == 0 ? localDir.x : (axis == 1 ? localDir.y : localDir.z);
            double lo = axis == 1 ? 0D : -0.5D;
            double hi = axis == 1 ? 1D : 0.5D;

            if (Math.abs(d) < 1.0E-7D)
            {
                if (o < lo || o > hi)
                {
                    return null;
                }

                continue;
            }

            double t0 = (lo - o) / d;
            double t1 = (hi - o) / d;
            boolean positive = t0 > t1;

            if (positive)
            {
                double swap = t0;

                t0 = t1;
                t1 = swap;
            }

            if (t0 > tEnter)
            {
                tEnter = t0;
                enterAxis = axis;
                enterPositive = positive;
            }

            tExit = Math.min(tExit, t1);
        }

        if (enterAxis < 0 || tEnter >= tExit || tEnter <= 0.001D || tEnter == Double.MAX_VALUE)
        {
            return null;
        }

        Vector4f localHit = new Vector4f(
            localOrigin.x + localDir.x * (float) tEnter,
            localOrigin.y + localDir.y * (float) tEnter,
            localOrigin.z + localDir.z * (float) tEnter, 1F);
        Vector4f worldHit = box.matrix.transform(localHit);
        Vec3d hitPos = new Vec3d(worldHit.x, worldHit.y, worldHit.z);
        double distance = origin.distanceTo(hitPos);

        if (distance > maxDistance || (best != null && distance >= best.distance))
        {
            return null;
        }

        Vector4f localNormal = new Vector4f(
            enterAxis == 0 ? (enterPositive ? 1F : -1F) : 0F,
            enterAxis == 1 ? (enterPositive ? 1F : -1F) : 0F,
            enterAxis == 2 ? (enterPositive ? 1F : -1F) : 0F, 0F);
        Vector4f worldNormal = box.matrix.transform(localNormal);
        Vec3d normal = new Vec3d(worldNormal.x, worldNormal.y, worldNormal.z).normalize();

        if (normal.dotProduct(direction) > 0D)
        {
            normal = normal.multiply(-1D);
        }

        return new FormHit(hitPos, normal, distance, new float[] {box.tintR, box.tintG, box.tintB});
    }


    private GlassFormCollector()
    {}


    /**
     * Oriented glass form bounding box in world space.
     */
    public static final class GlassBox
    {
        public final Matrix4f matrix = new Matrix4f();
        public final Matrix4f inverse = new Matrix4f();
        public float tintR = 1F;
        public float tintG = 1F;
        public float tintB = 1F;
    }


    /**
     * Glass form ray intersection result.
     */
    public record FormHit(Vec3d position, Vec3d normal, double distance, float[] tint)
    {}
}
