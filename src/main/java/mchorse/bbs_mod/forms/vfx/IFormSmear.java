package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Whole-form (transform-based) smear channel exposed by non-model forms.
 */
public interface IFormSmear
{
    String SENTINEL = "form";


    Pose formSmearPose();
}
