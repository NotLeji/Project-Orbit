package mchorse.bbs_mod.forms.forms.lights.values;

/**
 * Two-tone cel/toon shading parameters for a light.
 */
public class LightToon extends LightStruct<LightToon>
{
    private static final LightField[] SCHEMA =
    {
        new LightField("enabled", 0F, 1F, true),
        new LightField("softness", 0F, 0.5F),
        new LightField("shadow_tint", 0F, 1F),
        new LightField("shadow_level", 0F, 1F)
    };

    public boolean enabled;
    public float softness = 0.03F;
    public float shadowTint = 0.6F;
    public float shadowLevel = 0.22F;


    @Override
    public LightField[] schema()
    {
        return SCHEMA;
    }


    @Override
    public float[] fields()
    {
        return new float[] {flag(this.enabled), this.softness, this.shadowTint, this.shadowLevel};
    }


    @Override
    public void setFields(float[] v)
    {
        this.enabled = flag(v[0]);
        this.softness = SCHEMA[1].clamp(v[1]);
        this.shadowTint = SCHEMA[2].clamp(v[2]);
        this.shadowLevel = SCHEMA[3].clamp(v[3]);
    }


    @Override
    public LightToon copy()
    {
        LightToon copy = new LightToon();

        copy.setFields(this.fields());

        return copy;
    }
}
