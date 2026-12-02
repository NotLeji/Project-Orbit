package mchorse.bbs_mod.lipsync.settings;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.ui.UIModelDownloadOverlayPanel;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.Arrays;
import java.util.List;

/**
 * Settings row that opens {@link UIModelDownloadOverlayPanel} in management mode.
 */
public class ValueModelManager extends ValueString
{
    public static List<UIElement> widget(ValueModelManager value, UIElement ui)
    {
        UIButton button = new UIButton(LipSyncKeys.CONFIG_MODEL_OPEN_MANAGER, (b) ->
        {
            if (b.getContext() != null)
            {
                Language current = Languages.current();

                UIOverlay.addOverlay(b.getContext(), new UIModelDownloadOverlayPanel(current, true));
            }
        });

        button.w(UIConstants.VALUE_WIDTH);

        return Arrays.asList(UIValueFactory.column(button, value));
    }


    public ValueModelManager(String id)
    {
        super(id, "");
    }
}
