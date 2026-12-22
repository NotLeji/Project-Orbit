package mchorse.bbs_mod.vfx.beam;

/**
 * Pure closed-form math helpers extracted from {@link BeamFormRenderer} for determinism and testing.
 */
public final class BeamMath
{
    public static float ringOffset(float progress, int index)
    {
        return progress + index * 0.25F;
    }


    public static float cyclicFraction(float progress, int index, int count)
    {
        if (count <= 0)
        {
            return 0F;
        }

        float ph = progress + (float) index / (float) count;

        return ph - (float) Math.floor(ph);
    }


    private BeamMath()
    {}
}
