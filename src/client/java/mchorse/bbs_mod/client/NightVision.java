package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;

/**
 * Client-side night vision for the film editor: maximum world brightness without a status effect,
 * its potion swirl particles or its HUD icon.
 *
 * <p>Nothing is ever added to the player — the render paths that ask whether the player can see in
 * the dark are told "yes" instead (see the living entity and game renderer hooks), so the effect
 * cannot leak into gameplay, damage or the player's saved state. It only answers while a BBS screen
 * is open, which is what makes that true.</p>
 */
public final class NightVision
{
    /** Whether the editor's fullbright is on and actually in use. */
    public static boolean isEnabled()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return BBSSettings.editorNightVision != null
            && Boolean.TRUE.equals(BBSSettings.editorNightVision.get())
            && mc != null
            && mc.currentScreen instanceof UIScreen;
    }

    public static void toggle()
    {
        if (BBSSettings.editorNightVision == null)
        {
            return;
        }

        BBSSettings.editorNightVision.set(!Boolean.TRUE.equals(BBSSettings.editorNightVision.get()));

        MinecraftClient mc = MinecraftClient.getInstance();

        /* The lightmap only rebuilds on a tick; without this the scene stays dark until one passes. */
        if (mc != null && mc.gameRenderer != null)
        {
            mc.gameRenderer.getLightmapTextureManager().tick();
        }
    }

    private NightVision()
    {}
}
