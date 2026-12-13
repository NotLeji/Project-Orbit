package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.fonts.FontManager;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Overlay picker for fonts across BBS assets ({@code assets:fonts/...}) and OS
 * system/user font libraries ({@code sysfont:...}), with source filter tabs and refresh.
 */
public class UIFontOverlayPanel extends UIStringOverlayPanel
{
    private FontFilter mode = FontFilter.ALL;
    private String selected;

    private static List<String> toStrings(Collection<Link> links)
    {
        List<String> strings = new ArrayList<>(links.size());

        for (Link link : links)
        {
            strings.add(link.toString());
        }

        return strings;
    }

    public UIFontOverlayPanel(IKey title, Consumer<Link> callback)
    {
        super(title, true, toStrings(FontManager.getFontLinks()), (str) ->
        {
            if (callback != null)
            {
                callback.accept(str.isEmpty() ? null : Link.create(str));
            }
        });

        UIIcon allButton = new UIIcon(Icons.LIST, (b) -> this.setMode(FontFilter.ALL));
        allButton.tooltip(UIKeys.OVERLAYS_FONTS_ALL, Direction.BOTTOM);
        allButton.highlight(() -> this.mode == FontFilter.ALL, Direction.BOTTOM);

        UIIcon assetsButton = new UIIcon(Icons.FOLDER, (b) -> this.setMode(FontFilter.ASSETS));
        assetsButton.tooltip(UIKeys.OVERLAYS_FONTS_ASSETS, Direction.BOTTOM);
        assetsButton.highlight(() -> this.mode == FontFilter.ASSETS, Direction.BOTTOM);

        UIIcon systemButton = new UIIcon(Icons.GLOBE, (b) -> this.setMode(FontFilter.SYSTEM));
        systemButton.tooltip(UIKeys.OVERLAYS_FONTS_SYSTEM, Direction.BOTTOM);
        systemButton.highlight(() -> this.mode == FontFilter.SYSTEM, Direction.BOTTOM);

        UIIcon refreshButton = new UIIcon(Icons.REFRESH, (b) -> this.refreshFonts());
        refreshButton.tooltip(UIKeys.OVERLAYS_FONTS_REFRESH, Direction.BOTTOM);

        this.icons.add(allButton, assetsButton, systemButton, refreshButton);
    }

    @Override
    public UIStringOverlayPanel set(String string)
    {
        this.selected = string;

        return super.set(string);
    }

    @Override
    protected void accept(String string)
    {
        this.selected = this.getValue(string);

        super.accept(string);
    }

    private void setMode(FontFilter mode)
    {
        if (this.mode == mode)
        {
            return;
        }

        this.mode = mode;
        this.reloadList();
    }

    private void refreshFonts()
    {
        FontManager fonts = BBSModClient.getFonts();

        if (fonts != null)
        {
            fonts.refreshSystemFonts();
        }

        this.reloadList();
    }

    private void reloadList()
    {
        List<Link> links;

        if (this.mode == FontFilter.ASSETS)
        {
            links = FontManager.getAssetFontLinks();
        }
        else if (this.mode == FontFilter.SYSTEM)
        {
            links = FontManager.getSystemFontLinks();
        }
        else
        {
            links = FontManager.getFontLinks();
        }

        String filter = this.strings.search.getText();

        this.strings.list.clear();
        this.strings.list.add(toStrings(links));
        this.strings.list.sort();
        this.strings.list.getList().add(0, UIKeys.GENERAL_NONE.get());
        this.strings.list.update();
        this.strings.filter(filter, true);

        if (this.selected != null && !this.selected.isEmpty())
        {
            this.strings.list.setCurrentScroll(this.selected);
        }

        if (this.strings.list.isDeselected())
        {
            this.strings.list.setIndex(0);
        }
    }

    private enum FontFilter
    {
        ALL, ASSETS, SYSTEM;
    }
}
