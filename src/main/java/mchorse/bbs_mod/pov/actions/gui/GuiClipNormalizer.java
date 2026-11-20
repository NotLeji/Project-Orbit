package mchorse.bbs_mod.pov.actions.gui;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.BooleanKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.IntegerKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.ItemStackKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.StringKeyframeFactory;

/**
 * Normalizes {@link GuiPovActionClip} channels by clamping opacity/progress/scroll channels
 * to {@code [0, 1]} and enforcing {@code CONST} interpolation on all discrete channels.
 */
public final class GuiClipNormalizer
{
    /**
     * Returns whether {@code channelId} represents a {@code [0, 1]}-clamped float channel.
     */
    public static boolean isClampedFloatChannel(String channelId)
    {
        String base = GuiSlotChannels.parseChannelName(channelId);

        if ("gui_opacity".equals(base) || "bg_opacity".equals(base))
        {
            return true;
        }

        if ("mouse_scroll".equals(base))
        {
            return false;
        }

        return base.endsWith("_progress") || base.endsWith("_fuel") || base.endsWith("_scroll");
    }


    /**
     * Returns whether {@code channel} holds discrete values requiring {@link Interpolations#CONST}.
     */
    public static boolean isDiscreteChannel(KeyframeChannel<?> channel)
    {
        if (channel == null)
        {
            return false;
        }

        IKeyframeFactory<?> factory = channel.getFactory();

        return factory instanceof BooleanKeyframeFactory
            || factory instanceof IntegerKeyframeFactory
            || factory instanceof StringKeyframeFactory
            || factory instanceof ItemStackKeyframeFactory;
    }


    /**
     * Normalizes all direct and namespaced channels on {@code clip}.
     */
    public static void normalize(GuiPovActionClip clip)
    {
        if (clip == null)
        {
            return;
        }

        for (BaseValue child : clip.getAll())
        {
            if (child instanceof KeyframeChannel<?> channel)
            {
                normalizeChannel(channel);
            }
        }

        for (BaseValue child : clip.slotChannels.getAll())
        {
            if (child instanceof KeyframeChannel<?> channel)
            {
                normalizeChannel(channel);
            }
        }
    }


    /**
     * Normalizes a single channel: clamps {@code [0, 1]} floats and enforces {@code CONST} on discrete types.
     */
    @SuppressWarnings("unchecked")
    public static void normalizeChannel(KeyframeChannel<?> channel)
    {
        if (channel == null)
        {
            return;
        }

        if (isClampedFloatChannel(channel.getId()))
        {
            KeyframeChannel<Float> floatChannel = (KeyframeChannel<Float>) channel;

            for (Keyframe<Float> kf : floatChannel.getKeyframes())
            {
                Float value = kf.getValue();

                kf.setValue(value == null ? 0F : MathUtils.clamp(value, 0F, 1F));
            }
        }

        if (isDiscreteChannel(channel))
        {
            for (Keyframe<?> kf : channel.getKeyframes())
            {
                kf.getInterpolation().setInterp(Interpolations.CONST);
            }
        }
    }


    private GuiClipNormalizer()
    {}
}
