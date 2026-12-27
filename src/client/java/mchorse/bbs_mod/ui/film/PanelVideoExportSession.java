package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.audio.AudioRenderer;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.VideoExportSession;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clips;
import org.joml.Vector2i;

import java.io.File;
import java.util.List;

/**
 * Video export of the film panel's preview texture. Renders the audio track,
 * restarts the film to the (loop-aware) start, pauses/resumes the editor around
 * the warm-up, and drives the {@link UIProjectRecorder} overlay.
 */
public class PanelVideoExportSession extends VideoExportSession
{
    private final UIProjectRecorder ui;
    private final UIProjectPanel editor;

    private int duration;
    private int end;
    private boolean fromCursor;
    private boolean restorePaused;

    public static Vector2i resolveRange(int duration, boolean fromCursor, int cursor, boolean looping, int loopMin, int loopMax)
    {
        int clampedDuration = Math.max(0, duration);
        boolean hasLoop = looping && loopMin != loopMax;
        int rangeMin = Math.max(0, Math.min(loopMin, loopMax));
        int rangeMax = Math.max(loopMin, loopMax);

        if (fromCursor)
        {
            int start = Math.max(0, cursor);
            int end = hasLoop && start < rangeMax ? rangeMax : clampedDuration;

            return new Vector2i(start, end);
        }

        int start = looping ? rangeMin : 0;
        int end = hasLoop ? rangeMax : clampedDuration;

        return new Vector2i(start, end);
    }


    public PanelVideoExportSession(UIProjectRecorder ui, UIProjectPanel editor)
    {
        this.ui = ui;
        this.editor = editor;
    }

    public boolean start(int duration, int textureId, int width, int height)
    {
        return this.start(duration, textureId, width, height, false);
    }

    public boolean start(int duration, int textureId, int width, int height, boolean fromCursor)
    {
        this.duration = duration;
        this.fromCursor = fromCursor;

        long delayMs = (long) (Math.max(0F, BBSSettings.videoDelay.get()) * 1000F);

        return this.begin(textureId, width, height, delayMs);
    }

    @Override
    protected boolean prepare()
    {
        int min = this.editor.cameraEditor.clips.loopMin;
        int max = this.editor.cameraEditor.clips.loopMax;
        boolean looping = BBSSettings.editorLoop.get();
        Vector2i range = resolveRange(this.duration, this.fromCursor, this.editor.getCursor(), looping, min, max);

        if (range.x >= range.y)
        {
            this.editor.restorePreviewSize();

            return false;
        }

        try
        {
            if (BBSSettings.videoExportAudio.get())
            {
                Clips camera = this.editor.getData().camera;
                List<AudioClip> audioClips = camera.getClips(AudioClip.class);

                String name = StringUtils.createTimestampFilename() + ".wav";
                File file = new File(BBSRendering.getVideoFolder(), name);
                int cameraDuration = camera.calculateDuration();
                boolean trimAudio = range.x > 0 || range.y < cameraDuration;
                float audioFrom = trimAudio ? TimeUtils.toSeconds(range.x) : 0F;
                float audioTo = trimAudio ? TimeUtils.toSeconds(range.y) : 0F;

                if (AudioRenderer.renderAudio(file, audioClips, cameraDuration, 48000, audioFrom, audioTo))
                {
                    this.audioFile = file;
                }
            }
        }
        catch (Exception e)
        {
            this.editor.restorePreviewSize();
            UIOverlay.addOverlay(this.editor.getContext(), new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, IKey.constant(e.getMessage())));

            return false;
        }

        this.restorePaused = this.editor.getController().isPaused();
        this.end = range.y;

        this.editor.setCursor(range.x);
        this.editor.notifyServer(ActionState.RESTART);

        if (this.ui.resetReplays)
        {
            this.editor.getController().createEntities();
        }

        this.ui.attachOverlay();

        return true;
    }

    @Override
    protected String getMovieName()
    {
        return this.resolveFilmMovieName(this.editor.getData(), "");
    }

    @Override
    protected void onWarmupStarted()
    {
        this.editor.getController().setPaused(true);
    }

    @Override
    protected void onRecordingStarted()
    {
        this.editor.getController().setPaused(false);
        this.editor.togglePlayback();
    }

    @Override
    protected boolean isFinished()
    {
        return !this.editor.isRunning() || this.editor.getCursor() >= this.end;
    }

    @Override
    protected void teardown(boolean cancelled)
    {
        this.editor.getController().setPaused(this.restorePaused);
        this.editor.restorePreviewSize();

        if (this.editor.isRunning())
        {
            this.editor.togglePlayback();
        }

        this.ui.detachOverlay();
    }
}
