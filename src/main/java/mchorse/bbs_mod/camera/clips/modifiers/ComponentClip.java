package mchorse.bbs_mod.camera.clips.modifiers;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.ClipContext;

public abstract class ComponentClip extends CameraClip
{
    /**
     * Active value that uses only 7 bits for determining which components
     * should be processed.
     */
    public final ValueInt active = new ValueInt("active", 0, 0, 0b11111111);

    public ComponentClip()
    {
        super();

        this.add(this.active);
    }

    /**
     * Whether current given bit is 1 
     */
    public boolean isActive(int bit)
    {
        return (this.active.get() >> bit & 1) == 1;
    }

    /**
     * Whether an underlying camera clip has already written a base position for this frame.
     */
    protected boolean hasBaseClip(ClipContext context)
    {
        return context.count > 0 || (this.layer.get() > 0 && context.applyUnderneath(context.ticks, context.transition, new Position()));
    }
}