package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import java.util.List;

/**
 * Base class for POV timeline action clips stored inside {@link mchorse.bbs_mod.pov.data.RecordedPovActions}.
 */
public abstract class PovActionClip extends Clip
{
    public static float clamp(float value, float min, float max)
    {
        return MathUtils.clamp(value, min, max);
    }


    public static int clamp(int value, int min, int max)
    {
        return MathUtils.clamp(value, min, max);
    }


    /**
     * Inserts a constant (stepped) keyframe on {@code channel} at {@code tick}.
     */
    public static <T> void constant(KeyframeChannel<T> channel, float tick, T value)
    {
        if (channel == null)
        {
            return;
        }

        int index = channel.insert(tick, value);
        Keyframe<T> keyframe = channel.get(index);

        if (keyframe != null)
        {
            keyframe.getInterpolation().setInterp(Interpolations.CONST);
        }
    }


    /**
     * Inserts a linear keyframe on {@code channel} at {@code tick}.
     */
    public static <T> void linear(KeyframeChannel<T> channel, float tick, T value)
    {
        if (channel == null)
        {
            return;
        }

        int index = channel.insert(tick, value);
        Keyframe<T> keyframe = channel.get(index);

        if (keyframe != null)
        {
            keyframe.getInterpolation().setInterp(Interpolations.LINEAR);
        }
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void trimChannelEnd(KeyframeChannel channel, float maxRelativeTick)
    {
        List<Keyframe> keyframes = channel.getKeyframes();

        if (keyframes.isEmpty())
        {
            return;
        }

        boolean hasAfter = false;

        for (Keyframe kf : keyframes)
        {
            if (kf.getTick() > maxRelativeTick)
            {
                hasAfter = true;

                break;
            }
        }

        if (hasAfter)
        {
            KeyframeSegment segment = channel.find(maxRelativeTick);
            Object interpolated = segment != null ? segment.createInterpolated() : null;

            if (interpolated != null && segment.a.getTick() < maxRelativeTick)
            {
                int idx = channel.insert(maxRelativeTick, channel.getFactory().copy(interpolated));
                Keyframe boundary = channel.get(idx);

                if (boundary != null)
                {
                    boundary.copyOverExtra(segment.a);
                }
            }
        }

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            if (channel.get(i).getTick() > maxRelativeTick)
            {
                channel.remove(i);
            }
        }
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void shiftAndTrimChannelStart(KeyframeChannel channel, int offset)
    {
        if (channel.isEmpty())
        {
            return;
        }

        channel.moveX(-offset);

        KeyframeSegment segment = channel.find(0F);

        if (segment != null && segment.a.getTick() < 0F)
        {
            Object interpolated = segment.createInterpolated();

            if (interpolated != null)
            {
                int idx = channel.insert(0F, channel.getFactory().copy(interpolated));
                Keyframe boundary = channel.get(idx);

                if (boundary != null)
                {
                    boundary.copyOverExtra(segment.a);
                }
            }
        }

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            if (channel.get(i).getTick() < 0F)
            {
                channel.remove(i);
            }
        }
    }


    protected PovActionClip()
    {
        super();
    }


    /**
     * Returns the default timeline lane index for this clip type.
     */
    public abstract int getDefaultLayer();


    /**
     * Trims this clip so its end does not exceed {@code endTick}, pruning post-end keyframes cleanly.
     */
    public void trimToRecording(int endTick)
    {
        int startTick = this.tick.get();

        if (endTick <= startTick)
        {
            return;
        }

        int maxDuration = Math.max(1, endTick - startTick);

        if (this.duration.get() > maxDuration)
        {
            this.duration.set(maxDuration);
        }

        for (BaseValue child : this.getAll())
        {
            if (child instanceof KeyframeChannel<?> channel)
            {
                trimChannelEnd(channel, (float) maxDuration);
            }
        }
    }


    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);

        for (BaseValue child : this.getAll())
        {
            if (child instanceof KeyframeChannel<?> channel)
            {
                shiftAndTrimChannelStart(channel, offset);
            }
        }
    }
}
