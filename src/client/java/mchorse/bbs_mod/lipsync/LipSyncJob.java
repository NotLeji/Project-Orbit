package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.audio.AudioExtractor;
import mchorse.bbs_mod.lipsync.bake.KeyframeBaker;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.model.Word;
import mchorse.bbs_mod.lipsync.phonemes.LetterMap;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Background lip-sync generation job: extract audio -> Whisper transcribe -> resolve letter table -> bake keyframes.
 */
public class LipSyncJob
{
    private static final long LINGER = 4000L;

    private static volatile LipSyncJob current;
    private static volatile LipSyncJob latest;

    public final KeyframeChannel channel;
    public final int clipTick;
    public final int clipDuration;

    private final Character replay;
    private final Link audio;
    private final int offset;
    private final MouthRig rig;
    private final String languageCode;
    private final String modelName;
    private final Runnable onBaked;
    private final Consumer<IKey> onError;

    private volatile Stage stage = Stage.LOADING;
    private volatile int progress;
    private volatile boolean cancelled;
    private volatile long finishedAt;
    private volatile int written;
    private volatile String detectedLanguage = "";
    private volatile String errorMessage = "";


    /**
     * Returns the running job or a recently finished job during its linger window.
     */
    public static synchronized LipSyncJob current()
    {
        LipSyncJob job = current;

        if (job != null && job.isFinished() && System.currentTimeMillis() - job.finishedAt > LINGER)
        {
            current = null;

            return null;
        }

        return job;
    }


    /**
     * Returns the most recently started job even after the timeline linger window expires.
     */
    public static LipSyncJob latest()
    {
        return latest;
    }


    public static synchronized boolean isBusy()
    {
        LipSyncJob job = current();

        return job != null && !job.isFinished();
    }


    private static void log(List<Word> words, List<VisemeTimeline.Segment> segments, String detected)
    {
        try
        {
            StringBuilder heard = new StringBuilder();
            StringBuilder shapes = new StringBuilder();

            for (Word word : words)
            {
                heard.append(String.format(Locale.ROOT, "%.2f-%.2f:%s ", word.start(), word.end(), word.text()));
            }

            for (VisemeTimeline.Segment segment : segments)
            {
                shapes.append(String.format(Locale.ROOT, "%.2f-%.2f:%s ", segment.start(), segment.end(), segment.viseme().id));
            }

            System.out.println("[lipsync] lang=" + detected + " words: " + heard);
            System.out.println("[lipsync] shapes: " + shapes);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }


    public LipSyncJob(
        Character replay,
        KeyframeChannel channel,
        MouthRig rig,
        String languageCode,
        String modelName,
        Link audio,
        int offset,
        int clipTick,
        int clipDuration,
        Runnable onBaked,
        Consumer<IKey> onError
    )
    {
        this.replay = replay;
        this.channel = channel;
        this.rig = rig;
        this.languageCode = languageCode;
        this.modelName = modelName;
        this.audio = audio;
        this.offset = offset;
        this.clipTick = clipTick;
        this.clipDuration = clipDuration;
        this.onBaked = onBaked;
        this.onError = onError;
    }


    public Stage stage()
    {
        return this.stage;
    }


    public int progress()
    {
        return this.progress;
    }


    public int written()
    {
        return this.written;
    }


    public String detectedLanguage()
    {
        return this.detectedLanguage;
    }


    public String errorMessage()
    {
        return this.errorMessage;
    }


    public boolean isFinished()
    {
        return this.stage.ordinal() >= Stage.DONE.ordinal();
    }


    public void cancel()
    {
        this.cancelled = true;
    }


    public boolean start()
    {
        synchronized (LipSyncJob.class)
        {
            if (isBusy())
            {
                return false;
            }

            current = this;
            latest = this;
        }

        Thread thread = new Thread(this::run, "BBS-LipSync");

        thread.setDaemon(true);
        thread.start();

        return true;
    }


    @SuppressWarnings("unchecked")
    private void run()
    {
        try
        {
            float[] samples = AudioExtractor.extract(this.audio, this.offset, this.clipDuration);

            if (this.cancelled)
            {
                this.finish(Stage.CANCELLED);

                return;
            }

            this.stage = Stage.RECOGNIZING;

            WhisperRecognizer.Result result = WhisperRecognizer.recognize(
                samples,
                this.languageCode,
                this.modelName,
                (p) -> this.progress = p,
                () -> this.cancelled
            );

            if (result == null || this.cancelled)
            {
                this.finish(Stage.CANCELLED);

                return;
            }

            this.detectedLanguage = result.language();
            this.stage = Stage.BAKING;

            LetterMap letters;

            try
            {
                letters = Languages.resolveLetterMap(this.languageCode, result.language(), result.words());
            }
            catch (IOException e)
            {
                throw new LipSyncException(LipSyncKeys.ERROR_LETTERS.format(this.languageCode), e);
            }
            List<VisemeTimeline.Segment> segments = VisemeTimeline.segments(
                result.words(),
                letters,
                LipSyncSettings.minHold(),
                LipSyncSettings.minPause(),
                LipSyncSettings.closeDelay()
            );

            log(result.words(), segments, result.language());

            if (!VisemeTimeline.hasSpeech(segments))
            {
                this.finish(Stage.NO_SPEECH);

                return;
            }

            boolean stepped = !this.rig.isSmooth() || LipSyncSettings.keyframeCurve() == LipSyncSettings.CURVE_CONSTANT;
            List<VisemeTimeline.Key> keys = stepped
                ? VisemeTimeline.steps(segments, this.clipTick, this.clipDuration, LipSyncSettings.anticipation())
                : VisemeTimeline.keys(segments, this.clipTick, this.clipDuration, LipSyncSettings.anticipation());

            MinecraftClient.getInstance().execute(() ->
            {
                if (this.cancelled)
                {
                    this.finish(Stage.CANCELLED);

                    return;
                }

                try
                {
                    this.written = KeyframeBaker.bake(this.replay, this.channel, this.rig, keys, this.clipTick, this.clipDuration);

                    if (this.onBaked != null)
                    {
                        this.onBaked.run();
                    }

                    this.finish(Stage.DONE);
                }
                catch (Exception e)
                {
                    this.fail(LipSyncKeys.ERROR_GENERIC.format(String.valueOf(e)), e);
                }
            });
        }
        catch (LipSyncException e)
        {
            this.fail(e.message, e.getCause());
        }
        catch (Throwable e)
        {
            this.fail(LipSyncKeys.ERROR_GENERIC.format(String.valueOf(e)), e);
        }
    }


    private void finish(Stage stage)
    {
        this.stage = stage;
        this.finishedAt = System.currentTimeMillis();
    }


    private void fail(IKey message, Throwable cause)
    {
        if (cause != null)
        {
            cause.printStackTrace();
        }

        this.errorMessage = message == null ? "" : message.get();
        this.finish(Stage.FAILED);

        if (this.onError != null)
        {
            MinecraftClient.getInstance().execute(() -> this.onError.accept(message));
        }
    }


    public enum Stage
    {
        LOADING,
        RECOGNIZING,
        BAKING,
        DONE,
        NO_SPEECH,
        CANCELLED,
        FAILED
    }
}
