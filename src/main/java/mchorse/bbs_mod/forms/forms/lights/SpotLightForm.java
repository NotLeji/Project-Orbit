package mchorse.bbs_mod.forms.forms.lights;

import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Directed conical spotlight form.
 */
public class SpotLightForm extends LightForm
{
    public final ValueFloat angle = new ValueFloat("angle", 45F, 1F, 179F);
    public final ValueFloat innerAngle = new ValueFloat("inner_angle", 30F, 0F, 179F);
    public final ValueFloat sourceRadius = new ValueFloat("source_radius", 0.25F, 0F, 16F);


    public SpotLightForm()
    {
        super();

        this.add(this.angle);
        this.add(this.innerAngle);
        this.add(this.sourceRadius);
    }


    /**
     * Returns inner cone angle clamped below the outer angle.
     */
    public float effectiveInnerAngle()
    {
        return Math.min(this.innerAngle.get(), this.angle.get());
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "spot light";
    }


    @Override
    public String getFormId()
    {
        return "spot_light";
    }
}
