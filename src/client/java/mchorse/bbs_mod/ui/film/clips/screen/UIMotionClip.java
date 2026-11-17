package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.MotionClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section motion = new UIKeyframeSheet.Section("motion/main", IKey.raw("Motion"), Icons.FADING, 0x66aa44);

        return List.of(
            new TrackSpec(motion, "motion_blur", IKey.raw("Motion Blur"), 0x66aa44, Icons.FADING, this.clip.motionBlurChannel, null),
            new TrackSpec(motion, "motion_trail", IKey.raw("Motion Trail"), Colors.CYAN, Icons.TIME, this.clip.motionTrailChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.motionBlur = this.autoTrackpad(this.clip.motionBlur, 0D, this.clip.motionBlurChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.motionBlur.tooltip(IKey.raw("Directional camera rotation motion blur"));

        this.motionTrail = this.autoTrackpad(this.clip.motionTrail, 0D, this.clip.motionTrailChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.motionTrail.tooltip(IKey.raw("Previous-frame persistence accumulation trail"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection motion = this.section(
            IKey.raw("Motion"),
            UI.labelRow(IKey.raw("Motion Blur"), this.motionBlur),
            UI.labelRow(IKey.raw("Motion Trail"), this.motionTrail)
        );
        this.withResetMenu(motion, "Motion", this::resetAllValues);

        this.panels.add(motion);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate motion blur and motion trail over time")
        ));
        this.context((menu) -> menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll));
    }


    @Override
    protected void resetAllValues()
    {
        this.resetDouble(this.clip.motionBlur, 0D, this.clip.motionBlurChannel);
        this.resetDouble(this.clip.motionTrail, 0D, this.clip.motionTrailChannel);
    }
}
