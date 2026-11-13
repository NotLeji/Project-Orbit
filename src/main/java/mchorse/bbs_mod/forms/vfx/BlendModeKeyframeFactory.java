package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.IntegerKeyframeFactory;

/**
 * Keyframe factory for {@code blend_mode} that stores a {@link BlendMode} index and steps
 * discretely instead of tweening through intermediate indices.
 */
public class BlendModeKeyframeFactory extends IntegerKeyframeFactory
{
    @Override
    public Integer interpolate(Keyframe<Integer> preA, Keyframe<Integer> a, Keyframe<Integer> b, Keyframe<Integer> postB, IInterp interpolation, float x)
    {
        return a.getValue();
    }


    @Override
    public Integer interpolate(Integer preA, Integer a, Integer b, Integer postB, IInterp interpolation, float x)
    {
        return a;
    }
}
