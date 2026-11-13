package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.utils.keyframes.factories.PoseKeyframeFactory;

/**
 * Distinct {@link PoseKeyframeFactory} instances for smear / lines / blend channels so each gets
 * its own UI keyframe editor while serializing identically to a {@code Pose}.
 */
public final class VfxPoseFactories
{
    public static final PoseKeyframeFactory SMEAR = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory LINES = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory BLEND = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory FORM_SMEAR = new PoseKeyframeFactory();


    private VfxPoseFactories()
    {}
}
