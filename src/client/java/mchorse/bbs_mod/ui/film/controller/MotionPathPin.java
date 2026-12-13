package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.FilmTarget;
import mchorse.bbs_mod.film.replays.Replay;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which replay's motion path stays on screen when the selection moves on, plus any explicitly
 * tracked bones for a replay. Without a pin or tracked bones, the path follows whatever is
 * selected, which is inconvenient while lining one actor up against another's route or watching
 * multiple limbs/IK bones at once.
 */
public class MotionPathPin
{
    private final UIFilmController controller;

    private final Map<String, Set<String>> trackedBones = new HashMap<>();

    private Replay pinnedReplay;
    private FilmTarget pinnedTarget = FilmTarget.NONE;

    public MotionPathPin(UIFilmController controller)
    {
        this.controller = controller;
    }

    public boolean isPinned()
    {
        if (this.pinnedReplay != null && this.controller.panel.getData() != null && !this.controller.panel.getData().replays.getList().contains(this.pinnedReplay))
        {
            this.unpin();
        }

        return this.pinnedReplay != null;
    }

    /** Pin the currently selected replay and target so its motion path stays shown. */
    public void pin()
    {
        Replay replay = this.controller.getReplay();

        this.pinnedReplay = replay;
        this.pinnedTarget = replay == null ? FilmTarget.NONE : this.controller.getMotionPathTarget();
    }

    public void unpin()
    {
        this.pinnedReplay = null;
        this.pinnedTarget = FilmTarget.NONE;
    }

    public void toggle()
    {
        if (this.isPinned())
        {
            this.unpin();
        }
        else
        {
            this.pin();
        }
    }

    /** The pinned replay, or null when the path should follow the selection. */
    public Replay getReplay()
    {
        return this.pinnedReplay;
    }

    /** What the pin was taken on, so the path keeps tracking the same point of the actor. */
    public FilmTarget getTarget()
    {
        return this.pinnedTarget;
    }

    /** The explicitly tracked bone paths for {@code replay}, or an empty set when none are tracked. */
    public Set<String> getTrackedBones(Replay replay)
    {
        if (replay == null)
        {
            return Collections.emptySet();
        }

        Set<String> bones = this.trackedBones.get(replay.getId());

        return bones == null || bones.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(bones);
    }

    /** Whether {@code replay} currently has at least one tracked bone. */
    public boolean hasTrackedBones(Replay replay)
    {
        return !this.getTrackedBones(replay).isEmpty();
    }

    /** Replace the tracked bone set for {@code replay}. Passing an empty collection clears tracking. */
    public void setTrackedBones(Replay replay, Collection<String> bones)
    {
        if (replay == null)
        {
            return;
        }

        if (bones == null || bones.isEmpty())
        {
            this.trackedBones.remove(replay.getId());

            return;
        }

        Set<String> set = new LinkedHashSet<>();

        for (String bone : bones)
        {
            if (bone != null && !bone.isEmpty())
            {
                set.add(bone);
            }
        }

        if (set.isEmpty())
        {
            this.trackedBones.remove(replay.getId());
        }
        else
        {
            this.trackedBones.put(replay.getId(), set);
        }
    }

    /** Toggle a single bone path in {@code replay}'s tracked set; returns true if now tracked. */
    public boolean toggleTrackedBone(Replay replay, String bone)
    {
        if (replay == null || bone == null || bone.isEmpty())
        {
            return false;
        }

        Set<String> set = this.trackedBones.computeIfAbsent(replay.getId(), (k) -> new LinkedHashSet<>());
        boolean added;

        if (set.contains(bone))
        {
            set.remove(bone);
            added = false;

            if (set.isEmpty())
            {
                this.trackedBones.remove(replay.getId());
            }
        }
        else
        {
            set.add(bone);
            added = true;
        }

        return added;
    }

    /** Clear all tracked bones for {@code replay}. */
    public void clearTrackedBones(Replay replay)
    {
        if (replay != null)
        {
            this.trackedBones.remove(replay.getId());
        }
    }
}
