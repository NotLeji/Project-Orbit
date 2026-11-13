package mchorse.bbs_mod.vfx.blend;

/**
 * Active whole-form blend, set for the duration of a top-level form render and read by
 * per-renderer blend hooks.
 */
public final class VfxBlendState
{
    public static boolean active;
    public static int mode;
    public static float factor;


    private VfxBlendState()
    {}


    public static void begin(int mode, float factor)
    {
        VfxBlendState.active = true;
        VfxBlendState.mode = mode;
        VfxBlendState.factor = factor;
    }


    public static void end()
    {
        VfxBlendState.active = false;
        VfxBlendState.mode = 0;
        VfxBlendState.factor = 1F;
    }
}
