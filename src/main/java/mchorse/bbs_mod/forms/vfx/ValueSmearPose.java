package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone pose value backed by {@link VfxPoseFactories#SMEAR} for {@code smear_frames}.
 */
public class ValueSmearPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueSmearPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.SMEAR, value);
    }
}
