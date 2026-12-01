package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;

import java.io.File;

/**
 * Setup and model pre-download overlay for Python + {@code faster-whisper}.
 */
public class UIWhisperSetupOverlayPanel extends UIOverlayPanel
{
    private static final int WIDTH = 330;
    private static final int PADDING = 10;
    private static final int GAP = UIConstants.SCROLL_PADDING;
    private static final int CARD_HEIGHT = 28;
    private static final int PROGRESS_HEIGHT = 16;

    private final UIElement card;
    private final UIElement progressBar;
    private final UIText statusText;
    private final UIText hintText;

    private final UIButton download;
    private final UIButton checkAgain;
    private final UIFlatButton cancelDownload;
    private final UIFlatButton close;
    private final UIIcon folder;
    private final UIIcon copyCommand;

    private WhisperRecognizer.Status status;
    private volatile boolean checking;
    private volatile boolean downloading;
    private volatile boolean cancelled;
    private volatile int downloadProgress;
    private volatile String downloadMessage = "";
    private int checkSequence;


    public UIWhisperSetupOverlayPanel()
    {
        super(LipSyncKeys.SETUP_TITLE);

        this.card = new Card();
        this.card.h(CARD_HEIGHT);

        this.progressBar = new Progress();
        this.progressBar.h(PROGRESS_HEIGHT);

        this.statusText = new UIText();
        this.hintText = new UIText().color(Colors.GRAY, false);

        UIElement column = UI.column(GAP, 0, this.card, this.progressBar, this.statusText, this.hintText);

        column.relative(this.content).x(PADDING).y(PADDING).w(1F, -PADDING * 2);

        this.download = new UIButton(LipSyncKeys.SETUP_DOWNLOAD_MODEL, (b) -> this.startDownload());
        this.checkAgain = new UIButton(LipSyncKeys.SETUP_CHECK_AGAIN, (b) -> this.recheck());
        this.cancelDownload = new UIFlatButton(LipSyncKeys.SETUP_CANCEL, (b) -> this.cancelled = true);
        this.close = new UIFlatButton(UIKeys.GENERAL_CLOSE, (b) -> this.close());

        this.folder = new UIIcon(Icons.FOLDER, (b) -> this.openFolder());
        this.folder.tooltip(LipSyncKeys.SETUP_OPEN_FOLDER);
        this.folder.relative(this.content).x(PADDING).y(1F, -PADDING).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT).anchorY(1F);

        this.copyCommand = new UIIcon(Icons.COPY, (b) -> this.copyInstallCommand());
        this.copyCommand.tooltip(LipSyncKeys.SETUP_COPY_COMMAND);
        this.copyCommand.relative(this.folder).x(1F, UIConstants.MARGIN).y(0).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        this.content.add(column, this.download, this.checkAgain, this.cancelDownload, this.close, this.folder, this.copyCommand);

        this.recheck();
    }


    private void recheck()
    {
        this.checking = true;
        this.checkSequence++;
        int seq = this.checkSequence;

        this.downloadMessage = "";
        this.refreshWidgets();

        Thread thread = new Thread(() ->
        {
            WhisperRecognizer.resetCache();
            WhisperRecognizer.Status fresh = WhisperRecognizer.checkStatus();

            MinecraftClient.getInstance().execute(() ->
            {
                if (seq != this.checkSequence)
                {
                    return;
                }

                this.checking = false;
                this.status = fresh;
                this.refreshWidgets();
            });
        }, "BBS-Whisper-Check");

        thread.setDaemon(true);
        thread.start();
    }


    private void refreshWidgets()
    {
        boolean ready = this.status != null && this.status.available();
        boolean active = this.downloading;
        boolean probing = this.checking;

        if (probing)
        {
            this.statusText.text(LipSyncKeys.PROGRESS_LOADING);
            this.statusText.color(Colors.WHITE, false);
            this.hintText.text(LipSyncKeys.SETUP_HINT);
        }
        else if (ready)
        {
            this.statusText.text(LipSyncKeys.SETUP_STATUS_READY.format(this.status.python()));
            this.statusText.color(Colors.WHITE, false);
            this.hintText.text(LipSyncKeys.SETUP_MODEL_INFO.format(
                WhisperRecognizer.modelName(LipSyncSettings.modelSize()),
                WhisperRecognizer.modelSizeMb(LipSyncSettings.modelSize())
            ));
        }
        else if (this.status != null && !this.status.pythonFound())
        {
            this.statusText.text(LipSyncKeys.SETUP_STATUS_MISSING_PYTHON);
            this.statusText.color(0xffff8a80, false);
            this.hintText.text(LipSyncKeys.SETUP_HINT);
        }
        else
        {
            this.statusText.text(LipSyncKeys.SETUP_STATUS_MISSING_WHISPER);
            this.statusText.color(0xffff8a80, false);
            this.hintText.text(LipSyncKeys.SETUP_HINT);
        }

        if (!this.downloadMessage.isEmpty())
        {
            this.hintText.text(IKey.constant(this.downloadMessage));
        }

        this.progressBar.setVisible(active);
        this.download.setVisible(ready && !active && !probing);
        this.checkAgain.setVisible(!ready && !active && !probing);
        this.cancelDownload.setVisible(active);
        this.close.setVisible(!active);

        this.layoutButtons();
    }


    private void layoutButtons()
    {
        int rightOffset = -PADDING;

        if (this.close.isVisible())
        {
            rightOffset = this.placeRight(this.close, rightOffset);
        }

        if (this.cancelDownload.isVisible())
        {
            rightOffset = this.placeRight(this.cancelDownload, rightOffset);
        }

        if (this.download.isVisible())
        {
            rightOffset = this.placeRight(this.download, rightOffset);
        }

        if (this.checkAgain.isVisible())
        {
            this.placeRight(this.checkAgain, rightOffset);
        }

        if (this.content.hasParent())
        {
            this.content.resize();
        }
    }


    private int placeRight(UIButton button, int rightOffset)
    {
        int width = Math.max(60, this.content.getContext() == null
            ? 84
            : this.content.getContext().batcher.getFont().getWidth(button.label.get()) + 16);

        button.resetFlex().relative(this.content).x(1F, rightOffset).y(1F, -PADDING).w(width).h(UIConstants.CONTROL_HEIGHT).anchor(1F, 1F);

        return rightOffset - width - UIConstants.MARGIN;
    }


    private void startDownload()
    {
        if (this.downloading)
        {
            return;
        }

        String model = WhisperRecognizer.modelName(LipSyncSettings.modelSize());

        this.downloading = true;
        this.cancelled = false;
        this.downloadProgress = 0;
        this.downloadMessage = LipSyncKeys.SETUP_DOWNLOADING.format(model).get();
        this.refreshWidgets();

        Thread thread = new Thread(() ->
        {
            try
            {
                boolean ok = WhisperRecognizer.downloadModel(
                    model,
                    (pct) -> this.downloadProgress = pct,
                    () -> this.cancelled
                );

                MinecraftClient.getInstance().execute(() ->
                {
                    this.downloading = false;
                    this.downloadMessage = ok
                        ? LipSyncKeys.SETUP_DOWNLOAD_DONE.format(model).get()
                        : LipSyncKeys.PROGRESS_CANCELLED.get();
                    this.refreshWidgets();
                });
            }
            catch (Exception e)
            {
                MinecraftClient.getInstance().execute(() ->
                {
                    this.downloading = false;
                    this.downloadMessage = String.valueOf(e.getMessage());
                    this.refreshWidgets();
                });
            }
        }, "BBS-Whisper-Download");

        thread.setDaemon(true);
        thread.start();
    }


    private void copyInstallCommand()
    {
        MinecraftClient.getInstance().keyboard.setClipboard(WhisperRecognizer.PIP_INSTALL_COMMAND);
    }


    private void openFolder()
    {
        File dir = WhisperRecognizer.modelsFolder();

        dir.mkdirs();
        UIUtils.openFolder(dir);
    }


    @Override
    public int getPreferredWidth()
    {
        return WIDTH;
    }


    @Override
    public int getContentHeight()
    {
        return 175;
    }


    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.layoutButtons();
    }


    @Override
    public void onClose()
    {
        super.onClose();

        this.cancelled = true;
        this.checkSequence++;
    }


    private class Card extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, BBSSettings.deepSurface());

            FontRenderer font = context.batcher.getFont();
            String model = WhisperRecognizer.modelName(LipSyncSettings.modelSize());
            int mb = WhisperRecognizer.modelSizeMb(LipSyncSettings.modelSize());
            String line = model + " (~" + mb + " MB)";

            context.batcher.textShadow(line, this.area.x + 8, this.area.my(font.getHeight()), Colors.WHITE);
            super.render(context);
        }
    }


    private class Progress extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, BBSSettings.deepSurface());

            float fraction = Math.max(0F, Math.min(1F, UIWhisperSetupOverlayPanel.this.downloadProgress / 100F));

            if (fraction > 0F)
            {
                context.batcher.box(
                    this.area.x,
                    this.area.y,
                    this.area.x + this.area.w * fraction,
                    this.area.ey(),
                    BBSSettings.primaryColor(Colors.A100)
                );
            }

            FontRenderer font = context.batcher.getFont();
            String pct = UIWhisperSetupOverlayPanel.this.downloadProgress + "%";

            context.batcher.textShadow(pct, this.area.mx(font.getWidth(pct)), this.area.my(font.getHeight()), Colors.WHITE);
            super.render(context);
        }
    }
}
