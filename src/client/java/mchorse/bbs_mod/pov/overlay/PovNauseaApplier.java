package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Applies vanilla nausea projection-matrix wobble from active {@code nausea} screen effect clips.
 */
public class PovNauseaApplier
{
    private static float intensity;
    private static float animTick;


    public static void update(float nauseaIntensity, float tick)
    {
        intensity = MathUtils.clamp(nauseaIntensity, 0F, 1F);
        animTick = tick;
    }


    public static void reset()
    {
        intensity = 0F;
        animTick = 0F;
    }


    public static float getIntensity()
    {
        return intensity;
    }


    /**
     * Applies vanilla diagonal wobble scaling onto the world {@code projection} matrix.
     */
    public static void applyProjectionWobble(Matrix4f projection)
    {
        if (projection == null || intensity <= 0.001F)
        {
            return;
        }

        float f = 5F / (intensity * intensity + 5F) - intensity * 0.04F;

        f *= f;

        Vector3f axis = new Vector3f(0F, MathHelper.SQUARE_ROOT_OF_TWO / 2F, MathHelper.SQUARE_ROOT_OF_TWO / 2F);
        float angle = animTick * 7F * 0.017453292F;

        projection.rotate(angle, axis);
        projection.scale(1F / f, 1F, 1F);
        projection.rotate(-angle, axis);
    }
}
