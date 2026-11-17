package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.MotionClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link MotionClip}.
 */
public class UIMotionClip extends UIKeyframedScreenClip<MotionClip>
{
    public UITrackpad motionBlur;
    public UITrackpad motionTrail;


    public UIMotionClip(MotionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected KeyframeChannel<?>[] getKeyframeChannels()
    {
        return this.clip.channels;
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "motion_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.motionBlur = this.trackpad(this.clip.motionBlur).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.motionBlur.tooltip(IKey.raw("Directional camera rotation motion blur"));

        this.motionTrail = this.trackpad(this.clip.motionTrail).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.motionTrail.tooltip(IKey.raw("Previous-frame persistence accumulation trail"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Motion"),
            UI.labelRow(IKey.raw("Motion Blur"), this.motionBlur),
            UI.labelRow(IKey.raw("Motion Trail"), this.motionTrail)
        ));
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate motion blur and motion trail over time")
        ));
    }
}
