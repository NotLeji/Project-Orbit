package mchorse.bbs_mod.forms.forms.lights.values;

/**
 * Schema descriptor for a single dial inside a grouped {@link LightStruct}.
 */
public final class LightField
{
    public final String key;
    public final float min;
    public final float max;
    public final boolean step;


    public LightField(String key, float min, float max)
    {
        this(key, min, max, false);
    }


    public LightField(String key, float min, float max, boolean step)
    {
        this.key = key;
        this.min = min;
        this.max = max;
        this.step = step;
    }


    /**
     * Clamps {@code value} to this field's configured range.
     */
    public float clamp(float value)
    {
        return value < this.min ? this.min : (value > this.max ? this.max : value);
    }
}
