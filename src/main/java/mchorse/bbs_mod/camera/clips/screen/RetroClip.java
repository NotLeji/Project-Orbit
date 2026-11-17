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
 * Camera clip for vintage film, VHS glitch/scanlines, pixelation, and film grain effects.
 */
public class RetroClip extends CameraClip
{
    public static final double DEFAULT_GRAIN_SIZE = 1D;

    public final ValueDouble vintage = new ValueDouble("vintage", 0D, -10D, 10D);
    public final ValueDouble vhs = new ValueDouble("vhs", 0D, 0D, 10D);
    public final ValueDouble pixelation = new ValueDouble("pixelation", 0D, 0D, 10D);
    public final ValueDouble grainStrength = new ValueDouble("grainStrength", 0D, 0D, 10D);
    public final ValueDouble grainSize = new ValueDouble("grainSize", DEFAULT_GRAIN_SIZE, 0.25D, 10D);

    public final KeyframeChannel<Double> vintageChannel = new KeyframeChannel<>("vintage", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> vhsChannel = new KeyframeChannel<>("vhs", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> pixelationChannel = new KeyframeChannel<>("pixelation", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> grainStrengthChannel = new KeyframeChannel<>("grain_strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> grainSizeChannel = new KeyframeChannel<>("grain_size", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private final ColorEffect colorEffect = new ColorEffect();
    private final GrainEffect grainEffect = new GrainEffect();


    public RetroClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.vintageChannel,
            this.vhsChannel,
            this.pixelationChannel,
            this.grainStrengthChannel,
            this.grainSizeChannel
        };

        this.add(this.vintage);
        this.add(this.vhs);
        this.add(this.pixelation);
        this.add(this.grainStrength);
        this.add(this.grainSize);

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

        float gStr = ScreenClipUtils.resolve(this.grainStrength, this.grainStrengthChannel, t) * 0.03F;

        if (gStr != 0F)
        {
            float gSize = this.grainSizeChannel.isEmpty()
                ? (float) (double) this.grainSize.get()
                : (float) ((this.grainSize.get() - DEFAULT_GRAIN_SIZE) + this.grainSizeChannel.interpolate(t) * 0.25D);

            this.grainEffect.strength = gStr * factor;
            this.grainEffect.size = Math.max(0.25F, gSize);
            this.grainEffect.renderOrder = context.count;
            this.grainEffect.layer = this.layer.get();

            CinematicClip.getGrainEffects(context).add(this.grainEffect);
        }

        float vt = ScreenClipUtils.resolve(this.vintage, this.vintageChannel, t) * 0.10F;
        float vh = ScreenClipUtils.resolve(this.vhs, this.vhsChannel, t) * 0.15F;
        float px = ScreenClipUtils.resolve(this.pixelation, this.pixelationChannel, t);

        if (vt != 0F || vh != 0F || px != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.vintage = vt * factor;
            this.colorEffect.vhs = vh * factor;
            this.colorEffect.pixelation = px * factor;
            this.colorEffect.time = t / 20.0F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new RetroClip();
    }
}
