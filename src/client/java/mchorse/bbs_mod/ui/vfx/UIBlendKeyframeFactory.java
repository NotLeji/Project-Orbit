package mchorse.bbs_mod.ui.vfx;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Keyframe editor for the {@code blend} channel: whole-model and per-bone blend controls.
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

        this.poseEditor.setLayoutMode(UIPoseEditor.LayoutMode.BLEND);
        this.poseEditor.syncBlend();
    }
}
