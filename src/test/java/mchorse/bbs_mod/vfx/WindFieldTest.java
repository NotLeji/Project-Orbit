package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.wind.WindMath;

/**
 * Standalone verification for {@link WindMath}.
 */
public class WindFieldTest
{
    public static void main(String[] args)
    {
        float v = WindMath.tangential(1F, 0F, 1F);

        if (Math.abs(v - 1.0F) > 1e-4F)
        {
            throw new AssertionError("Expected 1.0 at core, got " + v);
        }

        float core = 2.0F;
        float inside = WindMath.tangential(1.0F, core);
        float atCore = WindMath.tangential(2.0F, core);
        float outside = WindMath.tangential(4.0F, core);

        checkNear(0.5F, inside, 1e-4F, "inside core");
        checkNear(1.0F, atCore, 1e-4F, "at core");
        checkNear(0.5F, outside, 1e-4F, "outside core");
        System.out.println("WindFieldTest passed");
    }


    private static void checkNear(float expected, float actual, float eps, String label)
    {
        if (Math.abs(expected - actual) > eps)
        {
            throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
        }
    }
}
