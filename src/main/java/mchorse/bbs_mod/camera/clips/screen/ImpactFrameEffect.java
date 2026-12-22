package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Data carrier for anime/sakuga impact frame post-processing parameters.
 */
public class ImpactFrameEffect implements LayeredEffect
{
    public static final int MODE_DUOTONE = 0;
    public static final int MODE_OVERLAY = 1;
    public static final int MODE_INVERT = 2;

    public int layer;
    public int renderOrder;
    public int mode = MODE_DUOTONE;
    public float threshold = 0.48F;
    public float contrast = 10F;
    public float invert = 0F;
    public int shadowColor = Colors.A100;
    public int highlightColor = Colors.WHITE;
    public int flashColor = 0x00FFFFFF;
    public float radialLines = 0.55F;
    public float radialDensity = 72F;
    public float radialZoom = 0.05F;
    public float centerX = 0.5F;
    public float centerY = 0.5F;
    public float edgeStrength = 0.65F;
    public float chromaticBurst = 0.08F;
    public float opacity = 1F;
    public float time = 0F;
    public float seed = 1F;


    public void reset()
    {
        this.layer = 0;
        this.renderOrder = 0;
        this.mode = MODE_DUOTONE;
        this.threshold = 0.48F;
        this.contrast = 10F;
        this.invert = 0F;
        this.shadowColor = Colors.A100;
        this.highlightColor = Colors.WHITE;
        this.flashColor = 0x00FFFFFF;
        this.radialLines = 0.55F;
        this.radialDensity = 72F;
        this.radialZoom = 0.05F;
        this.centerX = 0.5F;
        this.centerY = 0.5F;
        this.edgeStrength = 0.65F;
        this.chromaticBurst = 0.08F;
        this.opacity = 1F;
        this.time = 0F;
        this.seed = 1F;
    }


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
}
