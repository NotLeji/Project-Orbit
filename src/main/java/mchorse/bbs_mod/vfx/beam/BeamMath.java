package mchorse.bbs_mod.vfx.beam;

/**
 * Pure closed-form math helpers for {@code BeamFormRenderer}.
 */
public final class BeamMath
{
    private BeamMath()
    {}


    /**
     * Compute ring rise offset for a given progress/time and ring index.
     */
    public static float ringOffset(float progress, int index)
    {
        return progress + index * 0.25F;
    }


    /**
     * Cyclic phase fraction in {@code [0, 1)}.
     */
    public static float cyclicFraction(float progress, int index, int count)
    {
        if (count <= 0)
        {
            return 0F;
        }

        float ph = progress + (float) index / (float) count;

        return ph - (float) Math.floor(ph);
    }
}
