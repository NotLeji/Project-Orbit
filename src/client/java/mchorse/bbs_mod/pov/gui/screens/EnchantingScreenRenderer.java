package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.EnchantingPhrases;
import net.minecraft.item.ItemStack;
import net.minecraft.text.StringVisitable;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Renders the {@code enchanting_table} 3D opening book, 3 enchantment offer buttons,
 * lapis orb tiers, deterministic SGA phrases, and level cost text.
 */
public final class EnchantingScreenRenderer
{
    private static final Identifier SLOT_TEX = Identifier.ofVanilla("container/enchanting_table/enchantment_slot");
    private static final Identifier SLOT_DISABLED_TEX = Identifier.ofVanilla("container/enchanting_table/enchantment_slot_disabled");
    private static final Identifier SLOT_HIGHLIGHTED_TEX = Identifier.ofVanilla("container/enchanting_table/enchantment_slot_highlighted");
    private static final Identifier[] LEVEL_TEX = {
        Identifier.ofVanilla("container/enchanting_table/level_1"),
        Identifier.ofVanilla("container/enchanting_table/level_2"),
        Identifier.ofVanilla("container/enchanting_table/level_3")
    };
    private static final Identifier[] LEVEL_DISABLED_TEX = {
        Identifier.ofVanilla("container/enchanting_table/level_1_disabled"),
        Identifier.ofVanilla("container/enchanting_table/level_2_disabled"),
        Identifier.ofVanilla("container/enchanting_table/level_3_disabled")
    };


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, float exactTick, Map<Integer, ItemStack> slots, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        ItemStack item = slots.get(0);
        boolean hasItem = item != null && !item.isEmpty();
        float openness = hasItem ? 1F : 0F;

        GuiEntityPreviewRenderer.renderEnchantingBook(drawContext, mc, guiX, guiY, openness, (exactTick * 0.1F) % 1F);

        int seed = clip.resolveScreenInt(GuiSlotChannels.ENCHANT_SEED, relTick, 0);
        int hovered = clip.resolveScreenInt(GuiSlotChannels.ENCHANT_HOVERED, relTick, -1);

        EnchantingPhrases.getInstance().setSeed(seed);

        TextRenderer font = mc != null ? mc.textRenderer : null;
        int[] levels = {
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_0_LEVEL, relTick, 0),
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_1_LEVEL, relTick, 0),
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_2_LEVEL, relTick, 0)
        };
        int[] costs = {
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_0_COST, relTick, 1),
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_1_COST, relTick, 2),
            clip.resolveScreenInt(GuiSlotChannels.ENCHANT_OFFER_2_COST, relTick, 3)
        };

        for (int i = 0; i < 3; i++)
        {
            int level = levels[i];

            if (level <= 0)
            {
                continue;
            }

            int rowX = guiX + 60;
            int rowY = guiY + 14 + 19 * i;
            boolean active = hasItem;
            Identifier slotTex = !active ? SLOT_DISABLED_TEX : (hovered == i ? SLOT_HIGHLIGHTED_TEX : SLOT_TEX);
            int orbIndex = Math.max(0, Math.min(2, costs[i] - 1));

            drawContext.drawGuiTexture(slotTex, rowX, rowY, 108, 19);
            drawContext.drawGuiTexture(active ? LEVEL_TEX[orbIndex] : LEVEL_DISABLED_TEX[orbIndex], rowX + 1, rowY + 1, 16, 16);

            if (font != null)
            {
                String levelStr = String.valueOf(level);
                int maxPhraseWidth = 86 - font.getWidth(levelStr);
                StringVisitable phrase = EnchantingPhrases.getInstance().generatePhrase(font, maxPhraseWidth);

                drawContext.drawTextWrapped(font, phrase, rowX + 20, rowY + 2, maxPhraseWidth, active ? 0x685E4A : 0x342F25);
                drawContext.drawTextWithShadow(font, levelStr, rowX + 106 - font.getWidth(levelStr), rowY + 9, active ? 0x80FF20 : 0x407F10);
            }
        }
    }


    private EnchantingScreenRenderer()
    {}
}
