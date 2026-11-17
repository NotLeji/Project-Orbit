package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip for RGB chromatic aberration fringe splitting around an interactive center.
 */
public class ChromaticAberrationClip extends CameraClip
{
    public static final double DEFAULT_CENTER_X = 0.5D;
    public static final double DEFAULT_CENTER_Y = 0.5D;

    public final ValueDouble strength = new ValueDouble("strength", 0D, -10D, 10D);
    public final ValuePoint center = new ValuePoint("center", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));

    public final KeyframeChannel<Double> strengthChannel = new KeyframeChannel<>("chromatic_aberration", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerXChannel = new KeyframeChannel<>("chromatic_aberration_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerYChannel = new KeyframeChannel<>("chromatic_aberration_center_y", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private final ColorEffect colorEffect = new ColorEffect();


    public ChromaticAberrationClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.strengthChannel,
            this.centerXChannel,
            this.centerYChannel
        };

        this.add(this.strength);
        this.add(this.center);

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
        ScreenClipUtils.loadRootChannels(data, this.channels);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        this.colorEffect.reset();

        float ca = ScreenClipUtils.resolve(this.strength, this.strengthChannel, t) * 0.05F;
        float caCX = ScreenClipUtils.resolvePointX(this.center, DEFAULT_CENTER_X, this.centerXChannel, t);
        float caCY = ScreenClipUtils.resolvePointY(this.center, DEFAULT_CENTER_Y, this.centerYChannel, t);

        if (ca != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.chromaticAberration = ca * factor;
            this.colorEffect.chromaticAberrationCenterX = caCX;
            this.colorEffect.chromaticAberrationCenterY = caCY;
            this.colorEffect.time = t / 20F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new ChromaticAberrationClip();
    }
}
