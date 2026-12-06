package mchorse.bbs_mod.camera.clips.misc;

/**
 * Entrance and exit transition modes for {@link SubtitleClip}.
 */
public enum SubtitleTransitionType
{
    NONE("None"),
    FADE("Fade"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    TYPEWRITER("Typewriter"),
    BLUR_FOCUS("Blur / Focus"),
    BOUNCE("Bounce");

    private final String label;


    public static SubtitleTransitionType fromOrdinal(int ordinal)
    {
        SubtitleTransitionType[] values = values();

        if (ordinal < 0 || ordinal >= values.length)
        {
            return NONE;
        }

        return values[ordinal];
    }


    SubtitleTransitionType(String label)
    {
        this.label = label;
    }


    public String getLabel()
    {
        return this.label;
    }
}
