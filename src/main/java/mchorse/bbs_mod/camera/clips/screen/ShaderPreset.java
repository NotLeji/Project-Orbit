package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Built-in post-processing shader presets (and custom {@code .fsh} file mode) for {@link ShaderClip}.
 */
public enum ShaderPreset
{
    DEEP_GLOW("Deep Glow (Bloom)", "Threshold", "Radius", "Exposure", "Soft Knee", 0.65D, 1.0D, 1.4D, 0.35D, Colors.WHITE, Colors.A100),
    SOBEL_OUTLINE("Sobel Outline", "Edge Thresh", "Thickness", "Scene Dim", "Edge Boost", 0.22D, 1.2D, 0.0D, 1.5D, Colors.WHITE, Colors.A100),
    GLITCH_RGB("Glitch RGB", "Block Size", "RGB Split", "Jitter Rate", "Scan Noise", 24.0D, 0.35D, 12.0D, 0.2D, Colors.WHITE, Colors.A100),
    CRT_SCANLINE("CRT Scanline", "Scanlines", "Curvature", "Phosphor", "Vignette", 320.0D, 0.12D, 0.30D, 0.25D, Colors.WHITE, Colors.A100),
    THERMAL_VISION("Thermal Vision", "Contrast", "Noise", "Shift", "Edge Heat", 1.2D, 0.08D, 0.0D, 0.25D, Colors.WHITE, Colors.A100),
    NEGATIVE_INVERT("Negative Invert", "Hue Shift", "Saturation", "Contrast", "Tint Mix", 0.0D, 1.0D, 1.15D, 0.0D, Colors.WHITE, Colors.A100),
    SHOCKWAVE_RIPPLE("Shockwave Ripple", "Radius", "Ring Width", "Refraction", "Chromatic", 0.35D, 0.12D, 0.08D, 0.25D, Colors.WHITE, Colors.A100),
    CRIMSON_FLASH("Crimson Flash", "Threshold", "Contrast", "Flash Glow", "Edge Ink", 0.44D, 10.0D, 0.35D, 0.80D, 0xFFFF1A3C, 0xFF0A0004),
    ELECTRIC_CYAN("Electric Cyan", "Threshold", "Contrast", "Chromatic", "Edge Glow", 0.46D, 9.5D, 0.30D, 0.75D, 0xFF2BF2FF, 0xFF020914),
    SOLAR_BURN("Solar Burn", "Threshold", "Contrast", "Burn Flare", "Radial Zoom", 0.38D, 8.5D, 0.45D, 0.08D, 0xFFFFC840, 0xFF140500),
    CUSTOM_FILE("Custom (.fsh)", "Param 1", "Param 2", "Param 3", "Param 4", 0.5D, 0.5D, 0.5D, 0.5D, Colors.WHITE, Colors.A100);

    private final String label;
    public final String param1Label;
    public final String param2Label;
    public final String param3Label;
    public final String param4Label;
    public final double defaultParam1;
    public final double defaultParam2;
    public final double defaultParam3;
    public final double defaultParam4;
    public final int defaultColor1;
    public final int defaultColor2;


    public static ShaderPreset fromOrdinal(int ordinal)
    {
        ShaderPreset[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return DEEP_GLOW;
        }

        return values[ordinal];
    }


    ShaderPreset(String label, String param1Label, String param2Label, String param3Label, String param4Label,
        double defaultParam1, double defaultParam2, double defaultParam3, double defaultParam4,
        int defaultColor1, int defaultColor2)
    {
        this.label = label;
        this.param1Label = param1Label;
        this.param2Label = param2Label;
        this.param3Label = param3Label;
        this.param4Label = param4Label;
        this.defaultParam1 = defaultParam1;
        this.defaultParam2 = defaultParam2;
        this.defaultParam3 = defaultParam3;
        this.defaultParam4 = defaultParam4;
        this.defaultColor1 = defaultColor1;
        this.defaultColor2 = defaultColor2;
    }


    public String getLabel()
    {
        return this.label;
    }
}
