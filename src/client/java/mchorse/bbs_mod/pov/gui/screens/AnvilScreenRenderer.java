package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Renders the {@code anvil} rename text field, repair cost label, and {@code error} arrow cross.
 */
public final class AnvilScreenRenderer
{
    private static final Identifier TEXT_FIELD_TEX = Identifier.ofVanilla("container/anvil/text_field");
    private static final Identifier TEXT_FIELD_DISABLED_TEX = Identifier.ofVanilla("container/anvil/text_field_disabled");
    private static final Identifier ERROR_TEX = Identifier.ofVanilla("container/anvil/error");


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, Map<Integer, ItemStack> slots, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        ItemStack input = slots.get(0);
        boolean hasInput = input != null && !input.isEmpty();
        String name = clip.resolveScreenString(GuiSlotChannels.ANVIL_NAME, relTick, "");
        int cost = clip.resolveScreenInt(GuiSlotChannels.ANVIL_COST, relTick, 0);
        boolean tooExpensive = clip.resolveScreenBool(GuiSlotChannels.ANVIL_TOO_EXPENSIVE, relTick, false);

        drawContext.drawGuiTexture(hasInput || !name.isEmpty() ? TEXT_FIELD_TEX : TEXT_FIELD_DISABLED_TEX, guiX + 59, guiY + 20, 110, 16);

        if (tooExpensive)
        {
            drawContext.drawGuiTexture(ERROR_TEX, guiX + 99, guiY + 45, 28, 21);
        }

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font == null)
        {
            return;
        }

        if (!name.isEmpty())
        {
            drawContext.drawTextWithShadow(font, font.trimToWidth(name, 102), guiX + 62, guiY + 24, 0xFFFFFFFF);
        }

        if (tooExpensive)
        {
            String label = "Too Expensive!";
            int x = guiX + 168 - font.getWidth(label);

            drawContext.fill(x - 2, guiY + 67, guiX + 170, guiY + 79, 0x4F000000);
            drawContext.drawTextWithShadow(font, label, x, guiY + 69, 0xFFFF6060);
        }
        else if (cost > 0)
        {
            String label = "Enchantment Cost: " + cost;
            int x = guiX + 168 - font.getWidth(label);

            drawContext.fill(x - 2, guiY + 67, guiX + 170, guiY + 79, 0x4F000000);
            drawContext.drawTextWithShadow(font, label, x, guiY + 69, 0xFF80FF20);
        }
    }


    private AnvilScreenRenderer()
    {}
}
