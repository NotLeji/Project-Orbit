package mchorse.bbs_mod.camera.clips.screen;

/**
 * Boolean compositing modes for combining multiple masks on a {@link ColorClip}.
 */
public enum ColorMaskBlendMode
{
    ADD("Add", 0),
    SUBTRACT("Subtract", 1),
    INTERSECT("Intersect", 2);

    private final String label;
    private final int shaderId;


    public static ColorMaskBlendMode fromName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return ADD;
        }

        for (ColorMaskBlendMode mode : values())
        {
            if (mode.name().equalsIgnoreCase(name))
            {
                return mode;
            }
        }

        return ADD;
    }


    private ColorMaskBlendMode(String label, int shaderId)
    {
        this.label = label;
        this.shaderId = shaderId;
    }


    public String getLabel()
    {
        return this.label;
    }


    public int getShaderId()
    {
        return this.shaderId;
    }
}
