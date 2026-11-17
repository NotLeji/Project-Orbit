package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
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
    public static final double DEFAULT_RADIUS = 0D;
    public static final double DEFAULT_CENTER_X = 0.5D;
    public static final double DEFAULT_CENTER_Y = 0.5D;

    public ValueInt color = new ValueInt("color", Colors.A100);
    public final ValueDouble strengthBase = new ValueDouble("strengthBase", 0D, -4D, 4D);
    public final ValueDouble smoothnessBase = new ValueDouble("smoothnessBase", DEFAULT_SMOOTHNESS, 0D, 4D);
    public final ValueDouble radiusBase = new ValueDouble("radiusBase", DEFAULT_RADIUS, 0D, 2D);
    public final ValuePoint center = new ValuePoint("center", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));
    public final KeyframeChannel<Color> colorChannel = new KeyframeChannel<>("color_channel", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> strength = new KeyframeChannel<>("strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> smoothness = new KeyframeChannel<>("smoothness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radius = new KeyframeChannel<>("radius", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerX = new KeyframeChannel<>("center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerY = new KeyframeChannel<>("center_y", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private ColorEffect effect = new ColorEffect();


    public VignetteClip()
    {
        this.channels = new KeyframeChannel<?>[] {this.colorChannel, this.strength, this.smoothness, this.radius, this.centerX, this.centerY};

        this.add(this.color);
        this.add(this.strengthBase);
        this.add(this.smoothnessBase);
        this.add(this.radiusBase);
        this.add(this.center);
        this.add(this.colorChannel);
        this.add(this.strength);
        this.add(this.smoothness);
        this.add(this.radius);
        this.add(this.centerX);
        this.add(this.centerY);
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
            float rad = Math.max(0F, ScreenClipUtils.resolve(this.radiusBase, DEFAULT_RADIUS, this.radius, t));
            float cx = ScreenClipUtils.resolvePointX(this.center, DEFAULT_CENTER_X, this.centerX, t);
            float cy = ScreenClipUtils.resolvePointY(this.center, DEFAULT_CENTER_Y, this.centerY, t);

            this.effect.hasVignette = true;
            this.effect.vignetteColor = this.colorChannel.isEmpty() ? this.color.get() : this.colorChannel.interpolate(t, Color.rgba(this.color.get())).getARGBColor();
            this.effect.vignetteStrength = str * factor;
            this.effect.vignetteSmoothness = Math.max(0F, smooth);
            this.effect.vignetteRadius = rad;
            this.effect.vignetteCenterX = cx;
            this.effect.vignetteCenterY = cy;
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
