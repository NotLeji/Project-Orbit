package mchorse.bbs_mod.camera.clips.screen;

import java.util.ArrayList;
import java.util.List;

/**
 * Data carrier for per-frame color grading, vignette, distortion, and cinematic shader parameters.
 */
public class ColorEffect implements LayeredEffect
{
    public int layer;
    public int renderOrder;

    public boolean hasOverlay;
    public int overlayColor;

    public boolean hasVignette;
    public int vignetteColor;
    public float vignetteStrength;
    public float vignetteSmoothness;
    public float vignetteRadius;
    public float vignetteCenterX = 0.5F;
    public float vignetteCenterY = 0.5F;

    public boolean hasDistort;
    public float distortX;
    public float distortY;

    public boolean hasGrade;
    public float brightness;
    public float contrast;
    public float saturation;
    public float hue;
    public float liftR;
    public float liftG;
    public float liftB;
    public float gammaR;
    public float gammaG;
    public float gammaB;
    public float gainR;
    public float gainG;
    public float gainB;
    public float temperature;
    public float tint;
    public float vibrance;
    public float fadedFilm;
    public float sharpen;
    public float shadowTintR;
    public float shadowTintG;
    public float shadowTintB;
    public float midtoneTintR;
    public float midtoneTintG;
    public float midtoneTintB;
    public float highlightTintR;
    public float highlightTintG;
    public float highlightTintB;
    public float tintBalance;
    public boolean hasCurves;
    public final float[] curvesLut = new float[256 * 4];

    public int maskShape;
    public boolean maskInvert;
    public float maskCenterX = 0.5F;
    public float maskCenterY = 0.5F;
    public float maskSizeX = 0.35F;
    public float maskSizeY = 0.35F;
    public float maskRotation;
    public float maskFeather = 0.15F;
    public float maskOpacity = 1F;
    public final List<ColorMaskData.MaskEntry> masks = new ArrayList<>();

    public boolean hasCinematic;
    public float chromaticAberration;
    public float chromaticAberrationRadius;
    public float chromaticAberrationFeather;
    public float chromaticAberrationCenterX;
    public float chromaticAberrationCenterY;
    public float vhs;
    public float lensDistortion;
    public float lensOverscan;
    public float lensRadiusX;
    public float lensRadiusY;
    public float lensHardness;
    public float lensSharpen;
    public float lensCenterX;
    public float lensCenterY;
    public float vintage;
    public float radialBlur;
    public float radialBlurRadius;
    public float radialBlurFeather;
    public float radialBlurCenterX;
    public float radialBlurCenterY;
    public float rain;
    public float dust;
    public float lightLeak;
    public float lightLeakCenterX;
    public float lightLeakCenterY;
    public float heatStrength;
    public float heatSpeed;
    public float heatScale;
    public float time;
    public float pixelation;
    public float motionBlur;
    public float motionTrail;


    @Override
    public int layer()
    {
        return this.layer;
    }


    @Override
    public int renderOrder()
    {
        return this.renderOrder;
    }


    public boolean hasMask()
    {
        return !this.masks.isEmpty() || this.maskShape != 0;
    }


    public boolean needsMaskBuffer()
    {
        if (this.masks.size() > 1)
        {
            return true;
        }

        if (this.masks.size() == 1)
        {
            ColorMaskData.MaskEntry entry = this.masks.get(0);

            return entry.shape == ColorMaskShape.PATH || entry.blendMode == ColorMaskBlendMode.SUBTRACT;
        }

        return false;
    }


    public void reset()
    {
        this.layer = 0;
        this.renderOrder = 0;
        this.hasOverlay = false;
        this.hasVignette = false;
        this.vignetteRadius = 0F;
        this.vignetteCenterX = 0.5F;
        this.vignetteCenterY = 0.5F;
        this.hasGrade = false;
        this.hasDistort = false;
        this.hasCinematic = false;

        this.brightness = 0F;
        this.contrast = 0F;
        this.saturation = 0F;
        this.hue = 0F;
        this.liftR = 0F;
        this.liftG = 0F;
        this.liftB = 0F;
        this.gammaR = 0F;
        this.gammaG = 0F;
        this.gammaB = 0F;
        this.gainR = 0F;
        this.gainG = 0F;
        this.gainB = 0F;
        this.temperature = 0F;
        this.tint = 0F;
        this.vibrance = 0F;
        this.fadedFilm = 0F;
        this.sharpen = 0F;
        this.shadowTintR = 0F;
        this.shadowTintG = 0F;
        this.shadowTintB = 0F;
        this.midtoneTintR = 0F;
        this.midtoneTintG = 0F;
        this.midtoneTintB = 0F;
        this.highlightTintR = 0F;
        this.highlightTintG = 0F;
        this.highlightTintB = 0F;
        this.tintBalance = 0F;
        this.hasCurves = false;
        this.maskShape = 0;
        this.maskInvert = false;
        this.maskCenterX = 0.5F;
        this.maskCenterY = 0.5F;
        this.maskSizeX = 0.35F;
        this.maskSizeY = 0.35F;
        this.maskRotation = 0F;
        this.maskFeather = 0.15F;
        this.maskOpacity = 1F;
        this.masks.clear();

        this.chromaticAberration = 0F;
        this.chromaticAberrationRadius = 0F;
        this.chromaticAberrationFeather = 0.25F;
        this.chromaticAberrationCenterX = 0.5F;
        this.chromaticAberrationCenterY = 0.5F;
        this.vhs = 0F;
        this.lensDistortion = 0F;
        this.lensOverscan = 1F;
        this.lensRadiusX = 1F;
        this.lensRadiusY = 1F;
        this.lensHardness = 1F;
        this.lensSharpen = 0F;
        this.lensCenterX = 0.5F;
        this.lensCenterY = 0.5F;
        this.vintage = 0F;
        this.radialBlur = 0F;
        this.radialBlurRadius = 0F;
        this.radialBlurFeather = 0.25F;
        this.radialBlurCenterX = 0.5F;
        this.radialBlurCenterY = 0.5F;
        this.rain = 0F;
        this.dust = 0F;
        this.lightLeak = 0F;
        this.lightLeakCenterX = 0F;
        this.lightLeakCenterY = 0.4F;
        this.heatStrength = 0F;
        this.heatSpeed = 0F;
        this.heatScale = 0F;
        this.time = 0F;
        this.pixelation = 0F;
        this.motionBlur = 0F;
        this.motionTrail = 0F;
    }
}
