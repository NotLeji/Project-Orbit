package mchorse.bbs_mod.camera.clips.misc;

/**
 * 3D motion-tracking target modes for {@link SubtitleClip}.
 */
public enum SubtitleTrackMode
{
    ACTOR("Actor / Bone"),
    WORLD_POINT("World Point");

    private final String label;


    public static SubtitleTrackMode fromOrdinal(int ordinal)
    {
        SubtitleTrackMode[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return ACTOR;
        }

        return values[ordinal];
    }


    SubtitleTrackMode(String label)
    {
        this.label = label;
    }


    public String getLabel()
    {
        return this.label;
    }
}
