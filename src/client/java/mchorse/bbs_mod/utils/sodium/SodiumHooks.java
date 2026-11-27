package mchorse.bbs_mod.utils.sodium;

import net.caffeinemc.mods.sodium.api.texture.SpriteUtil;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.minecraft.client.texture.Sprite;

/**
 * Direct Sodium 0.8 API calls isolated behind {@link SodiumUtils} so running without Sodium
 * never resolves Sodium classes.
 */
final class SodiumHooks
{
    private static boolean savedBlockFaceCulling;
    private static boolean savedFogOcclusion;
    private static boolean disabled;

    static void disablePointCameraCulling()
    {
        SodiumOptions options = SodiumClientMod.options();

        if (options == null || options.performance == null)
        {
            return;
        }

        SodiumOptions.PerformanceSettings performance = options.performance;

        savedBlockFaceCulling = performance.useBlockFaceCulling;
        savedFogOcclusion = performance.useFogOcclusion;
        disabled = true;

        performance.useBlockFaceCulling = false;
        performance.useFogOcclusion = false;
    }

    static void restorePointCameraCulling()
    {
        if (!disabled)
        {
            return;
        }

        disabled = false;

        SodiumOptions options = SodiumClientMod.options();

        if (options == null || options.performance == null)
        {
            return;
        }

        SodiumOptions.PerformanceSettings performance = options.performance;

        performance.useBlockFaceCulling = savedBlockFaceCulling;
        performance.useFogOcclusion = savedFogOcclusion;
    }

    static void markSpritesActive(Iterable<Sprite> sprites)
    {
        for (Sprite sprite : sprites)
        {
            SpriteUtil.INSTANCE.markSpriteActive(sprite);
        }
    }

    private SodiumHooks()
    {}
}
