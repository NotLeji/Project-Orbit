package mchorse.bbs_mod.camera.clips.screen;

/**
 * Built-in post-processing shader presets (and custom {@code .fsh} file mode) for {@link ShaderClip}.
 */
public enum ShaderPreset
{
    DEEP_GLOW("Deep Glow (Bloom)", "Threshold", "Radius", "Exposure", "Soft Knee", 0.65D, 1.0D, 1.4D, 0.35D),
    SOBEL_OUTLINE("Sobel Outline", "Edge Thresh", "Thickness", "Scene Dim", "Edge Boost", 0.22D, 1.2D, 0.0D, 1.5D),
    GLITCH_RGB("Glitch RGB", "Block Size", "RGB Split", "Jitter Rate", "Scan Noise", 24.0D, 0.35D, 12.0D, 0.2D),
    CRT_SCANLINE("CRT Scanline", "Scanlines", "Curvature", "Phosphor", "Vignette", 320.0D, 0.12D, 0.30D, 0.25D),
    THERMAL_VISION("Thermal Vision", "Contrast", "Noise", "Shift", "Edge Heat", 1.2D, 0.08D, 0.0D, 0.25D),
    NEGATIVE_INVERT("Negative Invert", "Hue Shift", "Saturation", "Contrast", "Tint Mix", 0.0D, 1.0D, 1.15D, 0.0D),
    SHOCKWAVE_RIPPLE("Shockwave Ripple", "Radius", "Ring Width", "Refraction", "Chromatic", 0.35D, 0.12D, 0.08D, 0.25D),
    CUSTOM_FILE("Custom (.fsh)", "Param 1", "Param 2", "Param 3", "Param 4", 0.5D, 0.5D, 0.5D, 0.5D);

    private final String label;
    public final String param1Label;
    public final String param2Label;
    public final String param3Label;
    public final String param4Label;
    public final double defaultParam1;
    public final double defaultParam2;
    public final double defaultParam3;
    public final double defaultParam4;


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
        double defaultParam1, double defaultParam2, double defaultParam3, double defaultParam4)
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
    }


    public String getLabel()
    {
        return this.label;
    }
}
