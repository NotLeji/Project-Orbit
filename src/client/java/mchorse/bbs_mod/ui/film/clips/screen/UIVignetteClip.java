package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link VignetteClip}.
 */
public class UIVignetteClip extends UIKeyframedScreenClip<VignetteClip>
{
    public UIColor color;
    public UITrackpad strength;
    public UITrackpad smoothness;


    public UIVignetteClip(VignetteClip clip, IUIClipsDelegate editor)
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
        return "vignette_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.color = this.color(this.clip.color);
        this.color.tooltip(IKey.raw("Color of the outer vignette ring"));

        this.strength = this.trackpad(this.clip.strengthBase).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.strength.tooltip(IKey.raw("Vignette darkness/opacity strength"));

        this.smoothness = this.trackpad(this.clip.smoothnessBase).limit(0D, 4D).values(0.05D, 0.01D, 0.2D);
        this.smoothness.tooltip(IKey.raw("Radial falloff feathering from screen edge toward center"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Vignette"),
            this.color,
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Smoothness"), this.smoothness)
        ));
        this.panels.add(this.section(IKey.raw("Keyframes (Strength & Smoothness)"), this.edit).tooltip(
            IKey.raw("Animate vignette darkness strength and radial smoothness")
        ));
    }
}
