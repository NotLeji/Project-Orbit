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
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip for radial blur action effects with interactive center position.
 */
public class RadialBlurClip extends CameraClip
{
    public static final double DEFAULT_STRENGTH = 1D;
    public static final double DEFAULT_RADIUS = 0D;
    public static final double DEFAULT_FEATHER = 0.25D;
    public static final double DEFAULT_CENTER_X = 0.5D;
    public static final double DEFAULT_CENTER_Y = 0.5D;

    public final ValueDouble strength = new ValueDouble("strength", DEFAULT_STRENGTH, 0D, 10D);
    public final ValueDouble radius = new ValueDouble("radius", DEFAULT_RADIUS, 0D, 2D);
    public final ValueDouble feather = new ValueDouble("feather", DEFAULT_FEATHER, 0D, 2D);
    public final ValuePoint point = new ValuePoint("point", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));

    public final KeyframeChannel<Double> strengthChannel = new KeyframeChannel<>("strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radiusChannel = new KeyframeChannel<>("radius", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> featherChannel = new KeyframeChannel<>("feather", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> xChannel = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> yChannel = new KeyframeChannel<>("y", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private ColorEffect effect = new ColorEffect();


    public RadialBlurClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.strengthChannel,
            this.radiusChannel,
            this.featherChannel,
            this.xChannel,
            this.yChannel
        };

        this.add(this.strength);
        this.add(this.radius);
        this.add(this.feather);
        this.add(this.point);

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

        this.effect.reset();

        float str = (float) (this.strengthChannel.isEmpty()
            ? this.strength.get()
            : (double) this.strengthChannel.interpolate(t));

        if (Math.abs(str) > 1.0e-4F)
        {
            float rad = Math.max(0F, (float) (this.radiusChannel.isEmpty()
                ? this.radius.get()
                : (double) this.radiusChannel.interpolate(t)));
            float fth = Math.max(0F, (float) (this.featherChannel.isEmpty()
                ? this.feather.get()
                : (double) this.featherChannel.interpolate(t)));
            float px = (float) (this.xChannel.isEmpty()
                ? this.point.get().x
                : (double) this.xChannel.interpolate(t));
            float py = (float) (this.yChannel.isEmpty()
                ? this.point.get().y
                : (double) this.yChannel.interpolate(t));

            this.effect.hasCinematic = true;
            this.effect.radialBlur = str * factor * 0.08F;
            this.effect.radialBlurRadius = rad;
            this.effect.radialBlurFeather = fth;
            this.effect.radialBlurCenterX = px;
            this.effect.radialBlurCenterY = py;
            this.effect.renderOrder = context.count;
            this.effect.layer = this.layer.get();

            ColorClip.getEffects(context).add(this.effect);
        }
    }


    @Override
    protected Clip create()
    {
        return new RadialBlurClip();
    }
}
