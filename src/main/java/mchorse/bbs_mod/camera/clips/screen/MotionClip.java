package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip for directional camera motion blur and frame-accumulation motion trail.
 */
public class MotionClip extends CameraClip
{
    public final ValueDouble motionBlur = new ValueDouble("motionBlur", 0D, 0D, 10D);
    public final ValueDouble motionTrail = new ValueDouble("motionTrail", 0D, 0D, 10D);

    public final KeyframeChannel<Double> motionBlurChannel = new KeyframeChannel<>("motion_blur", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> motionTrailChannel = new KeyframeChannel<>("motion_trail", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private final ColorEffect colorEffect = new ColorEffect();


    public MotionClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.motionBlurChannel,
            this.motionTrailChannel
        };

        this.add(this.motionBlur);
        this.add(this.motionTrail);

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

        float mb = ScreenClipUtils.resolve(this.motionBlur, this.motionBlurChannel, t) * 0.10F;
        float mt = ScreenClipUtils.resolve(this.motionTrail, this.motionTrailChannel, t) * 0.10F;

        if (mb != 0F || mt != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.motionBlur = mb * factor;
            this.colorEffect.motionTrail = mt * factor;
            this.colorEffect.time = t / 20.0F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new MotionClip();
    }
}
