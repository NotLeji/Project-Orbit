package mchorse.bbs_mod.vfx.wind;

/**
 * Pure Rankine vortex math shared by {@link WindField} and {@code WindFieldTest}.
 */
public final class WindMath
{
    public static float tangential(float r, float core)
    {
        float c = Math.max(core, 0.5F);

        return r < c ? (r / c) : (c / r);
    }


    public static float tangential(float lx, float lz, float core)
    {
        return tangential((float) Math.sqrt(lx * lx + lz * lz), core);
    }


    private WindMath()
    {}
}
