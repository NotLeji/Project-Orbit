package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Settings row under Performance for toggling persistent form thumbnail disk caching and
 * clearing the cached PNG files on disk.
 */
public class UIThumbnailCacheRow implements UISettingsLayout.IValueRow
{
    public static String formatStats(FormThumbnailCache.CacheStats stats)
    {
        if (stats == null || stats.count <= 0)
        {
            return UIKeys.CONFIG_THUMBNAIL_CACHE_EMPTY.get();
        }

        double mb = stats.bytes / (1024D * 1024D);

        return UIKeys.CONFIG_THUMBNAIL_CACHE_STATS.format(stats.count, String.format(Locale.ROOT, "%.2f", mb)).get();
    }


    @Override
    public List<BaseValue> getValues()
    {
        return Collections.singletonList(BBSSettings.thumbnailDiskCache);
    }


    @Override
    public List<UIElement> create(UIElement ui)
    {
        UISettingsOverlayPanel panel = ui instanceof UISettingsOverlayPanel overlay ? overlay : null;
        List<UIElement> elements = new ArrayList<>(UIValueMap.create(BBSSettings.thumbnailDiskCache, panel));

        UILabel status = UI.label(IKey.constant(formatStats(FormThumbnailCache.getDiskStats())), 0).labelAnchor(0, 0.5F);
        UIButton clear = new UIButton(UIKeys.CONFIG_THUMBNAIL_CACHE_CLEAR, (b) ->
        {
            FormThumbnailCache.CacheStats remaining = FormThumbnailCache.clearDiskAndMemory();

            status.label = remaining.count == 0
                ? UIKeys.CONFIG_THUMBNAIL_CACHE_CLEARED
                : IKey.constant(formatStats(remaining));
        });

        elements.add(UI.row(4, 0, 20, clear, status));

        return elements;
    }
}
