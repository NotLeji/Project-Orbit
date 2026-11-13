package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Smear-frame settings attached to every {@link mchorse.bbs_mod.forms.forms.Form}.
 */
public class SmearProperties extends ValueGroup
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    public final ValueBoolean stretch = new ValueBoolean("stretch", false);
    public final ValueBoolean manual = new ValueBoolean("manual", false);
    public final ValueInt count = new ValueInt("count", 4);
    public final ValueFloat falloff = new ValueFloat("falloff", 0.6F, 0F, 1F);
    public final ValueFloat amount = new ValueFloat("amount", 1F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat minSpeed = new ValueFloat("min_speed", 0.03F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat manualX = new ValueFloat("manual_x", 0F);
    public final ValueFloat manualY = new ValueFloat("manual_y", 0F);
    public final ValueFloat manualZ = new ValueFloat("manual_z", 0F);


    public SmearProperties(String id)
    {
        super(id);

        this.add(this.enabled);
        this.add(this.stretch);
        this.add(this.manual);
        this.add(this.count);
        this.add(this.falloff);
        this.add(this.amount);
        this.add(this.minSpeed);
        this.add(this.manualX);
        this.add(this.manualY);
        this.add(this.manualZ);
    }
}
