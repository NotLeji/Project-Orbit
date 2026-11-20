package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Renders the {@code smithing_table} error cross and rotating 3D Armor Stand preview.
 */
public final class SmithingScreenRenderer
{
    private static final Identifier ERROR_TEX = Identifier.ofVanilla("container/smithing/error");


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, float exactTick, Map<Integer, ItemStack> slots, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        if (clip.resolveScreenBool(GuiSlotChannels.SMITHING_ERROR, relTick, false))
        {
            drawContext.drawGuiTexture(ERROR_TEX, guiX + 65, guiY + 46, 28, 21);
        }

        ItemStack result = slots.get(3);
        ItemStack base = slots.get(1);
        ItemStack preview = result != null && !result.isEmpty() ? result : base;

        GuiEntityPreviewRenderer.renderSmithingArmorStand(drawContext, mc, preview, guiX, guiY, exactTick);
    }


    private SmithingScreenRenderer()
    {}
}
