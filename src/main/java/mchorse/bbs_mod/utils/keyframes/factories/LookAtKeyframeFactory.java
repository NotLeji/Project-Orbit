package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.LookAtTarget;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * Keyframe factory interpolating live look-at target switches and blend weights.
 */
public class LookAtKeyframeFactory implements IKeyframeFactory<LookAtTarget>
{
    @Override
    public LookAtTarget fromData(BaseType data)
    {
        LookAtTarget target = new LookAtTarget();

        if (data.isMap())
        {
            target.fromData(data.asMap());
        }

        return target;
    }


    @Override
    public BaseType toData(LookAtTarget value)
    {
        return value.toData();
    }


    @Override
    public LookAtTarget createEmpty()
    {
        return new LookAtTarget();
    }


    @Override
    public LookAtTarget copy(LookAtTarget value)
    {
        LookAtTarget copy = value.copy();

        copy.previous = value.previous == null ? null : value.previous.copy();
        copy.blend = value.blend;

        return copy;
    }


    @Override
    public LookAtTarget interpolate(LookAtTarget preA, LookAtTarget a, LookAtTarget b, LookAtTarget postB, IInterp interpolation, float x)
    {
        if (a.hasSameTarget(b))
        {
            LookAtTarget result = b.copy();

            result.weight = MathUtils.clamp(interpolation.interpolate(a.weight, b.weight, x), 0D, 1D);
            result.pitch = x < 0.5F ? a.pitch : b.pitch;

            return result;
        }

        if (a.hasTarget() && !b.hasTarget())
        {
            LookAtTarget result = a.copy();

            result.weight = MathUtils.clamp(interpolation.interpolate(a.weight, 0D, x), 0D, 1D);

            return result;
        }

        if (!a.hasTarget() && b.hasTarget())
        {
            LookAtTarget result = b.copy();

            result.weight = MathUtils.clamp(interpolation.interpolate(0D, b.weight, x), 0D, 1D);

            return result;
        }

        LookAtTarget result = b.copy();

        result.previous = a.copy();
        result.blend = (float) MathUtils.clamp(interpolation.interpolate(0F, 1F, x), 0D, 1D);

        return result;
    }
}
