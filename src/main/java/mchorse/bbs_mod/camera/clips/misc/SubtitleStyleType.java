package mchorse.bbs_mod.camera.clips.misc;

/**
 * Fragment-shader text styling modes for {@link SubtitleClip}.
 */
public enum SubtitleStyleType
{
    NONE("None"),
    GLITCH("Glitch"),
    NEON("Neon"),
    DISTORTION("Distortion");

    private final String label;


    public static SubtitleStyleType fromOrdinal(int ordinal)
    {
        SubtitleStyleType[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return NONE;
        }

        return values[ordinal];
    }


    SubtitleStyleType(String label)
    {
        this.label = label;
    }


    public String getLabel()
    {
        return this.label;
    }
}
