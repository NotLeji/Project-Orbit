package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Whole-form (transform-based) smear channel interface implemented by {@link mchorse.bbs_mod.forms.forms.Form}.
 */
public interface IFormSmear
{
    String SENTINEL = "form";


    Pose vfxFormSmearPose();
}
