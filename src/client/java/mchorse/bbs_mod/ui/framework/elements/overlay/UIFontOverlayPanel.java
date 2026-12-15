package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.fonts.FontManager;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import net.minecraft.client.MinecraftClient;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Font picker overlay showing each font's clean name on the left and a live
 * "Lorem Ipsum" preview rendered in that font on the right.
 */
public class UIFontOverlayPanel extends UIOverlayPanel
{
    public static final String PREVIEW_TEXT = "Lorem Ipsum";

    private static final int PREVIEW_FONT_SIZE = 12;
    private static final int ROW_HEIGHT = 22;
    private static final int PANEL_WIDTH = 340;

    public UISearchList<Link> fonts;

    private final Consumer<Link> callback;
    private final boolean none;

    public UIFontOverlayPanel(IKey title, Collection<Link> links, Consumer<Link> callback)
    {
        this(title, true, links, callback);
    }

    public UIFontOverlayPanel(IKey title, boolean none, Collection<Link> links, Consumer<Link> callback)
    {
        super(title);

        this.none = none;
        this.callback = callback;

        this.fonts = new UISearchList<>(new UIFontList((list) -> this.accept(list.get(0))));
        this.fonts.label(UIKeys.GENERAL_SEARCH).full(this.content).x(6).w(1F, -12);

        this.fonts.list.add(links);
        this.fonts.list.sort();
        this.fonts.list.scroll.scrollSpeed *= 2;

        if (this.none)
        {
            this.fonts.list.getList().add(0, null);
            this.fonts.list.update();
        }

        this.content.add(this.fonts);
    }

    @Override
    public int getPreferredWidth()
    {
        return PANEL_WIDTH;
    }

    public UIFontOverlayPanel set(Link link)
    {
        this.fonts.filter("", true);

        if (link == null)
        {
            if (this.none)
            {
                this.fonts.list.setIndex(0);
            }
            else
            {
                this.fonts.list.deselect();
            }

            return this;
        }

        this.fonts.list.setCurrentScroll(link);

        if (this.none && this.fonts.list.isDeselected())
        {
            this.fonts.list.setIndex(0);
        }

        return this;
    }

    protected void accept(Link link)
    {
        if (this.callback != null)
        {
            this.callback.accept(link);
        }
    }

    private static class UIFontList extends UIList<Link>
    {
        public UIFontList(Consumer<List<Link>> callback)
        {
            super(callback, Objects::equals);

            this.scroll.scrollItemSize = ROW_HEIGHT;
        }

        @Override
        protected boolean sortElements()
        {
            this.list.sort((a, b) ->
            {
                if (a == null)
                {
                    return b == null ? 0 : -1;
                }

                if (b == null)
                {
                    return 1;
                }

                return NaturalOrderComparator.compare(true, FontManager.getDisplayName(a), FontManager.getDisplayName(b));
            });

            return true;
        }

        @Override
        protected String elementToString(UIContext context, int i, Link element)
        {
            return element == null ? UIKeys.GENERAL_NONE.get() : FontManager.getDisplayName(element);
        }

        @Override
        protected void renderElementPart(UIContext context, Link element, int i, int x, int y, boolean hover, boolean selected)
        {
            FontRenderer uiFont = context.batcher.getFont();
            int h = this.scroll.scrollItemSize;
            int padding = ROW_PADDING + 2;
            int color = RowStyle.textColor(hover || selected);
            int innerW = Math.max(0, this.area.w - padding * 2);
            int nameMaxW = Math.max(40, (int) (innerW * 0.54F));
            int previewX = x + padding + nameMaxW + 8;
            int previewMaxW = Math.max(0, x + this.area.w - padding - previewX);

            String label = uiFont.limitToWidth(this.elementToString(context, i, element), nameMaxW);

            context.batcher.textShadow(label, x + padding, y + (h - uiFont.getHeight()) / 2, color);

            if (previewMaxW > 16)
            {
                float scale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
                FontRenderer previewFont = element == null ? uiFont : BBSModClient.getFonts().get(element, PREVIEW_FONT_SIZE, scale);

                if (previewFont == null)
                {
                    previewFont = uiFont;
                }

                String sample = previewFont.limitToWidth(PREVIEW_TEXT, previewMaxW);
                int sampleY = y + (h - previewFont.getHeight()) / 2;
                FontRenderer previous = context.batcher.setFont(previewFont);

                context.batcher.textShadow(sample, previewX, sampleY, color);
                context.batcher.setFont(previous);
            }
        }
    }
}
