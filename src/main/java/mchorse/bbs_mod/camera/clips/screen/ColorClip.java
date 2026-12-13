package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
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
 * Camera clip for Premiere Lumetri-style color grading (looks, basic correction,
 * creative sliders, split-tone wheels, 3-way lift/gamma/gain, and flat color overlay).
 */
public class ColorClip extends CameraClip
{
    public static final double DEFAULT_LOOK_INTENSITY = 1D;
    public static final double DEFAULT_TINT_INTENSITY = 1D;
    public static final double DEFAULT_MASK_CENTER_X = 0.5D;
    public static final double DEFAULT_MASK_CENTER_Y = 0.5D;
    public static final double DEFAULT_MASK_WIDTH = 0.5D;
    public static final double DEFAULT_MASK_HEIGHT = 0.5D;
    public static final double DEFAULT_MASK_FEATHER = 0.1D;
    public static final double DEFAULT_MASK_OPACITY = 1D;

    /* Static Lumetri controls */
    public final ValueString lookPreset = new ValueString("lookPreset", LookPreset.NONE.name());
    public final ValueDouble lookIntensity = new ValueDouble("lookIntensity", DEFAULT_LOOK_INTENSITY, 0D, 1D);
    public final ValueDouble fadedFilm = new ValueDouble("fadedFilm", 0D, 0D, 4D);
    public final ValueDouble sharpen = new ValueDouble("sharpen", 0D, -4D, 4D);
    public final ValueDouble vibrance = new ValueDouble("vibrance", 0D, -4D, 4D);
    public final ValueDouble temperature = new ValueDouble("temperature", 0D, -4D, 4D);
    public final ValueDouble tint = new ValueDouble("tint", 0D, -4D, 4D);
    public final ValueInt shadowTint = new ValueInt("shadowTint", Colors.WHITE);
    public final ValueInt midtoneTint = new ValueInt("midtoneTint", Colors.WHITE);
    public final ValueInt highlightTint = new ValueInt("highlightTint", Colors.WHITE);
    public final ValueDouble shadowTintIntensity = new ValueDouble("shadowTintIntensity", DEFAULT_TINT_INTENSITY, 0D, 4D);
    public final ValueDouble midtoneTintIntensity = new ValueDouble("midtoneTintIntensity", DEFAULT_TINT_INTENSITY, 0D, 4D);
    public final ValueDouble highlightTintIntensity = new ValueDouble("highlightTintIntensity", DEFAULT_TINT_INTENSITY, 0D, 4D);
    public final ValueDouble tintBalance = new ValueDouble("tintBalance", 0D, -4D, 4D);

    public final ValueDouble overlayAlphaBase = new ValueDouble("overlayAlphaBase", 0D, 0D, 4D);
    public final ValueDouble saturationBase = new ValueDouble("saturationBase", 0D, -4D, 4D);
    public final ValueDouble hueBase = new ValueDouble("hueBase", 0D, -360D, 360D);
    public final ValueDouble brightnessBase = new ValueDouble("brightnessBase", 0D, -4D, 4D);
    public final ValueDouble contrastBase = new ValueDouble("contrastBase", 0D, -4D, 4D);

    public final ValueDouble globalRBase = new ValueDouble("globalRBase", 0D, -4D, 4D);
    public final ValueDouble globalGBase = new ValueDouble("globalGBase", 0D, -4D, 4D);
    public final ValueDouble globalBBase = new ValueDouble("globalBBase", 0D, -4D, 4D);

    public final ValueDouble liftRBase = new ValueDouble("liftRBase", 0D, -4D, 4D);
    public final ValueDouble liftGBase = new ValueDouble("liftGBase", 0D, -4D, 4D);
    public final ValueDouble liftBBase = new ValueDouble("liftBBase", 0D, -4D, 4D);

    public final ValueDouble gammaRBase = new ValueDouble("gammaRBase", 0D, -4D, 4D);
    public final ValueDouble gammaGBase = new ValueDouble("gammaGBase", 0D, -4D, 4D);
    public final ValueDouble gammaBBase = new ValueDouble("gammaBBase", 0D, -4D, 4D);

    public final ValueDouble gainRBase = new ValueDouble("gainRBase", 0D, -4D, 4D);
    public final ValueDouble gainGBase = new ValueDouble("gainGBase", 0D, -4D, 4D);
    public final ValueDouble gainBBase = new ValueDouble("gainBBase", 0D, -4D, 4D);
    public final BaseKeyframeFactoryValue<ColorCurveData> curves = new BaseKeyframeFactoryValue<>("curves", KeyframeFactories.COLOR_CURVE, new ColorCurveData());

    /* Mask controls */
    public final ValueString maskShape = new ValueString("maskShape", ColorMaskShape.NONE.name());
    public final ValuePoint maskCenter = new ValuePoint("maskCenter", new Point(DEFAULT_MASK_CENTER_X, DEFAULT_MASK_CENTER_Y, 0D));
    public final ValueDouble maskWidth = new ValueDouble("maskWidth", DEFAULT_MASK_WIDTH, 0.01D, 4D);
    public final ValueDouble maskHeight = new ValueDouble("maskHeight", DEFAULT_MASK_HEIGHT, 0.01D, 4D);
    public final ValueDouble maskRotation = new ValueDouble("maskRotation", 0D, -360D, 360D);
    public final ValueDouble maskFeather = new ValueDouble("maskFeather", DEFAULT_MASK_FEATHER, 0D, 2D);
    public final ValueDouble maskRoundness = new ValueDouble("maskRoundness", 0D, 0D, 1D);
    public final ValueDouble maskOpacity = new ValueDouble("maskOpacity", DEFAULT_MASK_OPACITY, 0D, 1D);
    public final ValueBoolean maskInvert = new ValueBoolean("maskInvert", false);
    public final BaseKeyframeFactoryValue<ColorMaskShapeData> maskPoints = new BaseKeyframeFactoryValue<>("maskPoints", KeyframeFactories.COLOR_MASK_SHAPE, new ColorMaskShapeData());

    /* Legacy 14 root keyframe channels */
    public ValueInt overlayColor = new ValueInt("overlayColor", Colors.A100);
    public final KeyframeChannel<Double> overlayAlpha = new KeyframeChannel<>("overlayAlpha", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> saturation = new KeyframeChannel<>("saturation", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> hue = new KeyframeChannel<>("hue", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> brightness = new KeyframeChannel<>("brightness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> contrast = new KeyframeChannel<>("contrast", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> liftR = new KeyframeChannel<>("liftR", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> liftG = new KeyframeChannel<>("liftG", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> liftB = new KeyframeChannel<>("liftB", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> gammaR = new KeyframeChannel<>("gammaR", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> gammaG = new KeyframeChannel<>("gammaG", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> gammaB = new KeyframeChannel<>("gammaB", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> gainR = new KeyframeChannel<>("gainR", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> gainG = new KeyframeChannel<>("gainG", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> gainB = new KeyframeChannel<>("gainB", KeyframeFactories.DOUBLE);

    /* Optional Lumetri keyframe channels */
    public final KeyframeChannel<Double> temperatureChannel = new KeyframeChannel<>("temperature", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> tintChannel = new KeyframeChannel<>("tint", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> vibranceChannel = new KeyframeChannel<>("vibrance", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> fadedFilmChannel = new KeyframeChannel<>("fadedFilm", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> sharpenChannel = new KeyframeChannel<>("sharpen", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> tintBalanceChannel = new KeyframeChannel<>("tintBalance", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lookIntensityChannel = new KeyframeChannel<>("lookIntensity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> globalR = new KeyframeChannel<>("globalR", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> globalG = new KeyframeChannel<>("globalG", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> globalB = new KeyframeChannel<>("globalB", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Color> shadowTintChannel = new KeyframeChannel<>("shadowTint", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> midtoneTintChannel = new KeyframeChannel<>("midtoneTint", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> highlightTintChannel = new KeyframeChannel<>("highlightTint", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> shadowTintIntensityChannel = new KeyframeChannel<>("shadowTintIntensity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> midtoneTintIntensityChannel = new KeyframeChannel<>("midtoneTintIntensity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> highlightTintIntensityChannel = new KeyframeChannel<>("highlightTintIntensity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Color> overlayColorChannel = new KeyframeChannel<>("overlayColor", KeyframeFactories.COLOR);
    public final KeyframeChannel<ColorCurveData> curvesChannel = new KeyframeChannel<>("curves", KeyframeFactories.COLOR_CURVE);
    public final KeyframeChannel<Double> maskCenterXChannel = new KeyframeChannel<>("maskCenterX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskCenterYChannel = new KeyframeChannel<>("maskCenterY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskWidthChannel = new KeyframeChannel<>("maskWidth", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskHeightChannel = new KeyframeChannel<>("maskHeight", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskRotationChannel = new KeyframeChannel<>("maskRotation", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskFeatherChannel = new KeyframeChannel<>("maskFeather", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskRoundnessChannel = new KeyframeChannel<>("maskRoundness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> maskOpacityChannel = new KeyframeChannel<>("maskOpacity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<ColorMaskShapeData> maskPointsChannel = new KeyframeChannel<>("maskPoints", KeyframeFactories.COLOR_MASK_SHAPE);

    public final KeyframeChannel<Double>[] channels;
    public final KeyframeChannel<?>[] extraChannels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private ColorEffect effect = new ColorEffect();


    public static List<ColorEffect> getEffects(ClipContext context)
    {
        return context.clipData.get("colorEffects", ArrayList::new);
    }


    @SuppressWarnings("unchecked")
    public ColorClip()
    {
        this.channels = new KeyframeChannel[]
        {
            this.overlayAlpha,
            this.saturation,
            this.hue,
            this.brightness,
            this.contrast,
            this.liftR,
            this.liftG,
            this.liftB,
            this.gammaR,
            this.gammaG,
            this.gammaB,
            this.gainR,
            this.gainG,
            this.gainB
        };

        this.extraChannels = new KeyframeChannel<?>[]
        {
            this.lookIntensityChannel,
            this.fadedFilmChannel,
            this.sharpenChannel,
            this.vibranceChannel,
            this.temperatureChannel,
            this.tintChannel,
            this.tintBalanceChannel,
            this.globalR,
            this.globalG,
            this.globalB,
            this.shadowTintChannel,
            this.midtoneTintChannel,
            this.highlightTintChannel,
            this.shadowTintIntensityChannel,
            this.midtoneTintIntensityChannel,
            this.highlightTintIntensityChannel,
            this.overlayColorChannel,
            this.curvesChannel,
            this.maskCenterXChannel,
            this.maskCenterYChannel,
            this.maskWidthChannel,
            this.maskHeightChannel,
            this.maskRotationChannel,
            this.maskFeatherChannel,
            this.maskRoundnessChannel,
            this.maskOpacityChannel,
            this.maskPointsChannel
        };

        this.add(this.lookPreset);
        this.add(this.lookIntensity);
        this.add(this.fadedFilm);
        this.add(this.sharpen);
        this.add(this.vibrance);
        this.add(this.temperature);
        this.add(this.tint);
        this.add(this.shadowTint);
        this.add(this.midtoneTint);
        this.add(this.highlightTint);
        this.add(this.shadowTintIntensity);
        this.add(this.midtoneTintIntensity);
        this.add(this.highlightTintIntensity);
        this.add(this.tintBalance);
        this.add(this.overlayAlphaBase);
        this.add(this.saturationBase);
        this.add(this.hueBase);
        this.add(this.brightnessBase);
        this.add(this.contrastBase);
        this.add(this.globalRBase);
        this.add(this.globalGBase);
        this.add(this.globalBBase);
        this.add(this.liftRBase);
        this.add(this.liftGBase);
        this.add(this.liftBBase);
        this.add(this.gammaRBase);
        this.add(this.gammaGBase);
        this.add(this.gammaBBase);
        this.add(this.gainRBase);
        this.add(this.gainGBase);
        this.add(this.gainBBase);
        this.add(this.curves);
        this.add(this.maskShape);
        this.add(this.maskCenter);
        this.add(this.maskWidth);
        this.add(this.maskHeight);
        this.add(this.maskRotation);
        this.add(this.maskFeather);
        this.add(this.maskRoundness);
        this.add(this.maskOpacity);
        this.add(this.maskInvert);
        this.add(this.maskPoints);

        this.add(this.overlayColor);

        for (KeyframeChannel<Double> channel : this.channels)
        {
            this.add(channel);
        }

        for (KeyframeChannel<?> channel : this.extraChannels)
        {
            this.channelsGroup.add(channel);
        }

        this.add(this.channelsGroup);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        this.effect.reset();

        float alpha = ScreenClipUtils.resolve(this.overlayAlphaBase, this.overlayAlpha, t) * 0.25F;

        if (alpha > 0F)
        {
            int ovColor = this.overlayColorChannel.isEmpty()
                ? this.overlayColor.get()
                : this.overlayColorChannel.interpolate(t, Color.rgba(this.overlayColor.get())).getARGBColor();

            this.effect.hasOverlay = true;
            this.effect.overlayColor = Colors.setA(ovColor, alpha * factor);
        }

        this.applyGrade(t, factor);

        if (this.effect.hasOverlay || this.effect.hasGrade)
        {
            this.applyMask(t);
            this.effect.renderOrder = context.count;
            this.effect.layer = this.layer.get();
            getEffects(context).add(this.effect);
        }
    }


    private void applyGrade(float t, float factor)
    {
        LookPreset preset = LookPreset.fromName(this.lookPreset.get());
        float presetIntensity = MathUtils.clamp(
            ScreenClipUtils.resolve(this.lookIntensity, DEFAULT_LOOK_INTENSITY, this.lookIntensityChannel, t),
            0F,
            1F
        );

        preset.apply(this.effect, presetIntensity * factor);

        this.effect.saturation += ScreenClipUtils.resolve(this.saturationBase, this.saturation, t) * 0.25F * factor;
        this.effect.hue += ScreenClipUtils.resolve(this.hueBase, this.hue, t) * factor;
        this.effect.brightness += ScreenClipUtils.resolve(this.brightnessBase, this.brightness, t) * 0.25F * factor;
        this.effect.contrast += ScreenClipUtils.resolve(this.contrastBase, this.contrast, t) * 0.25F * factor;

        float globR = ScreenClipUtils.resolve(this.globalRBase, this.globalR, t) * 0.25F * factor;
        float globG = ScreenClipUtils.resolve(this.globalGBase, this.globalG, t) * 0.25F * factor;
        float globB = ScreenClipUtils.resolve(this.globalBBase, this.globalB, t) * 0.25F * factor;

        this.effect.liftR += globR * 0.5F;
        this.effect.liftG += globG * 0.5F;
        this.effect.liftB += globB * 0.5F;
        this.effect.gammaR += globR * 0.5F;
        this.effect.gammaG += globG * 0.5F;
        this.effect.gammaB += globB * 0.5F;
        this.effect.gainR += globR;
        this.effect.gainG += globG;
        this.effect.gainB += globB;

        this.effect.liftR += ScreenClipUtils.resolve(this.liftRBase, this.liftR, t) * 0.25F * factor;
        this.effect.liftG += ScreenClipUtils.resolve(this.liftGBase, this.liftG, t) * 0.25F * factor;
        this.effect.liftB += ScreenClipUtils.resolve(this.liftBBase, this.liftB, t) * 0.25F * factor;

        this.effect.gammaR += ScreenClipUtils.resolve(this.gammaRBase, this.gammaR, t) * 0.25F * factor;
        this.effect.gammaG += ScreenClipUtils.resolve(this.gammaGBase, this.gammaG, t) * 0.25F * factor;
        this.effect.gammaB += ScreenClipUtils.resolve(this.gammaBBase, this.gammaB, t) * 0.25F * factor;

        this.effect.gainR += ScreenClipUtils.resolve(this.gainRBase, this.gainR, t) * 0.25F * factor;
        this.effect.gainG += ScreenClipUtils.resolve(this.gainGBase, this.gainG, t) * 0.25F * factor;
        this.effect.gainB += ScreenClipUtils.resolve(this.gainBBase, this.gainB, t) * 0.25F * factor;

        this.effect.temperature += ScreenClipUtils.resolve(this.temperature, this.temperatureChannel, t) * 0.25F * factor;
        this.effect.tint += ScreenClipUtils.resolve(this.tint, this.tintChannel, t) * 0.25F * factor;
        this.effect.vibrance += ScreenClipUtils.resolve(this.vibrance, this.vibranceChannel, t) * 0.25F * factor;
        this.effect.fadedFilm += ScreenClipUtils.resolve(this.fadedFilm, this.fadedFilmChannel, t) * 0.25F * factor;
        this.effect.sharpen += ScreenClipUtils.resolve(this.sharpen, this.sharpenChannel, t) * 0.25F * factor;
        this.effect.tintBalance += ScreenClipUtils.resolve(this.tintBalance, this.tintBalanceChannel, t) * 0.25F * factor;

        int shTint = this.shadowTintChannel.isEmpty() ? this.shadowTint.get() : this.shadowTintChannel.interpolate(t, Color.rgb(this.shadowTint.get())).getRGBColor();
        int midTint = this.midtoneTintChannel.isEmpty() ? this.midtoneTint.get() : this.midtoneTintChannel.interpolate(t, Color.rgb(this.midtoneTint.get())).getRGBColor();
        int hiTint = this.highlightTintChannel.isEmpty() ? this.highlightTint.get() : this.highlightTintChannel.interpolate(t, Color.rgb(this.highlightTint.get())).getRGBColor();
        float shIntensity = Math.max(0F, ScreenClipUtils.resolve(this.shadowTintIntensity, DEFAULT_TINT_INTENSITY, this.shadowTintIntensityChannel, t));
        float midIntensity = Math.max(0F, ScreenClipUtils.resolve(this.midtoneTintIntensity, DEFAULT_TINT_INTENSITY, this.midtoneTintIntensityChannel, t));
        float hiIntensity = Math.max(0F, ScreenClipUtils.resolve(this.highlightTintIntensity, DEFAULT_TINT_INTENSITY, this.highlightTintIntensityChannel, t));

        this.applyRgbTint(shTint, factor * shIntensity, 0);
        this.applyRgbTint(midTint, factor * midIntensity, 1);
        this.applyRgbTint(hiTint, factor * hiIntensity, 2);

        ColorCurveData activeCurves = this.curvesChannel.isEmpty() ? this.curves.get() : this.curvesChannel.interpolate(t);

        if (activeCurves != null && !activeCurves.isIdentity())
        {
            this.effect.hasCurves = true;
            activeCurves.fillLut(this.effect.curvesLut, factor);
        }

        this.effect.hasGrade = this.hasNonZeroGrade();
    }


    private void applyMask(float t)
    {
        ColorMaskShape shape = ColorMaskShape.fromName(this.maskShape.get());

        if (shape == ColorMaskShape.NONE)
        {
            return;
        }

        float cx = ScreenClipUtils.resolvePointX(this.maskCenter, DEFAULT_MASK_CENTER_X, this.maskCenterXChannel, t);
        float cy = ScreenClipUtils.resolvePointY(this.maskCenter, DEFAULT_MASK_CENTER_Y, this.maskCenterYChannel, t);
        float width = Math.max(0.005F, ScreenClipUtils.resolve(this.maskWidth, DEFAULT_MASK_WIDTH, this.maskWidthChannel, t));
        float height = Math.max(0.005F, ScreenClipUtils.resolve(this.maskHeight, DEFAULT_MASK_HEIGHT, this.maskHeightChannel, t));
        float rotation = ScreenClipUtils.resolve(this.maskRotation, 0D, this.maskRotationChannel, t);
        float feather = Math.max(0F, ScreenClipUtils.resolve(this.maskFeather, DEFAULT_MASK_FEATHER, this.maskFeatherChannel, t));
        float roundness = MathUtils.clamp(ScreenClipUtils.resolve(this.maskRoundness, 0D, this.maskRoundnessChannel, t), 0F, 1F);
        float opacity = MathUtils.clamp(ScreenClipUtils.resolve(this.maskOpacity, DEFAULT_MASK_OPACITY, this.maskOpacityChannel, t), 0F, 1F);

        this.effect.hasMask = true;
        this.effect.maskShape = shape.id();
        this.effect.maskCenterX = cx;
        this.effect.maskCenterY = cy;
        this.effect.maskWidth = width;
        this.effect.maskHeight = height;
        this.effect.maskRotation = rotation;
        this.effect.maskFeather = feather;
        this.effect.maskRoundness = roundness;
        this.effect.maskOpacity = opacity;
        this.effect.maskInvert = this.maskInvert.get();

        if (shape.isFreeform())
        {
            ColorMaskShapeData active = this.maskPointsChannel.isEmpty()
                ? this.maskPoints.get()
                : this.maskPointsChannel.interpolate(t);

            if (active != null)
            {
                this.effect.maskVertCount = active.evaluateVertices(
                    shape == ColorMaskShape.BSPLINE,
                    cx,
                    cy,
                    width,
                    height,
                    rotation,
                    this.effect.maskVerts
                );
            }
        }
    }


    private void applyRgbTint(int rgb, float factor, int tone)
    {
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        float mean = (r + g + b) / 3F;
        float dr = (r - mean) * 0.5F * factor;
        float dg = (g - mean) * 0.5F * factor;
        float db = (b - mean) * 0.5F * factor;

        if (tone == 0)
        {
            this.effect.shadowTintR += dr;
            this.effect.shadowTintG += dg;
            this.effect.shadowTintB += db;
        }
        else if (tone == 1)
        {
            this.effect.midtoneTintR += dr;
            this.effect.midtoneTintG += dg;
            this.effect.midtoneTintB += db;
        }
        else
        {
            this.effect.highlightTintR += dr;
            this.effect.highlightTintG += dg;
            this.effect.highlightTintB += db;
        }
    }


    private boolean hasNonZeroGrade()
    {
        float eps = 1.0e-5F;

        return Math.abs(this.effect.saturation) > eps
            || Math.abs(this.effect.hue) > eps
            || Math.abs(this.effect.brightness) > eps
            || Math.abs(this.effect.contrast) > eps
            || Math.abs(this.effect.liftR) > eps
            || Math.abs(this.effect.liftG) > eps
            || Math.abs(this.effect.liftB) > eps
            || Math.abs(this.effect.gammaR) > eps
            || Math.abs(this.effect.gammaG) > eps
            || Math.abs(this.effect.gammaB) > eps
            || Math.abs(this.effect.gainR) > eps
            || Math.abs(this.effect.gainG) > eps
            || Math.abs(this.effect.gainB) > eps
            || Math.abs(this.effect.temperature) > eps
            || Math.abs(this.effect.tint) > eps
            || Math.abs(this.effect.vibrance) > eps
            || Math.abs(this.effect.fadedFilm) > eps
            || Math.abs(this.effect.sharpen) > eps
            || Math.abs(this.effect.shadowTintR) > eps
            || Math.abs(this.effect.shadowTintG) > eps
            || Math.abs(this.effect.shadowTintB) > eps
            || Math.abs(this.effect.midtoneTintR) > eps
            || Math.abs(this.effect.midtoneTintG) > eps
            || Math.abs(this.effect.midtoneTintB) > eps
            || Math.abs(this.effect.highlightTintR) > eps
            || Math.abs(this.effect.highlightTintG) > eps
            || Math.abs(this.effect.highlightTintB) > eps
            || Math.abs(this.effect.tintBalance) > eps
            || this.effect.hasCurves;
    }


    @Override
    protected Clip create()
    {
        return new ColorClip();
    }
}
