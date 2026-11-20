package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import mchorse.bbs_mod.pov.gui.GuiTypeEntry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

/**
 * Renders the F3+F4 {@code gamemode_switcher} modal panel with the 4 game mode tiles,
 * active selection frame, title, and {@code "[ F4 ] Next"} footer.
 */
public final class GamemodeSwitcherRenderer
{
    private static final Identifier SLOT_TEX = Identifier.ofVanilla("gamemode_switcher/slot");
    private static final Identifier SELECTION_TEX = Identifier.ofVanilla("gamemode_switcher/selection");
    private static final String[] MODE_LABELS = {"Creative", "Survival", "Adventure", "Spectator"};


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, GuiTypeEntry entry, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        drawContext.drawTexture(entry.texture(), guiX, guiY, 0, 0, 125, 75, 128, 128);

        int selected = Math.max(0, Math.min(3, clip.resolveScreenInt(GuiSlotChannels.GAMEMODE_SELECTED, relTick, 0)));
        ItemStack[] icons = {
            new ItemStack(Items.GRASS_BLOCK),
            new ItemStack(Items.IRON_SWORD),
            new ItemStack(Items.MAP),
            new ItemStack(Items.ENDER_EYE)
        };

        for (int i = 0; i < 4; i++)
        {
            int sx = guiX + 10 + i * 31;
            int sy = guiY + 26;

            drawContext.drawGuiTexture(SLOT_TEX, sx, sy, 26, 26);

            if (i == selected)
            {
                drawContext.drawGuiTexture(SELECTION_TEX, sx, sy, 26, 26);
            }

            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, icons[i], sx + 5, sy + 5);
        }

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font != null)
        {
            drawContext.drawCenteredTextWithShadow(font, MODE_LABELS[selected], guiX + 62, guiY + 7, 0xFFFFFFFF);
            drawContext.drawCenteredTextWithShadow(font, "[ F4 ] Next", guiX + 62, guiY + 60, 0xFFAAAAAA);
        }
    }


    private GamemodeSwitcherRenderer()
    {}
}
