package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Per-bone motion-lines pose channel value.
 */
public class ValueLinesPose extends BaseKeyframeFactoryValue<Pose>
{
    public ValueLinesPose(String id, Pose value)
    {
        super(id, VfxPoseFactories.LINES, value);
    }
}
