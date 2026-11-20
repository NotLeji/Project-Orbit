package mchorse.bbs_mod.pov.clip;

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
     * Returns the highest-layer enabled {@link PovClip} active at {@code ticks}, or {@code null}.
     */
    public static PovClip getActivePovClip(Clips camera, int ticks)
    {
        if (camera == null)
        {
            return null;
        }

        PovClip best = null;
        int bestLayer = Integer.MIN_VALUE;

        for (Clip clip : camera.get())
        {
            if (clip instanceof PovClip pov && pov.enabled.get() && pov.isInside(ticks))
            {
                int layer = pov.layer.get();

                if (best == null || layer >= bestLayer)
                {
                    best = pov;
                    bestLayer = layer;
                }
            }
        }

        return best;
    }


    /**
     * Returns whether {@code clip} is the winning top-layer active {@link PovClip} at {@code ticks}.
     */
    public static boolean isTopPovClip(Clips camera, PovClip clip, int ticks)
    {
        return clip != null && clip == getActivePovClip(camera, ticks);
    }


    /**
     * Resolves the target {@link Replay} referenced by {@link PovClip#selector}.
     */
    public static Replay resolveReplay(Film film, PovClip clip)
    {
        if (film == null || clip == null)
        {
            return null;
        }

        List<Replay> list = film.replays.getList();
        int selector = clip.selector.get();

        if (selector >= 0 && selector < list.size())
        {
            return list.get(selector);
        }

        Replay fpReplay = film.getFirstPersonReplay();

        if (fpReplay != null)
        {
            return fpReplay;
        }

        for (Replay replay : list)
        {
            if (replay.povEnabled.get())
            {
                return replay;
            }
        }

        for (Replay replay : list)
        {
            if (replay.enabled.get())
            {
                return replay;
            }
        }

        return list.isEmpty() ? null : list.get(0);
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

        PovClip active = getActivePovClip(film.camera, ticks);

        if (active == null || !active.headLook.get() || active.perspective.get() != 0)
        {
            return false;
        }

        return resolveReplay(film, active) == replay;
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
        boolean hardcore = false;

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);

            if (replay.fp.get() || replay.povEnabled.get())
            {
                if (legacyIndex < 0)
                {
                    legacyIndex = i;
                    hardcore = replay.povHardcoreLook.get();
                }

                replay.fp.set(false);
                replay.povEnabled.set(false);
            }
        }

        if (legacyIndex < 0)
        {
            return false;
        }

        int duration = Math.max(1, film.calculateDuration());

        return createLegacyClip(film.camera, legacyIndex, hardcore, duration) != null;
    }


    /**
     * Creates and adds a migrated full-duration {@link PovClip} when {@code camera} has none.
     */
    public static PovClip createLegacyClip(Clips camera, int selectorIndex, boolean hardcoreLook, int duration)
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
        povClip.hardcoreLook.set(hardcoreLook);

        camera.addClip(povClip);

        return povClip;
    }
}
