package mchorse.bbs_mod.pov.data;

import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.pov.actions.CameraShakePovActionClip;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.pov.actions.ParticleEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionTimelineFactory;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated POV action clip timeline on a {@link mchorse.bbs_mod.film.replays.Character}
 * with seeded lanes {@code 0..20} and range-slicing support for partial re-recording.
 */
public class RecordedPovActions extends Clips
{
    public static final int LAYER_GUI = 0;
    public static final int LAYER_MENU = 1;
    public static final int LAYER_CAMERA_SHAKE = 2;
    public static final int LAYER_CHAT = 3;
    public static final int LAYER_STATUS_EFFECTS = 4;
    public static final int LAYER_SCREEN_EFFECT = 5;
    public static final int LAYER_PARTICLE_EFFECT = 6;
    public static final int LAYER_TOAST_MIN = 7;
    public static final int LAYER_TOAST_MAX = 11;
    public static final int LAYER_BOSS_BAR_MIN = 12;
    public static final int LAYER_BOSS_BAR_MAX = 20;
    public static final int LAYER_COUNT = 21;

    public static final ClipFactory FACTORY = new ClipFactory();

    static
    {
        PovActionTimelineFactory.setup();
    }


    /**
     * Returns the human-readable lane label for seeded layer {@code 0..20}.
     */
    public static String getLayerLabel(int layer)
    {
        if (layer == LAYER_GUI) return "GUI";
        if (layer == LAYER_MENU) return "Menu";
        if (layer == LAYER_CAMERA_SHAKE) return "Camera Shake";
        if (layer == LAYER_CHAT) return "Chat";
        if (layer == LAYER_STATUS_EFFECTS) return "Status Effects";
        if (layer == LAYER_SCREEN_EFFECT) return "Screen Effect";
        if (layer == LAYER_PARTICLE_EFFECT) return "Particles";

        if (layer >= LAYER_TOAST_MIN && layer <= LAYER_TOAST_MAX)
        {
            return "Toast " + (layer - LAYER_TOAST_MIN + 1);
        }

        if (layer >= LAYER_BOSS_BAR_MIN && layer <= LAYER_BOSS_BAR_MAX)
        {
            return "Boss Bar " + (layer - LAYER_BOSS_BAR_MIN + 1);
        }

        return "Layer " + layer;
    }


    public RecordedPovActions()
    {
        super("pov_actions", FACTORY);
    }


    /**
     * Removes all clips from this timeline while preserving seeded layer configuration.
     */
    public void clearClips()
    {
        List<Clip> snapshot = new ArrayList<>(this.get());

        if (snapshot.isEmpty())
        {
            return;
        }

        this.preNotify();

        for (Clip clip : snapshot)
        {
            this.remove(clip);
        }

        this.sync();
        this.postNotify();
    }


    @Override
    public int getTopLayer()
    {
        return Math.max(LAYER_BOSS_BAR_MAX, super.getTopLayer());
    }


    /**
     * Assigns a non-overlapping seeded lane for {@code clip} within its designated range
     * ({@code 7..11} for toasts, {@code 12..20} for boss bars, or its default fixed lane).
     */
    public int findSeededLayer(Clip clip)
    {
        if (clip instanceof ToastPovActionClip)
        {
            return this.findFreeLayerInRange(clip, LAYER_TOAST_MIN, LAYER_TOAST_MAX);
        }

        if (clip instanceof BossBarPovActionClip)
        {
            return this.findFreeLayerInRange(clip, LAYER_BOSS_BAR_MIN, LAYER_BOSS_BAR_MAX);
        }

        if (clip instanceof PovActionClip actionClip)
        {
            return actionClip.getDefaultLayer();
        }

        return clip == null ? 0 : clip.layer.get();
    }


    private int findFreeLayerInRange(Clip clip, int minLayer, int maxLayer)
    {
        int start = clip.tick.get();
        int end = start + clip.duration.get();

        for (int candidate = minLayer; candidate <= maxLayer; candidate++)
        {
            boolean occupied = false;

            for (Clip existing : this.get())
            {
                if (existing == clip || existing.layer.get() != candidate)
                {
                    continue;
                }

                int otherStart = existing.tick.get();
                int otherEnd = otherStart + existing.duration.get();

                if (MathUtils.isInside(start, end, otherStart, otherEnd))
                {
                    occupied = true;

                    break;
                }
            }

            if (!occupied)
            {
                return candidate;
            }
        }

        return minLayer;
    }


    /**
     * Removes clips strictly inside {@code [start, end)} and splits/trims straddling clips cleanly
     * so content before {@code start} and at/after {@code end} stays intact during {@code onMark} recording.
     */
    public void trimForRecordingRange(int start, int end)
    {
        if (end <= start)
        {
            return;
        }

        this.preNotify();

        List<Clip> snapshot = new ArrayList<>(this.get());
        List<Clip> toRemove = new ArrayList<>();
        List<Clip> toAdd = new ArrayList<>();

        for (Clip clip : snapshot)
        {
            int cStart = clip.tick.get();
            int cEnd = cStart + clip.duration.get();

            if (cEnd <= start || cStart >= end)
            {
                continue;
            }

            if (cStart >= start && cEnd <= end)
            {
                toRemove.add(clip);

                continue;
            }

            if (cStart < start && cEnd > end)
            {
                Clip right = clip.breakDown(end - cStart);

                if (right != null)
                {
                    right.tick.set(end);
                    toAdd.add(right);
                }

                this.trimLeftClip(clip, start);

                continue;
            }

            if (cStart < start)
            {
                this.trimLeftClip(clip, start);
            }
            else
            {
                Clip right = clip.breakDown(end - cStart);

                if (right != null)
                {
                    right.tick.set(end);
                    toAdd.add(right);
                }

                toRemove.add(clip);
            }
        }

        for (Clip clip : toRemove)
        {
            this.remove(clip);
        }

        for (Clip clip : toAdd)
        {
            this.addClip(clip);
        }

        this.sync();
        this.postNotify();
    }


    private void trimLeftClip(Clip clip, int endTick)
    {
        if (clip instanceof PovActionClip actionClip)
        {
            actionClip.trimToRecording(endTick);
        }
        else
        {
            int newDuration = Math.max(1, endTick - clip.tick.get());

            if (clip.duration.get() > newDuration)
            {
                clip.duration.set(newDuration);
            }
        }
    }
}
