package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Renders flame lit progress and cook arrow progress for {@code furnace},
 * {@code blast_furnace}, and {@code smoker}.
 */
public final class FurnaceScreenRenderer
{
    private static final Identifier FURNACE_LIT = Identifier.ofVanilla("container/furnace/lit_progress");
    private static final Identifier FURNACE_BURN = Identifier.ofVanilla("container/furnace/burn_progress");
    private static final Identifier BLAST_LIT = Identifier.ofVanilla("container/blast_furnace/lit_progress");
    private static final Identifier BLAST_BURN = Identifier.ofVanilla("container/blast_furnace/burn_progress");
    private static final Identifier SMOKER_LIT = Identifier.ofVanilla("container/smoker/lit_progress");
    private static final Identifier SMOKER_BURN = Identifier.ofVanilla("container/smoker/burn_progress");


    public static void render(DrawContext drawContext, GuiPovActionClip clip, float relTick, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        String guiId = clip.guiId.get();
        Identifier litTex = FURNACE_LIT;
        Identifier burnTex = FURNACE_BURN;

        if (GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId))
        {
            litTex = BLAST_LIT;
            burnTex = BLAST_BURN;
        }
        else if (GuiSlotSchema.GUI_SMOKER.equals(guiId))
        {
            litTex = SMOKER_LIT;
            burnTex = SMOKER_BURN;
        }

        float burn = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.BURN_PROGRESS, relTick, 0F), 0F, 1F);
        float cook = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.COOK_PROGRESS, relTick, 0F), 0F, 1F);

        if (burn > 0.001F)
        {
            int litHeight = MathUtils.clamp(Math.round(burn * 13F) + 1, 1, 14);

            drawContext.drawGuiTexture(litTex, 14, 14, 0, 14 - litHeight, guiX + 56, guiY + 36 + 14 - litHeight, 14, litHeight);
        }

        if (cook > 0.001F)
        {
            int arrowWidth = MathUtils.clamp(Math.round(cook * 24F), 0, 24);

            if (arrowWidth > 0)
            {
                drawContext.drawGuiTexture(burnTex, 24, 16, 0, 0, guiX + 79, guiY + 34, arrowWidth, 16);
            }
        }
    }


    private FurnaceScreenRenderer()
    {}
}
