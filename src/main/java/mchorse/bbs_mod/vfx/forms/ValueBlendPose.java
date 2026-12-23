package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone and whole-model blend pose channel value.
 */
public class ValueBlendPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueBlendPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.BLEND, value);
    }
}
