package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Exposes {@code smear_frames} and {@code motion_lines} per-bone keyframe channels on
 * {@link mchorse.bbs_mod.forms.forms.ModelForm}.
 */
public interface IModelSmearChannels
{
    BaseKeyframeFactoryValue<Pose> smearPose();


    BaseKeyframeFactoryValue<Pose> linesPose();
}
