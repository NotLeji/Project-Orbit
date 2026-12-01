package mchorse.bbs_mod.lipsync.settings;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.ui.LanguagePicker;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.Arrays;
import java.util.List;

/**
 * Spoken audio language setting backed by a searchable {@link LanguagePicker}.
 */
public class ValueSpeechLanguage extends ValueString
{
    public static List<UIElement> widget(ValueSpeechLanguage value, UIElement ui)
    {
        UIButton button = new UIButton(LipSyncKeys.CONFIG_LANGUAGE_AUTO, (b) ->
        {
            if (b.getContext() != null)
            {
                LanguagePicker.open(b.getContext(), (picked) -> {});
            }
        });

        button.label = () -> label(value.get());
        button.w(UIConstants.VALUE_WIDTH);

        return Arrays.asList(UIValueFactory.column(button, value));
    }


    private static String label(String code)
    {
        if (code == null || code.isBlank() || Language.AUTO_CODE.equalsIgnoreCase(code.trim()))
        {
            return LipSyncKeys.CONFIG_LANGUAGE_AUTO.get();
        }

        Language language = Languages.byCode(code);

        return language == null ? code : language.name();
    }


    public ValueSpeechLanguage(String id, String defaultValue)
    {
        super(id, defaultValue);
    }
}
