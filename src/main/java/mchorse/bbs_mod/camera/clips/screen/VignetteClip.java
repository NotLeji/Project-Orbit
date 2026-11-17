package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip for radial screen vignette darkening/tinting.
 */
public class VignetteClip extends CameraClip
{
    public static final double DEFAULT_SMOOTHNESS = 2D;

    public ValueInt color = new ValueInt("color", Colors.A100);
    public final ValueDouble strengthBase = new ValueDouble("strengthBase", 0D, -4D, 4D);
    public final ValueDouble smoothnessBase = new ValueDouble("smoothnessBase", DEFAULT_SMOOTHNESS, 0D, 4D);
    public final KeyframeChannel<Color> colorChannel = new KeyframeChannel<>("color_channel", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> strength = new KeyframeChannel<>("strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> smoothness = new KeyframeChannel<>("smoothness", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private ColorEffect effect = new ColorEffect();


    public VignetteClip()
    {
        this.channels = new KeyframeChannel<?>[] {this.colorChannel, this.strength, this.smoothness};

        this.add(this.color);
        this.add(this.strengthBase);
        this.add(this.smoothnessBase);
        this.add(this.colorChannel);
        this.add(this.strength);
        this.add(this.smoothness);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        this.effect.reset();

        float str = ScreenClipUtils.resolve(this.strengthBase, this.strength, t) * 0.25F;

        if (str > 0F)
        {
            float smooth = ScreenClipUtils.resolve(this.smoothnessBase, DEFAULT_SMOOTHNESS, this.smoothness, t) * 0.25F;

            this.effect.hasVignette = true;
            this.effect.vignetteColor = this.colorChannel.isEmpty() ? this.color.get() : this.colorChannel.interpolate(t, Color.rgba(this.color.get())).getARGBColor();
            this.effect.vignetteStrength = str * factor;
            this.effect.vignetteSmoothness = Math.max(0F, smooth);
            this.effect.renderOrder = context.count;
            this.effect.layer = this.layer.get();

            ColorClip.getEffects(context).add(this.effect);
        }
    }


    @Override
    protected Clip create()
    {
        return new VignetteClip();
    }
}
