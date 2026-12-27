package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiTypeEntry;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.Locale;
import java.util.Set;

/**
 * Renders the {@code sign} edit screen ({@code SignEditScreen} and {@code HangingSignEditScreen})
 * with wood planks background, 4 centered text lines, blinking cursor on the active row, and a Done button.
 */
public final class SignScreenRenderer
{
    public static final String LINE_SEP = "\u001e";

    private static final Identifier WIDGET_BUTTON = Identifier.ofVanilla("widget/button");
    private static final Identifier DEFAULT_WOOD_TEX = Identifier.ofVanilla("textures/block/oak_planks.png");
    private static final Set<String> VANILLA_WOODS = Set.of(
        "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
        "mangrove", "cherry", "bamboo", "crimson", "warped"
    );


    /**
     * Resolves the planks texture for a vanilla {@code WoodType#name()}, falling back to oak planks.
     */
    public static Identifier resolveWoodTexture(String woodName)
    {
        if (woodName == null || woodName.isEmpty())
        {
            return DEFAULT_WOOD_TEX;
        }

        String normalized = woodName.toLowerCase(Locale.ROOT);

        if (VANILLA_WOODS.contains(normalized))
        {
            return Identifier.ofVanilla("textures/block/" + normalized + "_planks.png");
        }

        BBSLog.warnOnce("pov:sign_wood:" + normalized, "POV", "SIGN_WOOD_FALLBACK", "wood", normalized, "fallback", "oak");

        return DEFAULT_WOOD_TEX;
    }


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, GuiTypeEntry entry, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font == null)
        {
            return;
        }

        String rawLines = clip.resolveScreenString(GuiSlotChannels.SIGN_LINES, relTick, "");
        String[] split = rawLines.isEmpty() ? new String[0] : rawLines.split(LINE_SEP, -1);
        String[] lines = new String[] {"", "", "", ""};

        for (int i = 0; i < 4 && i < split.length; i++)
        {
            lines[i] = split[i] == null ? "" : split[i];
        }

        int currentRow = Math.max(0, Math.min(3, clip.resolveScreenInt(GuiSlotChannels.SIGN_ROW, relTick, 0)));
        String wood = clip.resolveScreenString(GuiSlotChannels.SIGN_WOOD, relTick, "oak");
        boolean hanging = clip.resolveScreenBool(GuiSlotChannels.SIGN_HANGING, relTick, false);
        boolean showCursor = ((int) Math.floor(relTick) / 6) % 2 == 0;

        int centerX = guiX + 88;
        int boardW = hanging ? 96 : 120;
        int boardH = hanging ? 56 : 52;
        int boardX = centerX - boardW / 2;
        int boardY = guiY + 46;

        drawContext.drawCenteredTextWithShadow(font, hanging ? "Edit Hanging Sign Message" : "Edit Sign Message", centerX, guiY + 20, 0xFFFFFFFF);

        Identifier tex = resolveWoodTexture(wood);

        drawContext.fill(boardX - 2, boardY - 2, boardX + boardW + 2, boardY + boardH + 2, 0xFF2B1D0E);
        drawContext.drawTexture(tex, boardX, boardY, 0F, 0F, boardW, boardH, 16, 16);

        int lineStep = 10;
        int textTop = boardY + (boardH - lineStep * 4) / 2 + 1;

        for (int i = 0; i < 4; i++)
        {
            String text = lines[i];

            if (i == currentRow && showCursor)
            {
                text = text + "_";
            }

            drawContext.drawText(font, text, centerX - font.getWidth(text) / 2, textTop + i * lineStep, 0xFF000000, false);
        }

        int buttonW = 150;
        int buttonH = 20;
        int buttonX = centerX - buttonW / 2;
        int buttonY = guiY + 132;

        drawContext.drawGuiTexture(WIDGET_BUTTON, buttonX, buttonY, buttonW, buttonH);
        drawContext.drawCenteredTextWithShadow(font, "Done", centerX, buttonY + (buttonH - 8) / 2, 0xFFFFFFFF);
    }


    private SignScreenRenderer()
    {}
}
