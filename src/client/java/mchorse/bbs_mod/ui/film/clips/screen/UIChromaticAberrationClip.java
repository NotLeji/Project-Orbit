package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ChromaticAberrationClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link ChromaticAberrationClip}.
 */
public class UIChromaticAberrationClip extends UIKeyframedScreenClip<ChromaticAberrationClip>
{
    public UITrackpad strength;
    public UIPointModule center;


    public UIChromaticAberrationClip(ChromaticAberrationClip clip, IUIClipsDelegate editor)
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
        return "chromatic_aberration_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.strength = this.trackpad(this.clip.strength).limit(-10D, 10D).values(0.05D, 0.01D, 0.2D);
        this.strength.tooltip(IKey.raw("RGB chromatic aberration edge split strength"));

        this.center = this.bind(
            new UIPointModule(this.editor, IKey.raw("Chromatic Center")).only2d().contextMenu(),
            () -> this.center.fill(this.clip.center)
        );
        this.center.x.values(0.01D, 0.001D, 0.05D);
        this.center.y.values(0.01D, 0.001D, 0.05D);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Chromatic Aberration"),
            UI.labelRow(IKey.raw("Strength"), this.strength)
        ));
        this.panels.add(this.center);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate chromatic aberration strength and optical center")
        ));
    }
}
