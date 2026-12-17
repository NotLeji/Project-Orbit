package mchorse.bbs_mod.camera.clips.screen;

/**
 * Curated anime/sakuga presets for {@link ImpactFrameClip}.
 */
public enum ImpactFramePreset
{
    CLASSIC_BW("Classic B&W", ImpactFrameEffect.MODE_DUOTONE, 0.48D, 10D, 0D, 0xFF000000, 0xFFFFFFFF, 0x00FFFFFF, 0.55D, 72D, 0.05D, 0.65D, 0.08D, 1D),
    INVERTED_NEGATIVE("Inverted Negative", ImpactFrameEffect.MODE_INVERT, 0.50D, 8D, 1D, 0xFF000000, 0xFFFFFFFF, 0x20FFFFFF, 0.45D, 64D, 0.06D, 0.55D, 0.15D, 1D),
    CRIMSON_FLASH("Crimson Flash", ImpactFrameEffect.MODE_DUOTONE, 0.44D, 12D, 0D, 0xFF0A0004, 0xFFFF1A3C, 0x30FF2A40, 0.70D, 84D, 0.08D, 0.80D, 0.22D, 1D),
    MANGA_SPEEDLINES("Manga Speedlines", ImpactFrameEffect.MODE_OVERLAY, 0.50D, 4D, 0D, 0xFF000000, 0xFFFFFFFF, 0x00FFFFFF, 0.85D, 110D, 0.04D, 1.10D, 0.05D, 1D),
    ELECTRIC_CYAN("Electric Cyan", ImpactFrameEffect.MODE_DUOTONE, 0.46D, 11D, 0D, 0xFF020914, 0xFF2BF2FF, 0x2840F4FF, 0.65D, 90D, 0.07D, 0.75D, 0.30D, 1D),
    SOLAR_BURN("Solar Burn", ImpactFrameEffect.MODE_DUOTONE, 0.38D, 9D, 0D, 0xFF140500, 0xFFFFC840, 0x55FFF2C0, 0.60D, 60D, 0.10D, 0.50D, 0.18D, 1D),
    CUSTOM("Custom", ImpactFrameEffect.MODE_DUOTONE, 0.48D, 10D, 0D, 0xFF000000, 0xFFFFFFFF, 0x00FFFFFF, 0.55D, 72D, 0.05D, 0.65D, 0.08D, 1D);

    private final String label;
    public final int mode;
    public final double threshold;
    public final double contrast;
    public final double invert;
    public final int shadowColor;
    public final int highlightColor;
    public final int flashColor;
    public final double radialLines;
    public final double radialDensity;
    public final double radialZoom;
    public final double edgeStrength;
    public final double chromaticBurst;
    public final double opacity;


    public static ImpactFramePreset fromOrdinal(int ordinal)
    {
        ImpactFramePreset[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return CLASSIC_BW;
        }

        return values[ordinal];
    }


    ImpactFramePreset(String label, int mode, double threshold, double contrast, double invert,
        int shadowColor, int highlightColor, int flashColor,
        double radialLines, double radialDensity, double radialZoom,
        double edgeStrength, double chromaticBurst, double opacity)
    {
        this.label = label;
        this.mode = mode;
        this.threshold = threshold;
        this.contrast = contrast;
        this.invert = invert;
        this.shadowColor = shadowColor;
        this.highlightColor = highlightColor;
        this.flashColor = flashColor;
        this.radialLines = radialLines;
        this.radialDensity = radialDensity;
        this.radialZoom = radialZoom;
        this.edgeStrength = edgeStrength;
        this.chromaticBurst = chromaticBurst;
        this.opacity = opacity;
    }


    public String getLabel()
    {
        return this.label;
    }
}
