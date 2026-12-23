package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.PoseKeyframeFactory;

/**
 * Distinct {@link PoseKeyframeFactory} instances for the smear, lines, and blend channels.
 */
public final class VfxPoseFactories
{
    public static final PoseKeyframeFactory SMEAR = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory LINES = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory BLEND = new PoseKeyframeFactory();
    public static final PoseKeyframeFactory FORM_SMEAR = new PoseKeyframeFactory();


    public static void register()
    {
        KeyframeFactories.FACTORIES.put("smear_frames", SMEAR);
        KeyframeFactories.FACTORIES.put("motion_lines", LINES);
        KeyframeFactories.FACTORIES.put("smear", FORM_SMEAR);
        KeyframeFactories.FACTORIES.put("xavin_smear", SMEAR);
        KeyframeFactories.FACTORIES.put("xavin_lines", LINES);
        KeyframeFactories.FACTORIES.put("blend", BLEND);
    }


    private VfxPoseFactories()
    {}
}
