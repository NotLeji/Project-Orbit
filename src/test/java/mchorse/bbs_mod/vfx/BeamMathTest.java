package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.beam.BeamMath;

/**
 * Standalone verification for {@link BeamMath}.
 */
public class BeamMathTest
{
    public static void main(String[] args)
    {
        float a = BeamMath.ringOffset(0.3F, 0);
        float b = BeamMath.ringOffset(0.3F, 0);

        if (Math.abs(a - b) > 1e-6F)
        {
            throw new AssertionError("Ring offset must be deterministic: " + a + " vs " + b);
        }

        if (!(BeamMath.ringOffset(0.5F, 0) < BeamMath.ringOffset(0.5F, 1)))
        {
            throw new AssertionError("Ring offsets must rank monotonically");
        }

        float f = BeamMath.cyclicFraction(0.75F, 1, 2);

        if (f < 0F || f >= 1F)
        {
            throw new AssertionError("Cyclic fraction out of [0,1): " + f);
        }

        System.out.println("BeamMathTest passed");
    }
}
