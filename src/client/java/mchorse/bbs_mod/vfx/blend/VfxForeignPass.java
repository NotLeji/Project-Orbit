package mchorse.bbs_mod.vfx.blend;

/**
 * Re-entrancy flag marking passes outside the main world render (e.g. shadow tiles, masks)
 * so deferred VFX layers skip queuing from light-space or offscreen cameras.
 */
public final class VfxForeignPass
{
    private static int depth;
    private static String tag = "";


    public static void enter(String name)
    {
        depth++;
        tag = name == null ? "" : name;
    }


    public static void exit()
    {
        if (depth > 0)
        {
            depth--;
        }

        if (depth == 0)
        {
            tag = "";
        }
    }


    public static boolean isActive()
    {
        return depth > 0;
    }


    public static String tag()
    {
        return tag;
    }


    public static void reset()
    {
        depth = 0;
        tag = "";
    }


    private VfxForeignPass()
    {}
}
