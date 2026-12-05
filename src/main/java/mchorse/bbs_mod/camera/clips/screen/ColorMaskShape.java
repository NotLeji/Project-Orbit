package mchorse.bbs_mod.camera.clips.screen;

/**
 * 2D screen-space mask shapes supported by {@link ColorClip}.
 */
public enum ColorMaskShape
{
    NONE("None", 0),
    ELLIPSE("Ellipse", 1),
    RECTANGLE("Rectangle", 2),
    LINEAR("Linear Gradient", 3),
    PATH("Pen / Bezier", 4);

    private final String label;
    private final int shaderId;


    public static ColorMaskShape fromName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return NONE;
        }

        for (ColorMaskShape shape : values())
        {
            if (shape.name().equalsIgnoreCase(name))
            {
                return shape;
            }
        }

        return NONE;
    }


    private ColorMaskShape(String label, int shaderId)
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
