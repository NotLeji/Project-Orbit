package mchorse.bbs_mod.forms.forms.lights.values;

/**
 * Surface response dials: silhouette rim, grazing sheen, translucency, and inked outline.
 */
public class LightStyle extends LightStruct<LightStyle>
{
    private static final LightField[] SCHEMA =
    {
        new LightField("rim", 0F, 2F),
        new LightField("rim_width", 0F, 1F),
        new LightField("sheen", 0F, 2F),
        new LightField("translucency", 0F, 1F),
        new LightField("outline", 0F, Float.MAX_VALUE),
        new LightField("outline_width", 1F, 4F),
        new LightField("outline_blur", 0F, 1F),
        new LightField("outline_inner", 0F, Float.MAX_VALUE),
        new LightField("outline_target", 0F, 2F),
        new LightField("outline_blend", 0F, 2F)
    };

    public float rim;
    public float rimWidth = 0.35F;
    public float sheen = 1F;
    public float translucency;
    public float outline;
    public float outlineWidth = 2F;
    public float outlineBlur = 0.3F;
    public float outlineInner;
    public int outlineTarget;
    public int outlineBlend;


    @Override
    public LightField[] schema()
    {
        return SCHEMA;
    }


    @Override
    public float[] fields()
    {
        return new float[] {this.rim, this.rimWidth, this.sheen, this.translucency,
            this.outline, this.outlineWidth, this.outlineBlur, this.outlineInner, this.outlineTarget,
            this.outlineBlend};
    }


    @Override
    public void setFields(float[] v)
    {
        this.rim = SCHEMA[0].clamp(v[0]);
        this.rimWidth = SCHEMA[1].clamp(v[1]);
        this.sheen = SCHEMA[2].clamp(v[2]);
        this.translucency = SCHEMA[3].clamp(v[3]);
        this.outline = SCHEMA[4].clamp(v[4]);
        this.outlineWidth = SCHEMA[5].clamp(v[5]);
        this.outlineBlur = SCHEMA[6].clamp(v[6]);

        /* Length-guarded for presets or older serialized data carrying fewer dials. */
        if (v.length > 7)
        {
            this.outlineInner = SCHEMA[7].clamp(v[7]);
        }

        if (v.length > 8)
        {
            this.outlineTarget = (int) SCHEMA[8].clamp(v[8]);
        }

        if (v.length > 9)
        {
            this.outlineBlend = (int) SCHEMA[9].clamp(v[9]);
        }
    }


    @Override
    public LightStyle copy()
    {
        LightStyle copy = new LightStyle();

        copy.setFields(this.fields());

        return copy;
    }
}
