package mchorse.bbs_mod.forms.forms.lights.values;

/**
 * Barn door trim flaps and edge softness for area lights.
 */
public class LightBarn extends LightStruct<LightBarn>
{
    private static final LightField[] SCHEMA =
    {
        new LightField("top", 0F, 1F),
        new LightField("bottom", 0F, 1F),
        new LightField("left", 0F, 1F),
        new LightField("right", 0F, 1F),
        new LightField("softness", 0F, 8F)
    };

    public float top;
    public float bottom;
    public float left;
    public float right;
    public float softness = 0.25F;


    @Override
    public LightField[] schema()
    {
        return SCHEMA;
    }


    @Override
    public float[] fields()
    {
        return new float[] {this.top, this.bottom, this.left, this.right, this.softness};
    }


    @Override
    public void setFields(float[] v)
    {
        this.top = SCHEMA[0].clamp(v[0]);
        this.bottom = SCHEMA[1].clamp(v[1]);
        this.left = SCHEMA[2].clamp(v[2]);
        this.right = SCHEMA[3].clamp(v[3]);
        this.softness = SCHEMA[4].clamp(v[4]);
    }


    @Override
    public LightBarn copy()
    {
        LightBarn copy = new LightBarn();

        copy.setFields(this.fields());

        return copy;
    }
}
