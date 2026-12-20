package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import org.lwjgl.openal.AL10;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class AudioClientClip extends AudioClip
{
    static final class Playback
    {
        final Link link;
        final float seconds;
        final float gain;

        Playback(Link link, float seconds, float gain)
        {
            this.link = link;
            this.seconds = seconds;
            this.gain = gain;
        }
    }

    public AudioClientClip()
    {
        super();
    }

    /** Keyed by the CLIP, so two clips of the same file each keep their own playback. */
    public static Map<Object, Playback> getPlayback(ClipContext context)
    {
        return context.clipData.get("audio", ConcurrentHashMap::new);
    }

    public static void manageSounds(ClipContext context)
    {
        Map<Object, Playback> playback = getPlayback(context);
        boolean muteFilmAudioDuringVideoCapture = BBSSettings.videoMuteAudioWhileRender.get()
            && BBSModClient.getVideoRecorder().isRecording();

        if (context instanceof CameraClipContext cameraContext)
        {
            Set<Object> previousOwners = cameraContext.getActiveAudioOwners();
            Set<Object> nextOwners = Collections.newSetFromMap(new IdentityHashMap<>());

            for (Map.Entry<Object, Playback> entry : playback.entrySet())
            {
                Playback state = entry.getValue();

                if (state.link != null && state.seconds >= 0F)
                {
                    nextOwners.add(entry.getKey());
                }
            }

            /* Stop sources whose clip was deleted, undone, replaced, or dropped from an empty timeline */
            for (Object previous : previousOwners)
            {
                if (!nextOwners.contains(previous))
                {
                    BBSModClient.getSounds().stopOwned(previous);
                }
            }

            previousOwners.clear();
            previousOwners.addAll(nextOwners);
        }

        for (Map.Entry<Object, Playback> entry : playback.entrySet())
        {
            Object owner = entry.getKey();
            Playback state = entry.getValue();
            float tickTime = state.seconds;

            if (tickTime < 0F || state.link == null)
            {
                /* Release inactive clips' OpenAL sources instead of hoarding one per clip in the film */
                BBSModClient.getSounds().stopOwned(owner);

                continue;
            }

            if (!context.playing)
            {
                SoundPlayer existing = BBSModClient.getSounds().getOwned(owner);

                if (existing != null)
                {
                    if (existing.isPlaying())
                    {
                        existing.pause();
                    }

                    existing.refresh();
                }

                continue;
            }

            SoundPlayer player = BBSModClient.getSounds().acquireOwned(owner, state.link);

            if (player == null)
            {
                continue;
            }

            float duration = player.getBuffer().getDuration();

            if (tickTime >= duration)
            {
                BBSModClient.getSounds().stopOwned(owner);

                continue;
            }

            player.setVolume(muteFilmAudioDuringVideoCapture ? 0F : state.gain);

            if (!player.isPlaying())
            {
                /* Avoid re-triggering the tail if OpenAL naturally finished just ahead of the tick clock */
                if (player.getSourceState() == AL10.AL_STOPPED && duration - tickTime <= 0.05F)
                {
                    continue;
                }

                /* Seek before play() so OpenAL never resumes near EOF and immediately stops */
                player.setPlaybackPosition(tickTime);
                player.play();
            }
            else
            {
                float time = player.getPlaybackPosition();
                float diff = Math.abs(tickTime - time);

                if (diff > 0.05F)
                {
                    player.setPlaybackPosition(tickTime);
                }
            }
        }
    }

    public static void pauseSounds(ClipContext context)
    {
        if (context == null)
        {
            return;
        }

        Set<Object> owners = Collections.newSetFromMap(new IdentityHashMap<>());

        owners.addAll(getPlayback(context).keySet());

        if (context instanceof CameraClipContext cameraContext)
        {
            owners.addAll(cameraContext.getActiveAudioOwners());
        }

        if (context.clips != null)
        {
            for (Clip clip : context.clips.get())
            {
                if (clip instanceof AudioClip)
                {
                    owners.add(clip);
                }
            }
        }

        for (Object owner : owners)
        {
            SoundPlayer existing = BBSModClient.getSounds().getOwned(owner);

            if (existing != null)
            {
                if (existing.isPlaying())
                {
                    existing.pause();
                }

                existing.refresh();
            }
        }
    }

    @Override
    protected void onDisabled(ClipContext context)
    {
        BBSModClient.getSounds().stopOwned(this);

        if (context instanceof CameraClipContext cameraContext)
        {
            cameraContext.getActiveAudioOwners().remove(this);
        }
    }

    @Override
    public boolean isGlobal()
    {
        return true;
    }

    @Override
    public void shutdown(ClipContext context)
    {
        BBSModClient.getSounds().stopOwned(this);

        if (context instanceof CameraClipContext cameraContext)
        {
            cameraContext.getActiveAudioOwners().remove(this);
        }
    }

    /**
     * Schedule the clip's audio file for this frame. Shared between the audio clip itself
     * and the video clip, whose audio track goes through the same playback machinery.
     */
    public static void scheduleAudio(ClipContext context, AudioClip clip, float gain)
    {
        scheduleAudio(context, clip, gain, 0F);
    }

    /**
     * @param loopSeconds when positive, the playback position wraps around this
     *                    period (the video clip loops its audio with its picture)
     */
    public static void scheduleAudio(ClipContext context, AudioClip clip, float gain, float loopSeconds)
    {
        Link link = clip.audio.get();
        Map<Object, Playback> playback = getPlayback(context);

        if (link == null)
        {
            playback.put(clip, new Playback(null, -1F, 0F));

            return;
        }

        float tickTime = (context.relativeTick + context.transition) / 20F;

        if (context.relativeTick >= clip.duration.get() || tickTime < 0F)
        {
            playback.putIfAbsent(clip, new Playback(link, -1F, gain));
        }
        else
        {
            float position = TimeUtils.toSeconds(clip.offset.get()) + tickTime;

            if (loopSeconds > 0F)
            {
                position = position % loopSeconds;

                if (position < 0F)
                {
                    position += loopSeconds;
                }
            }

            playback.put(clip, new Playback(link, position, gain));
        }
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        scheduleAudio(context, this, this.volume.get());
    }

    @Override
    protected Clip create()
    {
        return new AudioClientClip();
    }
}