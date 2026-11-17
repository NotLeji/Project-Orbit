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
 * Camera clip for screen rain, projector dust, light leak flares, and heat haze waves.
 */
public class AtmosphereClip extends CameraClip
{
    public static final double DEFAULT_LIGHT_LEAK_X = 0D;
    public static final double DEFAULT_LIGHT_LEAK_Y = 0.4D;
    public static final double DEFAULT_HEAT_SPEED = 1D;
    public static final double DEFAULT_HEAT_SCALE = 1D;

    public final ValueDouble rain = new ValueDouble("rain", 0D, 0D, 10D);
    public final ValueDouble dust = new ValueDouble("dust", 0D, 0D, 10D);
    public final ValueDouble lightLeak = new ValueDouble("lightLeak", 0D, 0D, 10D);
    public final ValuePoint lightLeakCenter = new ValuePoint("lightLeakCenter", new Point(DEFAULT_LIGHT_LEAK_X, DEFAULT_LIGHT_LEAK_Y, 0D));
    public final ValueDouble heatStrength = new ValueDouble("heatStrength", 0D, 0D, 10D);
    public final ValueDouble heatSpeed = new ValueDouble("heatSpeed", DEFAULT_HEAT_SPEED, 0D, 10D);
    public final ValueDouble heatScale = new ValueDouble("heatScale", DEFAULT_HEAT_SCALE, 0D, 10D);

    public final KeyframeChannel<Double> rainChannel = new KeyframeChannel<>("rain", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> dustChannel = new KeyframeChannel<>("dust", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeakChannel = new KeyframeChannel<>("lightLeak", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeakCenterXChannel = new KeyframeChannel<>("light_leak_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeakCenterYChannel = new KeyframeChannel<>("light_leak_center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatStrengthChannel = new KeyframeChannel<>("heat_strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatSpeedChannel = new KeyframeChannel<>("heat_speed", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatScaleChannel = new KeyframeChannel<>("heat_scale", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private final ColorEffect colorEffect = new ColorEffect();


    public AtmosphereClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.rainChannel,
            this.dustChannel,
            this.lightLeakChannel,
            this.lightLeakCenterXChannel,
            this.lightLeakCenterYChannel,
            this.heatStrengthChannel,
            this.heatSpeedChannel,
            this.heatScaleChannel
        };

        this.add(this.rain);
        this.add(this.dust);
        this.add(this.lightLeak);
        this.add(this.lightLeakCenter);
        this.add(this.heatStrength);
        this.add(this.heatSpeed);
        this.add(this.heatScale);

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

        float rn = ScreenClipUtils.resolve(this.rain, this.rainChannel, t) * 0.10F;
        float ds = ScreenClipUtils.resolve(this.dust, this.dustChannel, t) * 0.10F;
        float ll = ScreenClipUtils.resolve(this.lightLeak, this.lightLeakChannel, t) * 0.10F;
        float llCX = ScreenClipUtils.resolvePointX(this.lightLeakCenter, DEFAULT_LIGHT_LEAK_X, this.lightLeakCenterXChannel, t);
        float llCY = ScreenClipUtils.resolvePointY(this.lightLeakCenter, DEFAULT_LIGHT_LEAK_Y, this.lightLeakCenterYChannel, t);
        float hs = ScreenClipUtils.resolve(this.heatStrength, this.heatStrengthChannel, t) * 0.25F;
        float hsp = ScreenClipUtils.resolve(this.heatSpeed, DEFAULT_HEAT_SPEED, this.heatSpeedChannel, t) * 0.25F;
        float hsc = ScreenClipUtils.resolve(this.heatScale, DEFAULT_HEAT_SCALE, this.heatScaleChannel, t) * 0.25F;

        if (rn != 0F || ds != 0F || ll != 0F || hs != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.rain = rn * factor;
            this.colorEffect.dust = ds * factor;
            this.colorEffect.lightLeak = ll * factor;
            this.colorEffect.lightLeakCenterX = llCX;
            this.colorEffect.lightLeakCenterY = llCY;
            this.colorEffect.heatStrength = hs * factor;
            this.colorEffect.heatSpeed = hsp * factor;
            this.colorEffect.heatScale = hsc * factor;
            this.colorEffect.time = t / 20.0F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new AtmosphereClip();
    }
}
