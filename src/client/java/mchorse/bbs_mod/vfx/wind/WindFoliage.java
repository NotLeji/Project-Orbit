package mchorse.bbs_mod.vfx.wind;

import mchorse.bbs_mod.vfx.forms.DestructionBlock;
import mchorse.bbs_mod.vfx.forms.WindForm;

import java.util.Collections;
import java.util.List;

/**
 * Non-destructive foliage sway tracker for {@link WindForm}.
 * Full client-side block swapping and proxy VAO drawing are wired in Phase 6
 * once {@code DestructionCapture} and {@code ExplosionFoliageVAO} are ported.
 */
public final class WindFoliage
{
    public static void tick()
    {
        /* Wired in Phase 6. */
    }


    public static boolean isActive()
    {
        return false;
    }


    public static int scanCx()
    {
        return 0;
    }


    public static int scanCy()
    {
        return 0;
    }


    public static int scanCz()
    {
        return 0;
    }


    public static List<DestructionBlock> proxyBlocks()
    {
        return Collections.emptyList();
    }


    public static void ensure(WindForm form, double ox, double oy, double oz, int radius)
    {
        /* Wired in Phase 6. */
    }


    public static void restore()
    {
        /* Wired in Phase 6. */
    }


    private WindFoliage()
    {}
}
