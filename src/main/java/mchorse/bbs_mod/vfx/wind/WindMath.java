package mchorse.bbs_mod.vfx.wind;

/**
 * Pure closed-form math helpers for wind flow profiles.
 */
public final class WindMath
{
    private WindMath()
    {}


    /**
     * Rankine tangential profile: linear {@code r/core} inside core, {@code core/r} outside core.
     */
    public static float tangential(float r, float core)
    {
        float c = Math.max(core, 0.5F);

        return r < c ? (r / c) : (c / r);
    }


    public static float tangential(float lx, float lz, float core)
    {
        float r = (float) Math.sqrt(lx * lx + lz * lz);

        return tangential(r, core);
    }
}
