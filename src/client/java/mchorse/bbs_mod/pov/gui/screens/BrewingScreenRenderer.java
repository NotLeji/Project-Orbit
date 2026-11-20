package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Renders the {@code brewing_stand} blaze fuel bar, brew arrow progress, and rising bubbles.
 */
public final class BrewingScreenRenderer
{
    private static final Identifier FUEL_LENGTH_TEX = Identifier.ofVanilla("container/brewing_stand/fuel_length");
    private static final Identifier BREW_PROGRESS_TEX = Identifier.ofVanilla("container/brewing_stand/brew_progress");
    private static final Identifier BUBBLES_TEX = Identifier.ofVanilla("container/brewing_stand/bubbles");
    private static final int[] BUBBLE_PROGRESS = {29, 24, 20, 16, 11, 6, 0};


    public static void render(DrawContext drawContext, GuiPovActionClip clip, float relTick, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        float fuel = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.BREW_FUEL, relTick, 1F), 0F, 1F);
        float progress = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.BREW_PROGRESS, relTick, 0F), 0F, 1F);
        int fuelWidth = MathUtils.clamp(Math.round(fuel * 18F), 0, 18);

        if (fuelWidth > 0)
        {
            drawContext.drawGuiTexture(FUEL_LENGTH_TEX, 18, 4, 0, 0, guiX + 60, guiY + 44, fuelWidth, 4);
        }

        if (progress > 0.001F)
        {
            int arrowH = MathUtils.clamp(Math.round(progress * 28F), 0, 28);

            if (arrowH > 0)
            {
                drawContext.drawGuiTexture(BREW_PROGRESS_TEX, 9, 28, 0, 0, guiX + 97, guiY + 16, 9, arrowH);
            }

            int bubbleFrame = Math.abs(Math.round(progress * 400F)) / 2 % 7;
            int bubbleH = 29 - BUBBLE_PROGRESS[bubbleFrame];

            if (bubbleH > 0)
            {
                drawContext.drawGuiTexture(BUBBLES_TEX, 12, 29, 0, 29 - bubbleH, guiX + 63, guiY + 14 + 29 - bubbleH, 12, bubbleH);
            }
        }
    }


    private BrewingScreenRenderer()
    {}
}
