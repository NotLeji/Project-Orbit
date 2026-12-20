package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.SoundManager;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public class AudioClientClip extends AudioClip
{
    private static final Map<ClipContext, Set<Object>> ACTIVE_OWNERS = new WeakHashMap<>();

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

    /**
     * Collect owners that were active in the previous frame but are absent now,
     * removing them from {@code previousOwners}.
     */
    public static List<Object> collectStaleOwners(Set<Object> previousOwners, Set<Object> currentOwners)
    {
        List<Object> stale = new ArrayList<>();
        Iterator<Object> it = previousOwners.iterator();

        while (it.hasNext())
        {
            Object owner = it.next();

            if (!currentOwners.contains(owner))
            {
                stale.add(owner);
                it.remove();
            }
        }

        return stale;
    }

    public static void manageSounds(ClipContext context)
    {
        SoundManager sounds = BBSModClient.getSounds();
        Map<Object, Playback> playback = getPlayback(context);
        Set<Object> previousOwners = ACTIVE_OWNERS.computeIfAbsent(context, (k) -> Collections.newSetFromMap(new IdentityHashMap<>()));
        List<Object> staleOwners = collectStaleOwners(previousOwners, playback.keySet());

        for (Object staleOwner : staleOwners)
        {
            sounds.stopOwned(staleOwner);
        }

        boolean muted = BBSSettings.videoMuteAudioWhileRender.get()
            && BBSModClient.getVideoRecorder().isRecording();

        for (Map.Entry<Object, Playback> entry : playback.entrySet())
        {
            Object owner = entry.getKey();

            previousOwners.add(owner);
            manageClipSound(sounds, context, owner, entry.getValue(), muted);
        }
    }

    private static void manageClipSound(SoundManager sounds, ClipContext context, Object owner, Playback state, boolean muted)
    {
        float tickTime = state.seconds;

        if (tickTime < 0)
        {
            SoundPlayer existing = sounds.getOwned(owner);

            if (existing != null && existing.isPlaying())
            {
                existing.pause();
            }

            return;
        }

        if (!context.playing)
        {
            SoundPlayer existing = sounds.getOwned(owner);

            if (existing == null)
            {
                return;
            }

            if (!existing.getBuffer().getId().equals(state.link))
            {
                sounds.stopOwned(owner);

                return;
            }

            existing.setVolume(muted ? 0F : state.gain);

            if (existing.isPlaying())
            {
                existing.pause();
            }

            if (tickTime < existing.getBuffer().getDuration() && Math.abs(tickTime - existing.getPlaybackPosition()) > 0.05F)
            {
                existing.setPlaybackPosition(tickTime);
            }

            return;
        }

        SoundPlayer player = sounds.playUnique(owner, state.link);

        if (player == null)
        {
            return;
        }

        player.setVolume(muted ? 0F : state.gain);

        if (tickTime >= player.getBuffer().getDuration())
        {
            if (player.isPlaying())
            {
                player.pause();
            }

            return;
        }

        float time = player.getPlaybackPosition();
        float diff = Math.abs(tickTime - time);

        /* Seek before starting playback to avoid stale-offset bursts on rapid play/pause. */
        if (diff > 0.05F)
        {
            player.setPlaybackPosition(tickTime);
        }

        if (!player.isPlaying())
        {
            player.play();
        }
    }

    /**
     * Stop an owner's sound and forget it from this context's active set.
     */
    public static void stopAudio(ClipContext context, Object owner)
    {
        Set<Object> previousOwners = ACTIVE_OWNERS.get(context);

        if (previousOwners != null)
        {
            previousOwners.remove(owner);
        }

        BBSModClient.getSounds().stopOwned(owner);
    }

    @Override
    public boolean isGlobal()
    {
        return true;
    }

    @Override
    public void shutdown(ClipContext context)
    {
        stopAudio(context, this);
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

        if (link != null)
        {
            float tickTime = (context.relativeTick + context.transition) / 20F;
            Map<Object, Playback> playback = getPlayback(context);

            if (context.relativeTick >= clip.duration.get() || tickTime < 0)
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