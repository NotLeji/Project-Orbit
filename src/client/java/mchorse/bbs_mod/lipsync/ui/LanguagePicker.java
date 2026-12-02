package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Searchable language picker storing the chosen ISO code or {@code auto} in {@link LipSyncSettings#language}.
 */
public class LanguagePicker
{
    public static void open(UIContext context, Consumer<Language> callback)
    {
        Map<String, Language> labels = new LinkedHashMap<>();

        for (Language language : Languages.all())
        {
            labels.put(language.label(), language);
        }

        UIStringOverlayPanel[] panel = new UIStringOverlayPanel[1];

        panel[0] = new UIStringOverlayPanel(LipSyncKeys.PICK_LANGUAGE_TITLE, false, labels.keySet(), (label) ->
        {
            Language language = labels.get(label);

            if (language != null)
            {
                if (LipSyncSettings.language != null)
                {
                    LipSyncSettings.language.set(language.code());
                }

                panel[0].close();
                callback.accept(language);
            }
        });

        Language current = Languages.current();

        if (current != null)
        {
            panel[0].set(current.label());
        }

        UIOverlay.addOverlay(context, panel[0], 240, 0.6F);
    }
}
