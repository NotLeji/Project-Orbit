package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.IntegerKeyframeFactory;

/**
 * Keyframe factory for the {@code blend_mode} channel: stores an int (a {@link BlendMode} index)
 * and interpolates as a step so discrete modes never flash intermediate indices.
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
