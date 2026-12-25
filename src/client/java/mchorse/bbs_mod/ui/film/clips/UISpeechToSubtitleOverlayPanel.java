package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.LipSyncController;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.audio.AudioExtractor;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.ui.LanguagePicker;
import mchorse.bbs_mod.lipsync.ui.UIModelDownloadOverlayPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Overlay panel that transcribes an {@link AudioClip} via {@link WhisperRecognizer}
 * and inserts timed {@link SubtitleClip}s onto the film timeline.
 */
public class UISpeechToSubtitleOverlayPanel extends UIOverlayPanel
{
    private final UIProjectPanel panel;
    private final Project film;
    private final AudioClip audioClip;
    private final SubtitleClip template;

    private UIButton languageButton;
    private UITrackpad maxWords;
    private UITrackpad maxPause;
    private UITrackpad targetLayer;
    private UILabel statusLabel;
    private UIButton generateButton;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile int progressPercent;
    private volatile String statusText = "";


    public UISpeechToSubtitleOverlayPanel(UIProjectPanel panel, AudioClip audioClip, SubtitleClip template)
    {
        super(UIKeys.CAMERA_PANELS_SUBTITLE_STT_TITLE);

        this.panel = panel;
        this.film = panel.getData();
        this.audioClip = audioClip;
        this.template = template;

        this.languageButton = new UIButton(this.currentLanguageLabel(), (b) ->
        {
            if (this.running.get())
            {
                return;
            }

            LanguagePicker.open(this.getContext(), (lang) -> this.languageButton.label = IKey.raw(lang.label()));
        });

        this.maxWords = new UITrackpad();
        this.maxWords.limit(1, 20, true).setValue(5);
        this.maxWords.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STT_MAX_WORDS, Direction.BOTTOM);

        this.maxPause = new UITrackpad();
        this.maxPause.limit(0.1F, 5F).values(0.05F, 0.1F, 0.5F).setValue(0.6F);
        this.maxPause.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STT_MAX_PAUSE, Direction.BOTTOM);

        int defaultLayer = Math.max(0, this.film.camera.getTopLayer() + 1);

        this.targetLayer = new UITrackpad();
        this.targetLayer.limit(0, 64, true).setValue(defaultLayer);
        this.targetLayer.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STT_LAYER, Direction.BOTTOM);

        this.statusLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.generateButton = new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_STT_GENERATE, (b) -> this.onGeneratePressed());

        this.content.add(UI.column(6, 10,
            UI.label(UIKeys.CAMERA_PANELS_SUBTITLE_STT_LANGUAGE),
            this.languageButton,
            UI.label(UIKeys.CAMERA_PANELS_SUBTITLE_STT_MAX_WORDS),
            this.maxWords,
            UI.label(UIKeys.CAMERA_PANELS_SUBTITLE_STT_MAX_PAUSE),
            this.maxPause,
            UI.label(UIKeys.CAMERA_PANELS_SUBTITLE_STT_LAYER),
            this.targetLayer,
            this.statusLabel,
            this.generateButton
        ).relative(this.content).w(1F).h(1F));
    }


    private IKey currentLanguageLabel()
    {
        Language current = Languages.current();

        return IKey.raw(current != null ? current.label() : "Auto");
    }


    private void onGeneratePressed()
    {
        if (this.running.get())
        {
            this.cancelled.set(true);
            this.statusText = "Cancelling...";

            return;
        }

        Link audioLink = this.audioClip.audio.get();

        if (audioLink == null)
        {
            LipSyncController.message(this.getContext(), LipSyncKeys.NO_AUDIO_TITLE, LipSyncKeys.NO_AUDIO_MESSAGE);

            return;
        }

        this.running.set(true);
        this.cancelled.set(false);
        this.progressPercent = 0;
        this.statusText = "Checking Whisper runtime...";
        this.generateButton.label = UIKeys.CAMERA_PANELS_SUBTITLE_STT_CANCEL;

        Thread preflight = new Thread(() ->
        {
            ModelStore.Spec spec = ModelStore.spec(LipSyncSettings.modelSize());
            boolean downloaded = ModelStore.isDownloaded(spec);
            boolean available = WhisperRecognizer.isAvailable();

            MinecraftClient.getInstance().execute(() ->
            {
                if (this.cancelled.get() || this.panel.getData() != this.film)
                {
                    this.resetRunningState("");

                    return;
                }

                if (downloaded && available)
                {
                    this.startTranscription(audioLink);
                }
                else
                {
                    this.resetRunningState("");
                    Language language = Languages.current();

                    ModelStore.onceReady(() ->
                    {
                        if (this.panel.getData() == this.film)
                        {
                            this.running.set(true);
                            this.cancelled.set(false);
                            this.generateButton.label = UIKeys.CAMERA_PANELS_SUBTITLE_STT_CANCEL;
                            this.startTranscription(audioLink);
                        }
                    });
                    UIOverlay.addOverlay(this.getContext(), new UIModelDownloadOverlayPanel(language, false));
                }
            });
        }, "BBS-STT-Preflight");

        preflight.setDaemon(true);
        preflight.start();
    }


    private void startTranscription(Link audioLink)
    {
        int offsetTicks = this.audioClip.offset.get();
        int startTick = this.audioClip.tick.get();
        int durationTicks = this.audioClip.duration.get();
        int wordsLimit = Math.max(1, (int) this.maxWords.getValue());
        float pauseLimit = Math.max(0.05F, (float) this.maxPause.getValue());
        int layer = Math.max(0, (int) this.targetLayer.getValue());
        String language = LipSyncSettings.language();
        String modelName = WhisperRecognizer.modelName(LipSyncSettings.modelSize());

        this.statusText = "Transcribing audio... 0%";

        Thread worker = new Thread(() ->
        {
            try
            {
                float[] samples = AudioExtractor.extract(audioLink, offsetTicks, durationTicks);

                if (this.cancelled.get())
                {
                    MinecraftClient.getInstance().execute(() -> this.resetRunningState("Cancelled"));

                    return;
                }

                WhisperRecognizer.Result result = WhisperRecognizer.recognize(
                    samples,
                    language,
                    modelName,
                    (pct) ->
                    {
                        this.progressPercent = pct;
                        this.statusText = "Transcribing audio... " + pct + "%";
                    },
                    this.cancelled::get
                );

                if (result == null || this.cancelled.get())
                {
                    MinecraftClient.getInstance().execute(() -> this.resetRunningState("Cancelled"));

                    return;
                }

                List<SubtitleSpeechGrouper.Cue> cues = SubtitleSpeechGrouper.group(result.words(), startTick, wordsLimit, pauseLimit);

                MinecraftClient.getInstance().execute(() -> this.applyCues(cues, layer, result.language()));
            }
            catch (Exception e)
            {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();

                MinecraftClient.getInstance().execute(() ->
                {
                    this.resetRunningState("Error: " + message);
                    LipSyncController.message(this.getContext(), LipSyncKeys.ERROR_TITLE, IKey.raw(message));
                });
            }
        }, "BBS-STT-Worker");

        worker.setDaemon(true);
        worker.start();
    }


    private void applyCues(List<SubtitleSpeechGrouper.Cue> cues, int layer, String detectedLanguage)
    {
        if (this.panel.getData() != this.film)
        {
            this.resetRunningState("");

            return;
        }

        if (cues.isEmpty())
        {
            this.resetRunningState("No speech detected in audio clip.");

            return;
        }

        this.film.camera.preNotify();

        for (SubtitleSpeechGrouper.Cue cue : cues)
        {
            SubtitleClip created = SubtitleSpeechGrouper.createSubtitleClip(cue, layer, this.template);

            this.film.camera.addClip(created);
        }

        this.film.camera.postNotify();

        if (this.panel.getUndoHandler() != null)
        {
            this.panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
        }

        String langSuffix = (detectedLanguage != null && !detectedLanguage.isEmpty()) ? " (" + detectedLanguage + ")" : "";

        this.resetRunningState("Generated " + cues.size() + " subtitle clips" + langSuffix);
        this.close();
    }


    private void resetRunningState(String message)
    {
        this.running.set(false);
        this.cancelled.set(false);
        this.progressPercent = 0;
        this.statusText = message;
        this.generateButton.label = UIKeys.CAMERA_PANELS_SUBTITLE_STT_GENERATE;
    }


    @Override
    public void onClose()
    {
        this.cancelled.set(true);
        super.onClose();
    }


    @Override
    public void render(UIContext context)
    {
        this.statusLabel.label = IKey.raw(this.statusText);

        super.render(context);
    }
}
