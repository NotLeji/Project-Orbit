package mchorse.bbs_mod.forms.forms.lights.values;

/**
 * Volumetric beam, haze, dust motes, dispersion prism, and bounce parameters for a light.
 */
public class LightAir extends LightStruct<LightAir>
{
    private static final LightField[] SCHEMA =
    {
        new LightField("beam", 0F, Float.MAX_VALUE),
        new LightField("haze", 0F, Float.MAX_VALUE),
        new LightField("dust", 0F, 1F),
        new LightField("dust_size", 0.1F, 8F),
        new LightField("prism", 0F, 1F),
        new LightField("prism_scale", 0.1F, 4F),
        new LightField("bounce", 0F, 1F)
    };

    public float beam = 1F;
    public float haze;
    public float dust;
    public float dustSize = 1F;
    public float prism;
    public float prismScale = 1F;
    public float bounce;


    @Override
    public LightField[] schema()
    {
        return SCHEMA;
    }


    @Override
    public float[] fields()
    {
        return new float[] {this.beam, this.haze, this.dust, this.dustSize, this.prism, this.prismScale, this.bounce};
    }


    @Override
    public void setFields(float[] v)
    {
        this.beam = SCHEMA[0].clamp(v[0]);
        this.haze = SCHEMA[1].clamp(v[1]);
        this.dust = SCHEMA[2].clamp(v[2]);
        this.dustSize = SCHEMA[3].clamp(v[3]);
        this.prism = SCHEMA[4].clamp(v[4]);
        this.prismScale = SCHEMA[5].clamp(v[5]);
        this.bounce = SCHEMA[6].clamp(v[6]);
    }


    @Override
    public LightAir copy()
    {
        LightAir copy = new LightAir();

        copy.setFields(this.fields());

        return copy;
    }
}
