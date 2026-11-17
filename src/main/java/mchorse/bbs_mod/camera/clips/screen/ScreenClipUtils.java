package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Shared parameter-resolution and serialization helpers for screen post-processing clips.
 */
class ScreenClipUtils
{
    static float resolve(ValueDouble base, KeyframeChannel<Double> channel, float tick)
    {
        double value = base.get();

        if (!channel.isEmpty())
        {
            value += channel.interpolate(tick);
        }

        return (float) value;
    }


    static float resolve(ValueDouble base, double defaultValue, KeyframeChannel<Double> channel, float tick)
    {
        if (channel.isEmpty())
        {
            return (float) (double) base.get();
        }

        return (float) ((base.get() - defaultValue) + channel.interpolate(tick));
    }


    static float resolvePointX(ValuePoint base, double defaultValue, KeyframeChannel<Double> channel, float tick)
    {
        if (channel.isEmpty())
        {
            return (float) base.get().x;
        }

        return (float) ((base.get().x - defaultValue) + channel.interpolate(tick));
    }


    static float resolvePointY(ValuePoint base, double defaultValue, KeyframeChannel<Double> channel, float tick)
    {
        if (channel.isEmpty())
        {
            return (float) base.get().y;
        }

        return (float) ((base.get().y - defaultValue) + channel.interpolate(tick));
    }


    static void loadRootChannels(BaseType data, KeyframeChannel<?>[] channels)
    {
        if (data == null || !data.isMap())
        {
            return;
        }

        MapType map = (MapType) data;

        for (KeyframeChannel<?> channel : channels)
        {
            if (map.has(channel.getId()) && map.get(channel.getId()).isList())
            {
                channel.fromData(map.get(channel.getId()));
            }
        }
    }
}
