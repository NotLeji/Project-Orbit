package mchorse.bbs_mod.forms.forms.lights;

import mchorse.bbs_mod.forms.forms.lights.values.LightBarn;
import mchorse.bbs_mod.forms.forms.lights.values.LightFactories;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Area emitter light form (rectangle, disc, tube, or sphere).
 */
public class AreaLightForm extends LightForm
{
    public final ValueInt shape = new ValueInt("shape", Shape.RECT.ordinal(), 0, Shape.values().length - 1);
    public final ValueFloat width = new ValueFloat("width", 2F, 0.01F, 128F);
    public final ValueFloat height = new ValueFloat("height", 1F, 0.01F, 128F);
    public final ValueFloat thickness = new ValueFloat("thickness", 0.1F, 0.001F, 16F);
    public final ValueBoolean twoSided = new ValueBoolean("two_sided", false);
    public final ValueFloat spread = new ValueFloat("spread", 1F, 0.01F, 1F);
    public final BaseKeyframeFactoryValue<LightBarn> barn = LightFactories.barn();
    public final ValueBoolean showSource = new ValueBoolean("show_source", true);


    public AreaLightForm()
    {
        super();

        this.add(this.shape);
        this.add(this.width);
        this.add(this.height);
        this.add(this.thickness);
        this.add(this.twoSided);
        this.add(this.spread);
        this.add(this.barn);
        this.add(this.showSource);

        this.showSource.invisible();
    }


    /**
     * Returns the resolved emitter shape.
     */
    public Shape getShape()
    {
        return Shape.byIndex(this.shape.get());
    }


    /**
     * Returns emitter surface area in square blocks.
     */
    public float surfaceArea()
    {
        float w = this.width.get();

        switch (this.getShape())
        {
            case RECT:
                return w * this.height.get();

            case DISC:
                return (float) Math.PI * (w * 0.5F) * (w * 0.5F);

            case TUBE:
                return (float) Math.PI * this.thickness.get() * w;

            case SPHERE:
            default:
                return (float) Math.PI * w * w;
        }
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "area light";
    }


    @Override
    public String getFormId()
    {
        return "area_light";
    }


    /**
     * Area emitter geometries.
     */
    public enum Shape
    {
        RECT,
        DISC,
        TUBE,
        SPHERE;


        public static Shape byIndex(int index)
        {
            Shape[] values = values();

            return values[Math.max(0, Math.min(values.length - 1, index))];
        }
    }
}
