package mchorse.bbs_mod.camera.clips.screen;

/**
 * Built-in Premiere Lumetri-inspired color look presets blended on CPU into {@link ColorEffect}.
 */
public enum LookPreset
{
    NONE("None", 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F),
    WARM_VINTAGE("Warm Vintage", 0.35F, 0.05F, 0.08F, -0.10F, 0.15F, 0.30F, 0.08F, 0.02F, -0.05F, 0.12F, 0.06F, -0.06F),
    TEAL_ORANGE("Teal & Orange", 0.15F, 0F, 0.22F, -0.05F, 0.25F, 0.05F, -0.18F, 0.02F, 0.16F, 0.18F, 0.06F, -0.09F),
    CINEMATIC_MOODY("Cinematic Moody", -0.15F, -0.05F, 0.28F, -0.30F, 0.10F, 0.18F, -0.06F, -0.02F, 0.08F, 0.04F, 0.04F, -0.02F),
    BLEACH_BYPASS("Bleach Bypass", -0.10F, 0F, 0.45F, -0.55F, -0.20F, 0.05F, -0.04F, -0.02F, 0.04F, 0.06F, 0.05F, -0.03F),
    NOIR_BW("Noir B&W", 0F, 0F, 0.35F, -1F, 0F, 0.08F, 0F, 0F, 0F, 0F, 0F, 0F),
    PASTEL_FILM("Pastel Film", 0.20F, 0.08F, -0.15F, -0.18F, 0.20F, 0.45F, 0.06F, 0.02F, 0.08F, 0.10F, 0.08F, -0.05F);

    private final String label;
    private final float temperature;
    private final float tint;
    private final float contrast;
    private final float saturation;
    private final float vibrance;
    private final float fadedFilm;
    private final float shadowR;
    private final float shadowG;
    private final float shadowB;
    private final float highlightR;
    private final float highlightG;
    private final float highlightB;


    public static LookPreset fromName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return NONE;
        }

        for (LookPreset preset : values())
        {
            if (preset.name().equalsIgnoreCase(name))
            {
                return preset;
            }
        }

        return NONE;
    }


    private LookPreset(
        String label,
        float temperature,
        float tint,
        float contrast,
        float saturation,
        float vibrance,
        float fadedFilm,
        float shadowR,
        float shadowG,
        float shadowB,
        float highlightR,
        float highlightG,
        float highlightB
    )
    {
        this.label = label;
        this.temperature = temperature;
        this.tint = tint;
        this.contrast = contrast;
        this.saturation = saturation;
        this.vibrance = vibrance;
        this.fadedFilm = fadedFilm;
        this.shadowR = shadowR;
        this.shadowG = shadowG;
        this.shadowB = shadowB;
        this.highlightR = highlightR;
        this.highlightG = highlightG;
        this.highlightB = highlightB;
    }


    public String getLabel()
    {
        return this.label;
    }


    public void apply(ColorEffect effect, float intensity)
    {
        if (this == NONE || Math.abs(intensity) <= 1.0e-5F)
        {
            return;
        }

        effect.temperature += this.temperature * intensity;
        effect.tint += this.tint * intensity;
        effect.contrast += this.contrast * intensity;
        effect.saturation += this.saturation * intensity;
        effect.vibrance += this.vibrance * intensity;
        effect.fadedFilm += this.fadedFilm * intensity;
        effect.shadowTintR += this.shadowR * intensity;
        effect.shadowTintG += this.shadowG * intensity;
        effect.shadowTintB += this.shadowB * intensity;
        effect.highlightTintR += this.highlightR * intensity;
        effect.highlightTintG += this.highlightG * intensity;
        effect.highlightTintB += this.highlightB * intensity;
    }
}
