package mchorse.bbs_mod.vfx;

/**
 * Re-entrancy flag marking foreign off-pass renders (e.g., shadow tiles or mask passes)
 * so once-per-frame VFX work and deferred volumetric draws are skipped outside the main pass.
 */
public final class VfxForeignPass
{
    private static int depth;
    private static String tag = "";


    /**
     * Opens a foreign pass. Always pair with {@link #exit()} in a {@code finally} block.
     */
    public static void enter(String name)
    {
        depth++;
        tag = name == null ? "" : name;
    }


    /**
     * Closes the innermost foreign pass, clamped at zero.
     */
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
