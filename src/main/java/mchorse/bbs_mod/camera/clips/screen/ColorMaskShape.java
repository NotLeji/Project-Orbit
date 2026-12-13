package mchorse.bbs_mod.camera.clips.screen;

/**
 * Supported spatial mask shapes for {@link ColorClip} color grading.
 */
public enum ColorMaskShape
{
    NONE("None", 0),
    RECTANGLE("Rectangle", 1),
    ELLIPSE("Ellipse", 2),
    GRADIENT("Gradient", 3),
    POLYGON("Polygon", 4),
    BSPLINE("B-Spline", 5);

    private final String label;
    private final int id;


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


    ColorMaskShape(String label, int id)
    {
        this.label = label;
        this.id = id;
    }


    public String getLabel()
    {
        return this.label;
    }


    public int id()
    {
        return this.id;
    }


    public boolean isFreeform()
    {
        return this == POLYGON || this == BSPLINE;
    }
}
