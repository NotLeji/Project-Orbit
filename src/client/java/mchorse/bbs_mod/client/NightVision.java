package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSSettings;
import net.minecraft.client.MinecraftClient;

/**
 * Client-side night vision: maximum world brightness without a status effect, its potion swirl
 * particles, its HUD icon or brightening the night sky/fog.
 *
 * <p>Nothing is ever added to the player — {@code LightmapTextureManager} receives the night
 * vision boost in vanilla and Iris's {@code CommonUniforms#getNightVision} receives it for
 * shaderpacks, while {@code BackgroundRenderer} keeps sky and fog colors dark.</p>
 */
public final class NightVision
{
    /** Whether the fullbright setting is on. */
    public static boolean isEnabled()
    {
        return BBSSettings.editorNightVision != null && Boolean.TRUE.equals(BBSSettings.editorNightVision.get());
    }


    public static void setEnabled(boolean value)
    {
        if (BBSSettings.editorNightVision == null)
        {
            return;
        }

        BBSSettings.editorNightVision.set(value);

        MinecraftClient mc = MinecraftClient.getInstance();

        /* The lightmap only rebuilds on a tick; without this the scene stays dark until one passes. */
        if (mc != null && mc.gameRenderer != null)
        {
            mc.gameRenderer.getLightmapTextureManager().tick();
        }
    }


    public static void toggle()
    {
        setEnabled(!isEnabled());
    }


    private NightVision()
    {}
}
