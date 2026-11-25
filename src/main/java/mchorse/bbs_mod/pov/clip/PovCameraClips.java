package mchorse.bbs_mod.pov.clip;

import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.List;

/**
 * Precedence, replay resolution, and legacy migration utilities for {@link PovClip}.
 */
public class PovCameraClips
{
    /**
     * Returns whether {@code clip} overwrites the camera pose rather than modifying an underlying pose.
     */
    public static boolean isOverwriteCameraClip(Clip clip)
    {
        if (clip instanceof IdleClip)
        {
            return true;
        }

        if (clip instanceof PathClip path)
        {
            return path.size() > 0 && path.duration.get() > 0;
        }

        if (clip instanceof KeyframeClip kf)
        {
            return !kf.additive.get()
                && (!kf.x.isEmpty() || !kf.y.isEmpty() || !kf.z.isEmpty() || !kf.yaw.isEmpty() || !kf.pitch.isEmpty());
        }

        return false;
    }


    /**
     * Returns whether {@code camera} contains any {@link PovClip}.
     */
    public static boolean hasPovClip(Clips camera)
    {
        if (camera == null)
        {
            return false;
        }

        for (Clip clip : camera.get())
        {
            if (clip instanceof PovClip)
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Returns the highest-layer enabled {@link PovClip} active at {@code ticks},
     * or {@code null} if none is active or a higher-layer overwrite camera clip overrides it.
     */
    public static PovClip getActivePovClip(Clips camera, int ticks)
    {
        if (camera == null)
        {
            return null;
        }

        Clip best = null;
        int bestLayer = Integer.MIN_VALUE;

        for (Clip clip : camera.get())
        {
            if ((clip instanceof PovClip || isOverwriteCameraClip(clip)) && clip.enabled.get() && clip.isInside(ticks))
            {
                int layer = clip.layer.get();

                if (best == null || layer >= bestLayer)
                {
                    best = clip;
                    bestLayer = layer;
                }
            }
        }

        return best instanceof PovClip pov ? pov : null;
    }


    /**
     * Returns whether {@code clip} is the highest-layer enabled {@link PovClip} at {@code ticks},
     * ignoring non-POV overwrite clips so enveloped or partial cutaways still blend from the POV pose.
     */
    public static boolean isHighestPovClip(Clips camera, PovClip clip, int ticks)
    {
        if (camera == null || clip == null)
        {
            return false;
        }

        PovClip best = null;
        int bestLayer = Integer.MIN_VALUE;

        for (Clip candidate : camera.get())
        {
            if (candidate instanceof PovClip pov && pov.enabled.get() && pov.isInside(ticks))
            {
                int layer = pov.layer.get();

                if (best == null || layer >= bestLayer)
                {
                    best = pov;
                    bestLayer = layer;
                }
            }
        }

        return clip == best;
    }


    /**
     * Returns whether {@code clip} is the winning top-layer active {@link PovClip} at {@code ticks}.
     */
    public static boolean isTopPovClip(Clips camera, PovClip clip, int ticks)
    {
        return clip != null && clip == getActivePovClip(camera, ticks);
    }


    /**
     * Resolves an explicit replay index or {@code -1} when unset/out of bounds (no auto-selection).
     */
    public static int resolveReplayIndex(int selector, int replayCount)
    {
        return selector >= 0 && selector < replayCount ? selector : -1;
    }


    /**
     * Resolves the target {@link Replay} explicitly selected by {@link PovClip#selector},
     * returning {@code null} when unset or out of range (no automatic replay selection).
     */
    public static Replay resolveReplay(Film film, PovClip clip)
    {
        if (film == null || clip == null)
        {
            return null;
        }

        List<Replay> list = film.replays.getList();
        int index = resolveReplayIndex(clip.selector.get(), list.size());

        return index >= 0 ? list.get(index) : null;
    }


    /**
     * Returns whether any replay actor should be hidden by the active POV clip at {@code ticks}.
     */
    public static boolean shouldHideReplay(Film film, Replay replay, int ticks)
    {
        if (film == null || replay == null)
        {
            return false;
        }

        List<Replay> list = film.replays.getList();
        int hiddenIndex = getHiddenReplayIndex(film.camera, list.size(), ticks);

        return hiddenIndex >= 0 && list.get(hiddenIndex) == replay;
    }


    /**
     * Returns the replay index hidden by the active POV clip at {@code ticks}, or {@code -1} if none.
     */
    public static int getHiddenReplayIndex(Clips camera, int replayCount, int ticks)
    {
        PovClip active = getActivePovClip(camera, ticks);

        if (active == null)
        {
            return -1;
        }

        float rel = ticks - active.tick.get();

        if (!active.isHeadLookActive(rel) || active.getEffectivePerspective(rel) != 0)
        {
            return -1;
        }

        return resolveReplayIndex(active.selector.get(), replayCount);
    }


    /**
     * Migrates legacy {@code replay.fp} / {@code bbs_pov_enabled} flags into one full-duration
     * {@link PovClip} when opening a film that has no POV camera clips.
     */
    public static boolean ensureLegacyClip(Film film)
    {
        if (film == null)
        {
            return false;
        }

        List<Replay> replays = film.replays.getList();
        int legacyIndex = -1;

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);

            if (replay.fp.get() || replay.povEnabled.get())
            {
                if (legacyIndex < 0)
                {
                    legacyIndex = i;
                }

                replay.povEnabled.set(false);
            }
        }

        if (legacyIndex < 0)
        {
            return false;
        }

        int duration = Math.max(1, film.calculateDuration());

        return createLegacyClip(film.camera, legacyIndex, duration) != null;
    }


    /**
     * Creates and adds a migrated full-duration {@link PovClip} when {@code camera} has none.
     */
    public static PovClip createLegacyClip(Clips camera, int selectorIndex, int duration)
    {
        if (camera == null)
        {
            return null;
        }

        for (Clip clip : camera.get())
        {
            if (clip instanceof PovClip)
            {
                return null;
            }
        }

        PovClip povClip = new PovClip();

        povClip.tick.set(0);
        povClip.duration.set(Math.max(1, duration));
        povClip.layer.set(camera.getTopLayer() + 1);
        povClip.selector.set(selectorIndex);

        camera.addClip(povClip);

        return povClip;
    }
}
