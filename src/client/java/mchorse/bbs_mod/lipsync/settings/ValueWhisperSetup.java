package mchorse.bbs_mod.lipsync.settings;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.ui.UIWhisperSetupOverlayPanel;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.Arrays;
import java.util.List;

/**
 * Action button setting row that opens {@link UIWhisperSetupOverlayPanel}.
 */
public class ValueWhisperSetup extends ValueString
{
    public static List<UIElement> widget(ValueWhisperSetup value, UIElement ui)
    {
        UIButton button = new UIButton(LipSyncKeys.CONFIG_WHISPER_SETUP_BUTTON, (b) ->
        {
            if (b.getContext() != null)
            {
                UIOverlay.addOverlay(b.getContext(), new UIWhisperSetupOverlayPanel());
            }
        });

        button.w(UIConstants.VALUE_WIDTH);

        return Arrays.asList(UIValueFactory.column(button, value));
    }


    public ValueWhisperSetup(String id)
    {
        super(id, "");
    }
}
