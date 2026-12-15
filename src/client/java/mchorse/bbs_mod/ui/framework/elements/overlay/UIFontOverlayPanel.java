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
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Font picker overlay showing each font's clean name on the left and a live
 * "Lorem Ipsum" preview rendered in that font on the right.
 *
 * <p>Preview fonts are read off-thread and baked at most one per frame after
 * scrolling settles so browsing large OS font libraries stays smooth.</p>
 */
public class UIFontOverlayPanel extends UIOverlayPanel
{
    public static final String PREVIEW_TEXT = "Lorem Ipsum";

    private static final int PREVIEW_FONT_SIZE = 12;
    private static final int ROW_HEIGHT = 22;
    private static final int PANEL_WIDTH = 340;
    private static final long SCROLL_DEBOUNCE_MS = 80L;
    private static final int PRELOAD_PER_FRAME = 1;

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

    @Override
    public void render(UIContext context)
    {
        BBSModClient.getFonts().pumpPreload(PRELOAD_PER_FRAME);

        super.render(context);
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
        private double lastScroll = Double.NaN;
        private long lastScrollTime;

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
        public void render(UIContext context)
        {
            double currentScroll = this.scroll.getScroll();

            if (Double.isNaN(this.lastScroll) || Math.abs(currentScroll - this.lastScroll) > 0.01D)
            {
                this.lastScroll = currentScroll;
                this.lastScrollTime = System.currentTimeMillis();
            }

            super.render(context);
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
                this.renderPreview(context, element, uiFont, previewX, y, h, previewMaxW, color);
            }
        }

        private void renderPreview(UIContext context, Link element, FontRenderer uiFont, int x, int y, int h, int maxW, int color)
        {
            FontRenderer previewFont = uiFont;
            int previewColor = color;

            if (element != null)
            {
                float scale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
                FontManager manager = BBSModClient.getFonts();
                FontRenderer cached = manager.getCached(element, PREVIEW_FONT_SIZE, scale);

                if (cached != null)
                {
                    previewFont = cached;
                }
                else if (!manager.isLoaded(element, PREVIEW_FONT_SIZE, scale))
                {
                    previewColor = Colors.setA(color, 0.45F);

                    if (System.currentTimeMillis() - this.lastScrollTime >= SCROLL_DEBOUNCE_MS)
                    {
                        manager.preloadAsync(element, PREVIEW_FONT_SIZE, scale);
                    }
                }
            }

            String sample = previewFont.limitToWidth(PREVIEW_TEXT, maxW);
            int sampleY = y + (h - previewFont.getHeight()) / 2;
            FontRenderer previous = context.batcher.setFont(previewFont);

            context.batcher.textShadow(sample, x, sampleY, previewColor);
            context.batcher.setFont(previous);
        }
    }
}
