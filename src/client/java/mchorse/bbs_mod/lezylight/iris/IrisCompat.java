package mchorse.bbs_mod.lezylight.iris;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Lazy Iris integration gate so running without Iris never loads Iris classes.
 */
public final class IrisCompat
{
    private static final boolean IRIS_PRESENT = FabricLoader.getInstance().isModLoaded("iris");


    /**
     * Returns whether Iris is installed and an external shaderpack is currently active.
     */
    public static boolean packInUse()
    {
        return IRIS_PRESENT && IrisHooks.packInUse();
    }


    /**
     * Returns the selected shaderpack name, or an empty string when inactive.
     */
    public static String packName()
    {
        return IRIS_PRESENT ? IrisHooks.packName() : "";
    }


    private IrisCompat()
    {}
}
