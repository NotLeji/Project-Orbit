package mchorse.bbs_mod.forms.vfx;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone pose value backed by {@link VfxPoseFactories#LINES} for {@code motion_lines}.
 */
public class ValueLinesPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueLinesPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.LINES, value);
    }
}
