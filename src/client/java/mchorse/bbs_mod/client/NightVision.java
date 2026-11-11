package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSSettings;
import net.minecraft.client.MinecraftClient;

/**
 * Client-side night vision: maximum world brightness without a status effect, its potion swirl
 * particles or its HUD icon.
 *
 * <p>Nothing is ever added to the player — the render paths that ask whether the player can see in
 * the dark are told "yes" instead (see the living entity and game renderer hooks), so the effect
 * cannot leak into gameplay, damage or the player's saved state; it is only an answer to those
 * questions, and it stops the moment the setting does.</p>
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
