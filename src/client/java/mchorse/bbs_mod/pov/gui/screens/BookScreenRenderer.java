package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.gui.GuiTypeEntry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Renders the {@code book} GUI in readonly {@code BookScreen} (with JSON text component parsing),
 * writable {@code BookEditScreen}, and book signing mode, splitting pages by {@link #PAGE_SEP}.
 */
public final class BookScreenRenderer
{
    public static final String PAGE_SEP = "\u001e";

    private static final Identifier WIDGET_BUTTON = Identifier.ofVanilla("widget/button");
    private static final Identifier WIDGET_BUTTON_DISABLED = Identifier.ofVanilla("widget/button_disabled");
    private static final Identifier PAGE_FORWARD_TEX = Identifier.ofVanilla("widget/page_forward");
    private static final Identifier PAGE_BACKWARD_TEX = Identifier.ofVanilla("widget/page_backward");


    /**
     * Parses a book page string as a Minecraft JSON text component when readonly, falling back to literal text.
     */
    public static Text parsePageText(String raw, MinecraftClient mc, boolean writable)
    {
        if (raw == null || raw.isEmpty())
        {
            return Text.empty();
        }

        if (!writable && raw.startsWith("{") && mc != null && mc.world != null)
        {
            try
            {
                Text parsed = Text.Serialization.fromJson(raw, mc.world.getRegistryManager());

                if (parsed != null)
                {
                    return parsed;
                }
            }
            catch (Throwable ignored)
            {
                /* Fall back to literal text */
            }
        }

        return Text.literal(raw);
    }


    public static void render(DrawContext drawContext, MinecraftClient mc, GuiPovActionClip clip,
        float relTick, GuiTypeEntry entry, int guiX, int guiY)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        int bookX = guiX + (192 - 192) / 2;
        int bookY = guiY + 2;

        drawContext.drawTexture(entry.texture(), bookX, bookY, 0, 0, 192, 192);

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font == null)
        {
            return;
        }

        boolean writable = clip.resolveScreenBool(GuiSlotChannels.BOOK_WRITABLE, relTick, false);
        boolean signing = writable && clip.resolveScreenBool(GuiSlotChannels.BOOK_SIGNING, relTick, false);
        String rawPages = clip.resolveScreenString(GuiSlotChannels.BOOK_PAGES, relTick, "");
        String[] pages = rawPages.isEmpty() ? new String[] {""} : rawPages.split(PAGE_SEP, -1);
        int pageIndex = Math.max(0, Math.min(pages.length - 1, clip.resolveScreenInt(GuiSlotChannels.BOOK_PAGE, relTick, 0)));

        if (signing)
        {
            renderSigningPage(drawContext, font, clip, relTick, bookX, bookY);

            return;
        }

        String pageIndicator = "Page " + (pageIndex + 1) + " of " + pages.length;
        int indicatorW = font.getWidth(pageIndicator);

        drawContext.drawText(font, pageIndicator, bookX + 192 - 44 - indicatorW, bookY + 18, 0x000000, false);

        Text content = parsePageText(pages[pageIndex], mc, writable);
        List<OrderedText> lines = font.wrapLines(content, 114);
        int maxLines = Math.min(14, lines.size());

        for (int i = 0; i < maxLines; i++)
        {
            drawContext.drawText(font, lines.get(i), bookX + 36, bookY + 32 + i * 9, 0x000000, false);
        }

        if (pageIndex > 0)
        {
            drawContext.drawGuiTexture(PAGE_BACKWARD_TEX, bookX + 43, bookY + 159, 23, 13);
        }

        if (pageIndex < pages.length - 1)
        {
            drawContext.drawGuiTexture(PAGE_FORWARD_TEX, bookX + 116, bookY + 159, 23, 13);
        }

        if (writable)
        {
            drawButton(drawContext, font, bookX - 4, bookY + 196, 98, 20, "Sign", true);
            drawButton(drawContext, font, bookX + 98, bookY + 196, 98, 20, "Done", true);
        }
        else
        {
            drawButton(drawContext, font, bookX - 4, bookY + 196, 200, 20, "Done", true);
        }
    }


    private static void renderSigningPage(DrawContext drawContext, TextRenderer font, GuiPovActionClip clip,
        float relTick, int bookX, int bookY)
    {
        String title = clip.resolveScreenString(GuiSlotChannels.BOOK_TITLE, relTick, "");
        String author = clip.resolveScreenString(GuiSlotChannels.BOOK_AUTHOR, relTick, "");

        drawContext.drawText(font, "Enter Book Title:", bookX + 36, bookY + 34, 0x000000, false);
        drawContext.drawText(font, title + "_", bookX + 36, bookY + 50, 0x000000, false);

        if (!author.isEmpty())
        {
            drawContext.drawCenteredTextWithShadow(font, "by " + author, bookX + 96, bookY + 64, 0xFF555555);
        }

        List<OrderedText> note = font.wrapLines(Text.literal("Note! When you sign the book, it will no longer be editable."), 114);

        for (int i = 0; i < note.size(); i++)
        {
            drawContext.drawText(font, note.get(i), bookX + 36, bookY + 86 + i * 9, 0x000000, false);
        }

        drawButton(drawContext, font, bookX - 4, bookY + 196, 98, 20, "Sign and Close", !title.trim().isEmpty());
        drawButton(drawContext, font, bookX + 98, bookY + 196, 98, 20, "Cancel", true);
    }


    private static void drawButton(DrawContext drawContext, TextRenderer font, int x, int y, int w, int h, String label, boolean active)
    {
        drawContext.drawGuiTexture(active ? WIDGET_BUTTON : WIDGET_BUTTON_DISABLED, x, y, w, h);
        drawContext.drawCenteredTextWithShadow(font, label, x + w / 2, y + (h - 8) / 2, active ? 0xFFFFFFFF : 0xFFA0A0A0);
    }


    private BookScreenRenderer()
    {}
}
