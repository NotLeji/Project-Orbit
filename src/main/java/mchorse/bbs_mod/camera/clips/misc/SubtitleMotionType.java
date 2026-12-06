package mchorse.bbs_mod.camera.clips.misc;

/**
 * Continuous per-character motion effect modes for {@link SubtitleClip}.
 */
public enum SubtitleMotionType
{
    NONE("None"),
    WAVE("Wave"),
    SHAKE("Shake"),
    BOUNCE("Bounce");

    private final String label;


    public static SubtitleMotionType fromOrdinal(int ordinal)
    {
        SubtitleMotionType[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return NONE;
        }

        return values[ordinal];
    }


    SubtitleMotionType(String label)
    {
        this.label = label;
    }


    public String getLabel()
    {
        return this.label;
    }
}
