package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Whole-form smear pose channel value for non-model forms.
 */
public class ValueFormSmearPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueFormSmearPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.FORM_SMEAR, value);
    }
}
