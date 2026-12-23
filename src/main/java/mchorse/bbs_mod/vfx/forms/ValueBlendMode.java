package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseValueNumber;
import mchorse.bbs_mod.utils.MathUtils;

/**
 * Form value for a {@link BlendMode} index backed by {@link VfxKeyframeFactories#BLEND_MODE}.
 */
public class ValueBlendMode extends BaseValueNumber<Integer>
{
    public ValueBlendMode(String id, int defaultValue, int min, int max)
    {
        super(id, VfxKeyframeFactories.BLEND_MODE, defaultValue, min, max);
    }


    @Override
    protected Integer clamp(Integer value)
    {
        return MathUtils.clamp(value, this.min, this.max);
    }


    @Override
    public void setNumber(double value)
    {
        this.set((int) Math.round(value));
    }
}
