package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Exposes the {@code smear_frames} and {@code motion_lines} pose channels on {@link mchorse.bbs_mod.forms.forms.ModelForm}.
 */
public interface IModelSmearChannels
{
    BaseKeyframeFactoryValue<Pose> vfxSmearPose();


    BaseKeyframeFactoryValue<Pose> vfxLinesPose();
}
