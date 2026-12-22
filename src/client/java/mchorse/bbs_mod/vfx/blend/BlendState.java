package mchorse.bbs_mod.vfx.blend;

/**
 * Active whole-form blend state for the duration of a top-level form render.
 */
public final class BlendState
{
    public static boolean active;
    public static int mode;
    public static float factor = 1F;


    public static void begin(int modeIndex, float strength)
    {
        active = true;
        mode = modeIndex;
        factor = strength;
    }


    public static void end()
    {
        active = false;
        mode = 0;
        factor = 1F;
    }


    private BlendState()
    {}
}
