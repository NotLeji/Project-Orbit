package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone pose value backed by {@link VfxPoseFactories#BLEND}.
 */
public class ValueBlendPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueBlendPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.BLEND, value);
    }
}
