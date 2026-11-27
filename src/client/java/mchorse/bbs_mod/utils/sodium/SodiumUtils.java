package mchorse.bbs_mod.utils.sodium;

import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexSodiumConsumer;
import mchorse.bbs_mod.utils.colors.Color;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.Sprite;

/**
 * Lazy Sodium 0.8 integration gate so running without Sodium never loads Sodium classes.
 */
public class SodiumUtils
{
    private static final boolean SODIUM_PRESENT = FabricLoader.getInstance().isModLoaded("sodium");

    public static VertexConsumer createVertexBuffer(VertexConsumer b, Color color)
    {
        return new RecolorVertexSodiumConsumer(b, color);
    }

    /**
     * Turn off Sodium's point-camera culling heuristics for the frame under orthographic
     * projection, where parallel sightlines break section face culling and fog occlusion near
     * screen edges.
     */
    public static void disablePointCameraCulling()
    {
        if (SODIUM_PRESENT)
        {
            SodiumHooks.disablePointCameraCulling();
        }
    }

    public static void restorePointCameraCulling()
    {
        if (SODIUM_PRESENT)
        {
            SodiumHooks.restorePointCameraCulling();
        }
    }

    /**
     * Marks baked structure sprites active in Sodium so animated textures keep advancing.
     */
    public static void markSpritesActive(Iterable<Sprite> sprites)
    {
        if (SODIUM_PRESENT)
        {
            SodiumHooks.markSpritesActive(sprites);
        }
    }
}
