package mchorse.bbs_mod.forms.forms.lights;

import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Omnidirectional point lamp form.
 */
public class PointLightForm extends LightForm
{
    public final ValueFloat sourceRadius = new ValueFloat("source_radius", 0.25F, 0F, 16F);


    public PointLightForm()
    {
        super();

        this.add(this.sourceRadius);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "point light";
    }


    @Override
    public String getFormId()
    {
        return "point_light";
    }
}
