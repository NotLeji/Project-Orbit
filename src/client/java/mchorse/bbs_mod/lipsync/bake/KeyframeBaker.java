package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.KeyframeStyle;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * Writes viseme-colored keyframes into a replay track while preserving user-authored keyframes.
 */
public class KeyframeBaker
{
    /**
     * Replaces previous lip-sync keyframes inside {@code [startTick, startTick + duration)} and inserts {@code keys}.
     */
    public static <T> int bake(Character replay, KeyframeChannel<T> channel, MouthRig<T> rig, List<VisemeTimeline.Key> keys, int startTick, int duration)
    {
        return bake(replay == null ? null : replay.properties, channel, rig, keys, startTick, duration);
    }


    /**
     * Replaces previous lip-sync keyframes on {@code editTarget} and inserts {@code keys}.
     */
    public static <T> int bake(BaseValue editTarget, KeyframeChannel<T> channel, MouthRig<T> rig, List<VisemeTimeline.Key> keys, int startTick, int duration)
    {
        int[] written = {0};

        if (editTarget != null)
        {
            BaseValue.edit(editTarget, IValueListener.FLAG_UNMERGEABLE, (properties) ->
            {
                written[0] = bakeUnchecked(channel, rig, keys, startTick, duration);
            });
        }
        else
        {
            written[0] = bakeUnchecked(channel, rig, keys, startTick, duration);
        }

        return written[0];
    }


    private static <T> int bakeUnchecked(KeyframeChannel<T> channel, MouthRig<T> rig, List<VisemeTimeline.Key> keys, int startTick, int duration)
    {
        int written = 0;
        float start = startTick;
        float end = startTick + duration;
        List<Keyframe<T>> existing = channel.getKeyframes();

        for (int i = existing.size() - 1; i >= 0; i--)
        {
            Keyframe<T> keyframe = existing.get(i);
            float tick = keyframe.getTick();

            if (tick >= start && tick < end && Viseme.isOwnColor(keyframe.getStyle().getColor()))
            {
                channel.remove(i);
            }
        }

        for (VisemeTimeline.Key key : keys)
        {
            float tick = key.tick();

            while (occupied(channel, tick))
            {
                tick += 0.25F;
            }

            if (tick >= end)
            {
                continue;
            }

            insert(channel, rig, key, tick);
            written++;
        }

        return written;
    }


    /**
     * Inserts one styled and eased viseme keyframe onto {@code channel}.
     */
    @SuppressWarnings("unchecked")
    public static <T> void insert(KeyframeChannel<T> channel, MouthRig<T> rig, VisemeTimeline.Key key, float tick)
    {
        T value = channel.getFactory() == KeyframeFactories.STRING
            ? (T) key.viseme().id
            : channel.getFactory().copy(rig.value(key.viseme()));
        int index = channel.insert(tick, value);
        Keyframe<T> keyframe = channel.get(index);
        KeyframeStyle style = keyframe.getStyle();
        IInterp interp;
        int curve = LipSyncSettings.keyframeCurve();

        if (curve == LipSyncSettings.CURVE_CONSTANT || !rig.isSmooth())
        {
            interp = Interpolations.CONST;
        }
        else if (curve == LipSyncSettings.CURVE_LINEAR)
        {
            interp = Interpolations.LINEAR;
        }
        else
        {
            interp = Interpolations.SINE_INOUT;
        }

        keyframe.getInterpolation().setInterp(interp);
        style.setColor(Color.rgb(key.viseme().rgb));
        style.setShape(key.hold() ? KeyframeShape.DIAMOND : KeyframeShape.CIRCLE);
        style.setFilled(true);
    }


    private static boolean occupied(KeyframeChannel<?> channel, float tick)
    {
        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            if (keyframe.getTick() == tick)
            {
                return true;
            }
        }

        return false;
    }
}
