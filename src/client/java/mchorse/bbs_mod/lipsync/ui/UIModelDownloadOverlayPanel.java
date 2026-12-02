package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.settings.ui.UISettingsOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;

import java.util.Locale;

/**
 * The "download the speech model" dialog for {@code faster-whisper}. Mirrors {@link ModelStore}
 * each frame — offer, downloading, verifying, error, ready — keeps downloads running when hidden,
 * and auto-closes to run {@link ModelStore#fireReady()} once both model and runtime are ready.
 */
public class UIModelDownloadOverlayPanel extends UIOverlayPanel
{
    private static final int WIDTH = 360;
    private static final int PADDING = 10;
    private static final int GAP = UIConstants.SCROLL_PADDING;
    private static final int CARD_HEIGHT = 32;
    private static final int PROGRESS_HEIGHT = 20;
    private static final int ERROR_COLOR = 0xffff8a80;

    private final UIElement card;
    private final UIElement progress;
    private final UIText message;
    private final UIText hint;

    private final UIButton download;
    private final UIButton install;
    private final UIButton checkAgain;
    private final UIButton later;
    private final UIButton hide;
    private final UIButton cancel;
    private final UIButton retry;
    private final UIButton changeLanguage;
    private final UIIcon folder;
    private final UIIcon settings;
    private final UIIcon copyLink;
    private final UIIcon copyCommand;

    private final boolean manageMode;

    private Language current;
    private WhisperRecognizer.Status runtimeStatus;
    private volatile boolean checkingRuntime;
    private int checkSequence;

    private ModelStore.State shown;
    private ModelStore.Error shownError;
    private WhisperRecognizer.InstallState shownInstall;
    private String shownInstallMessage = "";
    private Language shownLanguage;
    private String shownModelName;
    private boolean shownDownloaded;
    private boolean shownRuntimeReady;
    private boolean shownChecking;


    private static int width(IKey label, boolean main)
    {
        int text = Batcher2D.getDefaultTextRenderer().getWidth(label.get()) + 16;

        return main ? Math.max(UIConstants.VALUE_WIDTH, text) : Math.max(50, text);
    }


    private static String megabytes(long bytes)
    {
        return String.format(Locale.ROOT, "%.1f", bytes / 1048576D);
    }


    public UIModelDownloadOverlayPanel(Language language)
    {
        this(language, false);
    }


    public UIModelDownloadOverlayPanel(Language language, boolean manageMode)
    {
        super(LipSyncKeys.MODEL_TITLE);

        this.current = language;
        this.manageMode = manageMode;
        this.runtimeStatus = WhisperRecognizer.cachedStatus();

        this.card = new Card();
        this.card.h(CARD_HEIGHT);
        this.progress = new Progress();
        this.progress.h(PROGRESS_HEIGHT);
        this.message = new UIText();
        this.hint = new UIText();
        this.hint.color(Colors.GRAY, false);

        UIElement column = UI.column(GAP, 0, this.card, this.progress, this.message, this.hint);

        column.relative(this.content).x(PADDING).y(PADDING).w(1F, -PADDING * 2);

        this.download = new UIButton(LipSyncKeys.MODEL_DOWNLOAD, (b) -> this.startDownload());
        this.install = new UIButton(LipSyncKeys.MODEL_INSTALL, (b) -> this.startRuntimeInstall());
        this.checkAgain = new UIFlatButton(LipSyncKeys.MODEL_CHECK_AGAIN, (b) -> this.recheckRuntime(true));
        this.retry = new UIButton(LipSyncKeys.MODEL_RETRY, (b) -> this.retryAction());
        this.hide = new UIButton(LipSyncKeys.MODEL_HIDE, (b) -> this.close());
        this.later = new UIFlatButton(LipSyncKeys.MODEL_LATER, (b) -> this.close());
        this.cancel = new UIFlatButton(LipSyncKeys.MODEL_CANCEL, (b) -> this.cancelActive());

        this.changeLanguage = new UIFlatButton(LipSyncKeys.MODEL_LANGUAGE, (b) -> this.pickLanguage());
        this.changeLanguage.relative(this.card).x(1F, -UIConstants.SCROLL_PADDING).y(0.5F).w(width(this.changeLanguage.label, false)).anchor(1F, 0.5F);
        this.card.add(this.changeLanguage);

        this.folder = new UIIcon(Icons.FOLDER, (b) -> this.openFolder());
        this.folder.tooltip(LipSyncKeys.MODEL_OPEN_FOLDER);
        this.folder.relative(this.content).x(PADDING).y(1F, -PADDING).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT).anchorY(1F);

        this.settings = new UIIcon(Icons.GEAR, (b) -> this.openSettings());
        this.settings.tooltip(LipSyncKeys.MODEL_OPEN_SETTINGS);
        this.settings.relative(this.folder).x(1F, UIConstants.MARGIN).y(0).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        UIElement iconAnchor = this.manageMode ? this.folder : this.settings;

        this.copyLink = new UIIcon(Icons.LINK, (b) -> this.copyLink());
        this.copyLink.tooltip(LipSyncKeys.MODEL_COPY_LINK);
        this.copyLink.relative(iconAnchor).x(1F, UIConstants.MARGIN).y(0).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        this.copyCommand = new UIIcon(Icons.COPY, (b) -> this.copyCommand());
        this.copyCommand.tooltip(LipSyncKeys.MODEL_COPY_COMMAND);
        this.copyCommand.relative(iconAnchor).x(1F, UIConstants.MARGIN).y(0).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        this.content.add(
            column,
            this.download,
            this.install,
            this.checkAgain,
            this.retry,
            this.hide,
            this.later,
            this.cancel,
            this.folder,
            this.settings,
            this.copyLink,
            this.copyCommand
        );

        ModelStore.clearError();
        WhisperRecognizer.clearInstallError();
        this.recheckRuntime(false);
        this.apply(ModelStore.state(), ModelStore.error());
    }


    private ModelStore.Spec spec()
    {
        return ModelStore.spec(LipSyncSettings.modelSize());
    }


    private boolean isRuntimeReady()
    {
        return this.runtimeStatus != null && this.runtimeStatus.available();
    }


    private void recheckRuntime(boolean resetCache)
    {
        this.checkingRuntime = true;
        this.checkSequence++;

        int seq = this.checkSequence;

        Thread thread = new Thread(() ->
        {
            if (resetCache)
            {
                WhisperRecognizer.resetCache();
            }

            WhisperRecognizer.Status fresh = WhisperRecognizer.checkStatus();

            MinecraftClient.getInstance().execute(() ->
            {
                if (seq != this.checkSequence)
                {
                    return;
                }

                this.checkingRuntime = false;
                this.runtimeStatus = fresh;

                if (!this.manageMode && fresh.available() && ModelStore.isDownloaded(this.spec()))
                {
                    ModelStore.fireReady();
                    this.close();

                    return;
                }

                this.apply(ModelStore.state(), ModelStore.error());
            });
        }, "BBS-Whisper-Check");

        thread.setDaemon(true);
        thread.start();
    }


    private void startDownload()
    {
        ModelStore.Spec spec = this.spec();

        if (spec != null)
        {
            ModelStore.download(spec);
        }

        /* Install faster-whisper in parallel so first-time setup takes one click. */
        if (!this.isRuntimeReady() && WhisperRecognizer.installState() != WhisperRecognizer.InstallState.INSTALLING)
        {
            WhisperRecognizer.installRuntime();
        }
    }


    private void startRuntimeInstall()
    {
        WhisperRecognizer.installRuntime();
    }


    private void retryAction()
    {
        if (ModelStore.state() == ModelStore.State.ERROR)
        {
            this.startDownload();
        }
        else if (WhisperRecognizer.installState() == WhisperRecognizer.InstallState.ERROR)
        {
            WhisperRecognizer.installRuntime();
        }
        else
        {
            this.startDownload();
        }
    }


    private void cancelActive()
    {
        ModelStore.cancelDownload();
        WhisperRecognizer.cancelInstall();
    }


    private void openSettings()
    {
        UIContext context = this.getContext();

        this.close();

        if (context != null)
        {
            UISettingsOverlayPanel panel = new UISettingsOverlayPanel();

            panel.showCategory("lipsync", "speech");
            UIOverlay.addOverlay(context, panel, 430, 400);
        }
    }


    private void pickLanguage()
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        LanguagePicker.open(context, (picked) ->
        {
            this.current = picked;
            ModelStore.clearError();
        });
    }


    private void openFolder()
    {
        ModelStore.folder().mkdirs();
        UIUtils.openFolder(ModelStore.folder());
    }


    private void copyLink()
    {
        ModelStore.Spec spec = this.spec();

        if (spec != null)
        {
            MinecraftClient.getInstance().keyboard.setClipboard(spec.repoUrl());
        }
    }


    private void copyCommand()
    {
        MinecraftClient.getInstance().keyboard.setClipboard(WhisperRecognizer.PIP_INSTALL_COMMAND);
    }


    @Override
    public int getPreferredWidth()
    {
        return WIDTH;
    }


    @Override
    public int getContentHeight()
    {
        /* Keep user-resized height once dragged. */
        if (this.wasResized() || this.message.area.h <= 0)
        {
            return -1;
        }

        int bottom = this.message.area.ey();

        if (this.hint.isVisible() && this.hint.area.h > 0)
        {
            bottom = Math.max(bottom, this.hint.area.ey());
        }

        return bottom - this.area.y + PADDING + UIConstants.CONTROL_HEIGHT + PADDING;
    }


    @Override
    public void confirm()
    {
        if (this.download.isVisible())
        {
            this.startDownload();
        }
        else if (this.install.isVisible())
        {
            this.startRuntimeInstall();
        }
        else if (this.retry.isVisible())
        {
            this.retryAction();
        }
        else if (this.checkAgain.isVisible())
        {
            this.recheckRuntime(true);
        }
        else if (this.hide.isVisible())
        {
            this.close();
        }
    }


    @Override
    public void render(UIContext context)
    {
        ModelStore.State state = ModelStore.state();
        WhisperRecognizer.InstallState installState = WhisperRecognizer.installState();
        String installMsg = WhisperRecognizer.installMessage();
        ModelStore.Spec spec = this.spec();
        boolean downloaded = ModelStore.isDownloaded(spec);
        WhisperRecognizer.Status cached = WhisperRecognizer.cachedStatus();

        if (cached != null)
        {
            this.runtimeStatus = cached;
        }

        boolean runtimeReady = this.isRuntimeReady();

        if (!this.manageMode
            && state == ModelStore.State.IDLE
            && installState == WhisperRecognizer.InstallState.IDLE
            && downloaded
            && runtimeReady)
        {
            /* Close after render pass finishes. */
            MinecraftClient.getInstance().send(this::close);

            return;
        }

        boolean changed = state != this.shown
            || ModelStore.error() != this.shownError
            || installState != this.shownInstall
            || !installMsg.equals(this.shownInstallMessage)
            || this.current != this.shownLanguage
            || !spec.name().equals(this.shownModelName)
            || downloaded != this.shownDownloaded
            || runtimeReady != this.shownRuntimeReady
            || this.checkingRuntime != this.shownChecking;

        if (changed)
        {
            this.apply(state, ModelStore.error());
        }

        super.render(context);
    }


    private void apply(ModelStore.State state, ModelStore.Error error)
    {
        ModelStore.Spec spec = this.spec();
        boolean downloaded = ModelStore.isDownloaded(spec);
        boolean runtimeReady = this.isRuntimeReady();
        WhisperRecognizer.InstallState installState = WhisperRecognizer.installState();

        this.shown = state;
        this.shownError = error;
        this.shownInstall = installState;
        this.shownInstallMessage = WhisperRecognizer.installMessage();
        this.shownLanguage = this.current;
        this.shownModelName = spec.name();
        this.shownDownloaded = downloaded;
        this.shownRuntimeReady = runtimeReady;
        this.shownChecking = this.checkingRuntime;

        if (state != ModelStore.State.IDLE)
        {
            this.applyBusyOrError(state, error);
        }
        else if (installState != WhisperRecognizer.InstallState.IDLE)
        {
            this.applyRuntimeInstall(installState);
        }
        else
        {
            this.applyIdle(spec, downloaded, runtimeReady);
        }

        UIElement parent = this.getParent();

        if (parent != null)
        {
            parent.resize();
        }
        else
        {
            this.resize();
        }
    }


    private void applyRuntimeInstall(WhisperRecognizer.InstallState installState)
    {
        boolean installing = installState == WhisperRecognizer.InstallState.INSTALLING;

        this.changeLanguage.setVisible(!installing);
        this.progress.setVisible(installing);
        this.download.setVisible(false);
        this.install.setVisible(false);
        this.checkAgain.setVisible(!installing);
        this.hide.setVisible(installing);
        this.cancel.setVisible(installing);
        this.retry.setVisible(!installing);
        this.later.setVisible(!installing);
        this.later.label = this.manageMode ? UIKeys.GENERAL_CLOSE : LipSyncKeys.MODEL_LATER;
        this.folder.setVisible(!installing);
        this.settings.setVisible(!installing && !this.manageMode);
        this.copyLink.setVisible(false);
        this.copyCommand.setVisible(!installing);

        if (installing)
        {
            this.message.color(Colors.LIGHTEST_GRAY, false);
            this.message.text(LipSyncKeys.MODEL_INSTALLING);
            this.hint.setVisible(!this.shownInstallMessage.isEmpty());
            this.hint.text(IKey.constant(this.shownInstallMessage));
            this.placeRight(this.hide, this.cancel);
        }
        else
        {
            this.message.color(ERROR_COLOR, false);
            this.message.text(IKey.constant(WhisperRecognizer.installError()));
            this.hint.setVisible(true);
            this.hint.text(LipSyncKeys.MODEL_WHISPER_HINT);
            this.placeRight(this.retry, this.checkAgain, this.later);
        }
    }


    private void applyIdle(ModelStore.Spec spec, boolean downloaded, boolean runtimeReady)
    {
        this.changeLanguage.setVisible(true);
        this.progress.setVisible(false);
        this.hide.setVisible(false);
        this.cancel.setVisible(false);
        this.retry.setVisible(false);
        this.folder.setVisible(true);
        this.settings.setVisible(!this.manageMode);
        this.later.setVisible(true);
        this.later.label = this.manageMode ? UIKeys.GENERAL_CLOSE : LipSyncKeys.MODEL_LATER;

        if (downloaded && runtimeReady)
        {
            this.hint.setVisible(false);
            this.install.setVisible(false);
            this.checkAgain.setVisible(false);
            this.copyLink.setVisible(true);
            this.copyCommand.setVisible(false);
            this.download.setVisible(true);
            this.download.label = LipSyncKeys.MODEL_REDOWNLOAD;
            this.message.color(Colors.ACTIVE, false);
            this.message.text(LipSyncKeys.CONFIG_MODEL_STATUS_READY);
            this.placeRight(this.download, this.later);

            return;
        }

        if (downloaded)
        {
            this.download.setVisible(false);
            this.copyLink.setVisible(false);
            this.copyCommand.setVisible(!this.checkingRuntime);
            this.install.setVisible(!this.checkingRuntime);
            this.checkAgain.setVisible(!this.checkingRuntime);
            this.hint.setVisible(true);

            if (this.checkingRuntime)
            {
                this.message.color(Colors.LIGHTEST_GRAY, false);
                this.message.text(LipSyncKeys.PROGRESS_LOADING);
                this.hint.text(LipSyncKeys.MODEL_WHISPER_HINT);
                this.placeRight(this.later);
            }
            else
            {
                String detail = this.runtimeStatus != null && !this.runtimeStatus.message().isEmpty()
                    ? this.runtimeStatus.message()
                    : WhisperRecognizer.PIP_INSTALL_COMMAND;

                this.message.color(ERROR_COLOR, false);
                this.message.text(LipSyncKeys.MODEL_WHISPER_MISSING_RUNTIME.format(spec.name()));
                this.hint.text(IKey.constant(detail));
                this.placeRight(this.install, this.checkAgain, this.later);
            }

            return;
        }

        this.install.setVisible(false);
        this.checkAgain.setVisible(false);
        this.copyLink.setVisible(true);
        this.copyCommand.setVisible(false);
        this.download.setVisible(true);
        this.download.label = spec.megabytes() > 0
            ? LipSyncKeys.MODEL_DOWNLOAD_SIZE.format(LipSyncKeys.size(spec.megabytes()))
            : LipSyncKeys.MODEL_DOWNLOAD;
        this.message.color(Colors.LIGHTEST_GRAY, false);
        this.message.text(LipSyncKeys.MODEL_MESSAGE);
        this.hint.setVisible(!runtimeReady && !this.checkingRuntime);
        this.hint.text(LipSyncKeys.MODEL_WHISPER_HINT);
        this.placeRight(this.download, this.later);
    }


    private void applyBusyOrError(ModelStore.State state, ModelStore.Error error)
    {
        boolean downloading = state == ModelStore.State.DOWNLOADING;
        boolean verifying = state == ModelStore.State.VERIFYING;
        boolean failed = state == ModelStore.State.ERROR;

        this.changeLanguage.setVisible(failed);
        this.progress.setVisible(downloading || verifying);
        this.hint.setVisible(failed);
        this.download.setVisible(false);
        this.install.setVisible(false);
        this.checkAgain.setVisible(false);
        this.hide.setVisible(downloading || verifying);
        this.cancel.setVisible(downloading);
        this.retry.setVisible(failed);
        this.later.setVisible(failed);
        this.later.label = this.manageMode ? UIKeys.GENERAL_CLOSE : LipSyncKeys.MODEL_LATER;
        this.folder.setVisible(failed);
        this.settings.setVisible(failed && !this.manageMode);
        this.copyLink.setVisible(failed);
        this.copyCommand.setVisible(false);
        this.message.color(Colors.LIGHTEST_GRAY, false);

        if (downloading)
        {
            this.message.text(LipSyncKeys.MODEL_DOWNLOADING_HINT);
            this.placeRight(this.hide, this.cancel);
        }
        else if (verifying)
        {
            this.message.text(LipSyncKeys.MODEL_EXTRACTING);
            this.placeRight(this.hide);
        }
        else if (failed)
        {
            IKey reason = error == ModelStore.Error.CORRUPT ? LipSyncKeys.MODEL_ERROR_CORRUPT
                : error == ModelStore.Error.DISK ? LipSyncKeys.MODEL_ERROR_DISK
                : LipSyncKeys.MODEL_ERROR_NETWORK;

            this.message.text(reason);
            this.message.color(ERROR_COLOR, false);
            this.hint.text(LipSyncKeys.MODEL_ERROR_HINT);
            this.placeRight(this.retry, this.later);
        }
    }


    private void placeRight(UIButton... buttons)
    {
        int offset = PADDING;

        for (UIButton button : buttons)
        {
            int w = width(button.label, !(button instanceof UIFlatButton));

            button.resetFlex().relative(this.content).x(1F, -offset).y(1F, -PADDING).w(w).h(UIConstants.CONTROL_HEIGHT).anchor(1F, 1F);
            offset += w + UIConstants.MARGIN;
        }
    }


    /**
     * Language and model summary strip with globe icon and inline language switch.
     */
    private class Card extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            Language language = UIModelDownloadOverlayPanel.this.current;
            ModelStore.Spec spec = UIModelDownloadOverlayPanel.this.spec();
            FontRenderer font = context.batcher.getFont();

            this.area.render(context.batcher, BBSSettings.deepSurface() | Colors.A100);
            context.batcher.icon(Icons.GLOBE, Colors.LIGHTEST_GRAY, this.area.x + UIConstants.SCROLL_PADDING, this.area.my(), 0F, 0.5F);

            int x = this.area.x + UIConstants.SCROLL_PADDING + 16 + UIConstants.SCROLL_PADDING;
            int right = UIModelDownloadOverlayPanel.this.changeLanguage.isVisible()
                ? UIModelDownloadOverlayPanel.this.changeLanguage.area.x - UIConstants.SCROLL_PADDING
                : this.area.ex() - UIConstants.SCROLL_PADDING;
            String name = language == null ? "?" : language.name();
            String details = spec.name() + " · " + LipSyncKeys.size(spec.megabytes()).get() + " · faster-whisper";
            int top = this.area.my() - font.getHeight() - 1;

            context.batcher.text(font.limitToWidth(name, right - x), x, top, Colors.WHITE);
            context.batcher.text(font.limitToWidth(details, right - x), x, this.area.my() + 1, Colors.GRAY);

            super.render(context);
        }
    }


    /**
     * Download progress bar showing MB received/total and live MB/s speed.
     */
    private class Progress extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            int x = this.area.x;
            int w = this.area.w;
            int y = this.area.y;
            boolean installing = WhisperRecognizer.installState() == WhisperRecognizer.InstallState.INSTALLING;

            if (installing)
            {
                float pulse = (float) ((System.currentTimeMillis() % 1800L) / 1800D);
                int barW = Math.max(24, w / 3);
                int startX = x + (int) ((w - barW) * pulse);

                context.batcher.box(x, y, x + w, y + 4, BBSSettings.deepSurface() | Colors.A100);
                context.batcher.box(startX, y, startX + barW, y + 4, BBSSettings.primaryColor(Colors.A100));
                super.render(context);

                return;
            }

            boolean verifying = ModelStore.state() == ModelStore.State.VERIFYING;
            long received = ModelStore.received();
            long total = ModelStore.total();
            float fraction = verifying ? 1F : (total > 0L ? Math.min(1F, received / (float) total) : 0F);

            context.batcher.box(x, y, x + w, y + 4, BBSSettings.deepSurface() | Colors.A100);
            context.batcher.box(x, y, x + w * fraction, y + 4, BBSSettings.primaryColor(Colors.A100));

            if (!verifying)
            {
                FontRenderer font = context.batcher.getFont();
                String left = total > 0L
                    ? LipSyncKeys.MODEL_PROGRESS.format(megabytes(received), megabytes(total)).get()
                    : LipSyncKeys.MODEL_PROGRESS_UNKNOWN.format(megabytes(received)).get();
                String right = ModelStore.speed() > 0L ? LipSyncKeys.MODEL_SPEED.format(megabytes(ModelStore.speed())).get() : "";

                context.batcher.text(left, x, y + 9, Colors.GRAY);
                context.batcher.text(right, x + w - font.getWidth(right), y + 9, Colors.GRAY);
            }

            super.render(context);
        }
    }
}
