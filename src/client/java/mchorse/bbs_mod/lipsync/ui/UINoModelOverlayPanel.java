package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.settings.ui.UISettingsOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Notification shown when generating lip sync without the required speech model or runtime.
 * Lets the user jump straight into the direct model download dialog or Lip Sync Settings.
 */
public class UINoModelOverlayPanel extends UIMessageOverlayPanel
{
    public final UIButton download;
    public final UIFlatButton openSettings;
    public final UIFlatButton close;


    public UINoModelOverlayPanel(Language language, ModelStore.Spec spec)
    {
        super(
            ModelStore.isDownloaded(spec) ? LipSyncKeys.NOTIFICATION_NO_RUNTIME_TITLE : LipSyncKeys.NOTIFICATION_NO_MODEL_TITLE,
            (ModelStore.isDownloaded(spec) ? LipSyncKeys.NOTIFICATION_NO_RUNTIME_MESSAGE : LipSyncKeys.NOTIFICATION_NO_MODEL_MESSAGE)
                .format(spec != null ? spec.name() : (language != null ? language.name() : ""))
        );

        this.download = new UIButton(ModelStore.isDownloaded(spec) ? LipSyncKeys.MODEL_INSTALL : LipSyncKeys.MODEL_DOWNLOAD, (b) ->
        {
            UIContext context = this.getContext();

            this.close();

            if (context != null)
            {
                UIOverlay.addOverlay(context, new UIModelDownloadOverlayPanel(language, false));
            }
        });

        this.openSettings = new UIFlatButton(LipSyncKeys.NOTIFICATION_OPEN_SETTINGS, (b) ->
        {
            UIContext context = this.getContext();

            this.close();

            if (context != null)
            {
                UISettingsOverlayPanel panel = new UISettingsOverlayPanel();

                panel.showCategory("lipsync", "speech");
                UIOverlay.addOverlay(context, panel, 430, 400);
            }
        });

        this.close = new UIFlatButton(UIKeys.GENERAL_CLOSE, (b) -> this.close());

        UIElement bar = UI.row(6, this.download, this.openSettings, this.close);

        bar.relative(this.content).x(0.5F).y(1F, -10).w(0.9F).h(20).anchor(0.5F, 1F);
        this.content.add(bar);
        this.bottom = bar;
    }
}
