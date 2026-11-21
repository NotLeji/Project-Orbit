package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Renders the bottom chat input bar with text selection highlight and blinking caret.
 */
public class ChatInputBarRenderer
{
    public static final int BAR_HEIGHT = 12;
    public static final int BAR_MARGIN = 2;
    public static final float DEFAULT_BG_OPACITY = 0.5F;


    /**
     * Resolves vanilla Minecraft chat text background ARGB color using {@code textBackgroundOpacity}
     * (default {@code 0.5F} -> {@code 0x80000000}).
     */
    public static int resolveBackgroundColor(MinecraftClient mc)
    {
        float opacity = mc != null && mc.options != null ? mc.options.getTextBackgroundOpacity(DEFAULT_BG_OPACITY) : DEFAULT_BG_OPACITY;
        int alpha = MathUtils.clamp(Math.round(opacity * 255F), 0, 255);

        return alpha << 24;
    }


    /**
     * Renders the POV chat input bar when {@code chatBarVisible} is active.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, ChatPovActionClip clip,
        float relativeTick, float exactTick, int originX, int originY, int width, int height)
    {
        if (drawContext == null || mc == null || mc.textRenderer == null || clip == null)
        {
            return;
        }

        TextRenderer font = mc.textRenderer;
        String text = clip.chatText.isEmpty() ? "" : clip.chatText.interpolate(relativeTick);

        if (text == null)
        {
            text = "";
        }

        int len = text.length();
        int cursorPos = MathUtils.clamp(clip.chatCursorPos.isEmpty() ? len : clip.chatCursorPos.interpolate(relativeTick), 0, len);
        int selStart = MathUtils.clamp(clip.chatSelStart.isEmpty() ? cursorPos : clip.chatSelStart.interpolate(relativeTick), 0, len);
        int selEnd = MathUtils.clamp(clip.chatSelEnd.isEmpty() ? cursorPos : clip.chatSelEnd.interpolate(relativeTick), 0, len);

        int x = originX + BAR_MARGIN;
        int y = originY + height - BAR_HEIGHT - BAR_MARGIN;
        int w = Math.max(40, width - BAR_MARGIN * 2);

        drawContext.fill(x, y, x + w, y + BAR_HEIGHT, resolveBackgroundColor(mc));

        int textX = x + 2;
        int textY = y + 2;

        if (selStart != selEnd)
        {
            int s0 = Math.min(selStart, selEnd);
            int s1 = Math.max(selStart, selEnd);
            int sx0 = textX + font.getWidth(text.substring(0, s0));
            int sx1 = textX + font.getWidth(text.substring(0, s1));

            drawContext.fill(sx0, textY - 1, sx1, textY + 9, 0x803366FF);
        }

        drawContext.drawTextWithShadow(font, text, textX, textY, 0xFFE0E0E0);

        boolean blinkOn = ((int) Math.floor(exactTick / 6F)) % 2 == 0;

        if (blinkOn)
        {
            int cx = textX + font.getWidth(text.substring(0, cursorPos));

            if (cursorPos >= len)
            {
                drawContext.drawTextWithShadow(font, "_", cx, textY, 0xFFE0E0E0);
            }
            else
            {
                drawContext.fill(cx, textY - 1, cx + 1, textY + 9, 0xFFD0D0D0);
            }
        }
    }
}
