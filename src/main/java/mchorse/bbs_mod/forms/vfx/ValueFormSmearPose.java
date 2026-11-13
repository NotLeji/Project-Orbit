package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Whole-form smear keyframe channel ({@code smear}) for non-model forms, backed by
 * {@link VfxPoseFactories#FORM_SMEAR}.
 */
public class ValueFormSmearPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueFormSmearPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.FORM_SMEAR, value);
    }
}
