package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/**
 * Camera clip for anime/sakuga impact frame post-processing: high-contrast B&W or duotone
 * thresholding, negative inversion, procedural radial speedlines, ink edge outlines,
 * radial zoom burst, and chromatic burst.
 */
public class ImpactFrameClip extends CameraClip
{
    public static final double DEFAULT_THRESHOLD = 0.48D;
    public static final double DEFAULT_CONTRAST = 10D;
    public static final double DEFAULT_INVERT = 0D;
    public static final double DEFAULT_RADIAL_LINES = 0.55D;
    public static final double DEFAULT_RADIAL_DENSITY = 72D;
    public static final double DEFAULT_RADIAL_ZOOM = 0.05D;
    public static final double DEFAULT_CENTER = 0.5D;
    public static final double DEFAULT_EDGE_STRENGTH = 0.65D;
    public static final double DEFAULT_CHROMATIC_BURST = 0.08D;
    public static final double DEFAULT_OPACITY = 1D;
    public static final int DEFAULT_SEED = 1;

    public final ValueInt preset = new ValueInt("preset", ImpactFramePreset.CLASSIC_BW.ordinal(), 0, ImpactFramePreset.values().length - 1);
    public final ValueInt mode = new ValueInt("mode", ImpactFrameEffect.MODE_DUOTONE, 0, 2);
    public final ValueInt shadowColor = new ValueInt("shadowColor", Colors.A100);
    public final ValueInt highlightColor = new ValueInt("highlightColor", Colors.WHITE);
    public final ValueInt flashColor = new ValueInt("flashColor", 0x00FFFFFF);
    public final ValueInt seed = new ValueInt("seed", DEFAULT_SEED, 0, 9999);

    public final ValueDouble thresholdBase = new ValueDouble("thresholdBase", DEFAULT_THRESHOLD, 0D, 1D);
    public final ValueDouble contrastBase = new ValueDouble("contrastBase", DEFAULT_CONTRAST, 1D, 25D);
    public final ValueDouble invertBase = new ValueDouble("invertBase", DEFAULT_INVERT, 0D, 1D);
    public final ValueDouble radialLinesBase = new ValueDouble("radialLinesBase", DEFAULT_RADIAL_LINES, 0D, 1D);
    public final ValueDouble radialDensityBase = new ValueDouble("radialDensityBase", DEFAULT_RADIAL_DENSITY, 8D, 180D);
    public final ValueDouble radialZoomBase = new ValueDouble("radialZoomBase", DEFAULT_RADIAL_ZOOM, 0D, 0.3D);
    public final ValueDouble centerXBase = new ValueDouble("centerXBase", DEFAULT_CENTER, 0D, 1D);
    public final ValueDouble centerYBase = new ValueDouble("centerYBase", DEFAULT_CENTER, 0D, 1D);
    public final ValueDouble edgeStrengthBase = new ValueDouble("edgeStrengthBase", DEFAULT_EDGE_STRENGTH, 0D, 3D);
    public final ValueDouble chromaticBurstBase = new ValueDouble("chromaticBurstBase", DEFAULT_CHROMATIC_BURST, 0D, 1D);
    public final ValueDouble opacityBase = new ValueDouble("opacityBase", DEFAULT_OPACITY, 0D, 1D);

    public final KeyframeChannel<Color> shadowColorChannel = new KeyframeChannel<>("shadow_color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> highlightColorChannel = new KeyframeChannel<>("highlight_color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> flashColorChannel = new KeyframeChannel<>("flash_color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> threshold = new KeyframeChannel<>("threshold", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> contrast = new KeyframeChannel<>("contrast", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> invert = new KeyframeChannel<>("invert", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialLines = new KeyframeChannel<>("radial_lines", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialDensity = new KeyframeChannel<>("radial_density", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialZoom = new KeyframeChannel<>("radial_zoom", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerX = new KeyframeChannel<>("center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerY = new KeyframeChannel<>("center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> edgeStrength = new KeyframeChannel<>("edge_strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticBurst = new KeyframeChannel<>("chromatic_burst", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> opacity = new KeyframeChannel<>("opacity", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private final ImpactFrameEffect effect = new ImpactFrameEffect();


    public static List<ImpactFrameEffect> getEffects(ClipContext context)
    {
        return context.clipData.get("impactFrameEffects", ArrayList::new);
    }


    public ImpactFrameClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.shadowColorChannel,
            this.highlightColorChannel,
            this.flashColorChannel,
            this.threshold,
            this.contrast,
            this.invert,
            this.radialLines,
            this.radialDensity,
            this.radialZoom,
            this.centerX,
            this.centerY,
            this.edgeStrength,
            this.chromaticBurst,
            this.opacity
        };

        this.add(this.preset);
        this.add(this.mode);
        this.add(this.shadowColor);
        this.add(this.highlightColor);
        this.add(this.flashColor);
        this.add(this.seed);
        this.add(this.thresholdBase);
        this.add(this.contrastBase);
        this.add(this.invertBase);
        this.add(this.radialLinesBase);
        this.add(this.radialDensityBase);
        this.add(this.radialZoomBase);
        this.add(this.centerXBase);
        this.add(this.centerYBase);
        this.add(this.edgeStrengthBase);
        this.add(this.chromaticBurstBase);
        this.add(this.opacityBase);
        this.add(this.shadowColorChannel);
        this.add(this.highlightColorChannel);
        this.add(this.flashColorChannel);
        this.add(this.threshold);
        this.add(this.contrast);
        this.add(this.invert);
        this.add(this.radialLines);
        this.add(this.radialDensity);
        this.add(this.radialZoom);
        this.add(this.centerX);
        this.add(this.centerY);
        this.add(this.edgeStrength);
        this.add(this.chromaticBurst);
        this.add(this.opacity);
    }


    /**
     * Applies a curated {@link ImpactFramePreset} to the clip's base parameters.
     */
    public void applyPreset(ImpactFramePreset presetValue)
    {
        if (presetValue == null)
        {
            return;
        }

        this.preset.set(presetValue.ordinal());

        if (presetValue == ImpactFramePreset.CUSTOM)
        {
            return;
        }

        this.mode.set(presetValue.mode);
        this.thresholdBase.set(presetValue.threshold);
        this.contrastBase.set(presetValue.contrast);
        this.invertBase.set(presetValue.invert);
        this.shadowColor.set(presetValue.shadowColor);
        this.highlightColor.set(presetValue.highlightColor);
        this.flashColor.set(presetValue.flashColor);
        this.radialLinesBase.set(presetValue.radialLines);
        this.radialDensityBase.set(presetValue.radialDensity);
        this.radialZoomBase.set(presetValue.radialZoom);
        this.edgeStrengthBase.set(presetValue.edgeStrength);
        this.chromaticBurstBase.set(presetValue.chromaticBurst);
        this.opacityBase.set(presetValue.opacity);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float env = this.envelope.factorEnabled(this.duration.get(), t);
        float opacityVal = MathUtils.clamp(ScreenClipUtils.resolve(this.opacityBase, DEFAULT_OPACITY, this.opacity, t) * env, 0F, 1F);

        if (opacityVal <= 0.0001F)
        {
            return;
        }

        this.effect.reset();
        this.effect.layer = this.layer.get();
        this.effect.renderOrder = context.count;
        this.effect.mode = this.mode.get();
        this.effect.threshold = MathUtils.clamp(ScreenClipUtils.resolve(this.thresholdBase, DEFAULT_THRESHOLD, this.threshold, t), 0F, 1F);
        this.effect.contrast = MathUtils.clamp(ScreenClipUtils.resolve(this.contrastBase, DEFAULT_CONTRAST, this.contrast, t), 1F, 25F);
        this.effect.invert = MathUtils.clamp(ScreenClipUtils.resolve(this.invertBase, DEFAULT_INVERT, this.invert, t), 0F, 1F);
        this.effect.shadowColor = this.resolveColor(this.shadowColor, this.shadowColorChannel, t);
        this.effect.highlightColor = this.resolveColor(this.highlightColor, this.highlightColorChannel, t);
        this.effect.flashColor = this.resolveColor(this.flashColor, this.flashColorChannel, t);
        this.effect.radialLines = MathUtils.clamp(ScreenClipUtils.resolve(this.radialLinesBase, DEFAULT_RADIAL_LINES, this.radialLines, t), 0F, 1F);
        this.effect.radialDensity = MathUtils.clamp(ScreenClipUtils.resolve(this.radialDensityBase, DEFAULT_RADIAL_DENSITY, this.radialDensity, t), 8F, 180F);
        this.effect.radialZoom = MathUtils.clamp(ScreenClipUtils.resolve(this.radialZoomBase, DEFAULT_RADIAL_ZOOM, this.radialZoom, t), 0F, 0.3F);
        this.effect.centerX = MathUtils.clamp(ScreenClipUtils.resolve(this.centerXBase, DEFAULT_CENTER, this.centerX, t), 0F, 1F);
        this.effect.centerY = MathUtils.clamp(ScreenClipUtils.resolve(this.centerYBase, DEFAULT_CENTER, this.centerY, t), 0F, 1F);
        this.effect.edgeStrength = MathUtils.clamp(ScreenClipUtils.resolve(this.edgeStrengthBase, DEFAULT_EDGE_STRENGTH, this.edgeStrength, t), 0F, 3F);
        this.effect.chromaticBurst = MathUtils.clamp(ScreenClipUtils.resolve(this.chromaticBurstBase, DEFAULT_CHROMATIC_BURST, this.chromaticBurst, t), 0F, 1F);
        this.effect.opacity = opacityVal;
        this.effect.time = t / 20F;
        this.effect.seed = this.seed.get();

        getEffects(context).add(this.effect);
    }


    private int resolveColor(ValueInt base, KeyframeChannel<Color> channel, float t)
    {
        if (channel.isEmpty())
        {
            return base.get();
        }

        return channel.interpolate(t, Color.rgba(base.get())).getARGBColor();
    }


    @Override
    protected Clip create()
    {
        return new ImpactFrameClip();
    }
}
