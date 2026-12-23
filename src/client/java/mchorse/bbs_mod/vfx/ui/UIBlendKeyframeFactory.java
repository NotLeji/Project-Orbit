package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Keyframe editor for the {@code blend} channel across all form types.
 */
public class UIBlendKeyframeFactory extends UIPoseKeyframeFactory
{
    public UIBlendKeyframeFactory(Keyframe<Pose> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        if (this.poseEditor.getPose() == null)
        {
            this.poseEditor.setPose(keyframe.getValue(), "");
        }

        if (this.poseEditor instanceof IBlendPoseEditor blendEditor)
        {
            blendEditor.vfxSyncBlend();
        }
    }
}
