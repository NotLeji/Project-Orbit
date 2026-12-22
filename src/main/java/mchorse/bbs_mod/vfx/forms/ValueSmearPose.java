package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone smear pose channel value.
 */
public class ValueSmearPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueSmearPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.SMEAR, value);
    }
}
