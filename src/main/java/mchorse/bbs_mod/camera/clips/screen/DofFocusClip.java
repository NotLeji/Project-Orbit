package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip that drives Iris shaderpack Depth-of-Field auto-focus to an
 * interactive, keyframeable 2D screen focus point.
 */
public class DofFocusClip extends CameraClip
{
    public static final double DEFAULT_CENTER_X = 0.5D;
    public static final double DEFAULT_CENTER_Y = 0.5D;
    public static final double DEFAULT_SMOOTHING = -1D;

    public final ValuePoint point = new ValuePoint("point", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));
    /** {@code -1} uses the shaderpack's own DoF decay; {@code 0} snaps immediately; {@code > 0} sets half-life in seconds. */
    public final ValueDouble smoothing = new ValueDouble("smoothing", DEFAULT_SMOOTHING, -1D, 10D);

    public final KeyframeChannel<Double> xChannel = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> yChannel = new KeyframeChannel<>("y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> smoothingChannel = new KeyframeChannel<>("smoothing", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");


    public DofFocusClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.xChannel,
            this.yChannel,
            this.smoothingChannel
        };

        this.add(this.point);
        this.add(this.smoothing);

        for (KeyframeChannel<?> channel : this.channels)
        {
            this.channelsGroup.add(channel);
        }

        this.add(this.channelsGroup);
    }


    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data.isMap())
        {
            MapType map = (MapType) data;

            for (KeyframeChannel<?> channel : this.channels)
            {
                if (map.has(channel.getId()) && map.get(channel.getId()).isList())
                {
                    channel.fromData(map.get(channel.getId()));
                }
            }
        }
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        if (factor <= 0F)
        {
            return;
        }

        Point center = this.point.get();
        float x = (float) (this.xChannel.isEmpty() ? center.x : (double) this.xChannel.interpolate(t));
        float y = (float) (this.yChannel.isEmpty() ? center.y : (double) this.yChannel.interpolate(t));
        float smooth = (float) (this.smoothingChannel.isEmpty() ? this.smoothing.get() : (double) this.smoothingChannel.interpolate(t));

        float blendedX = Lerps.lerp(0.5F, x, factor);
        float blendedY = Lerps.lerp(0.5F, y, factor);

        DofFocusState.set(blendedX, blendedY, smooth);
    }


    @Override
    protected Clip create()
    {
        return new DofFocusClip();
    }
}
