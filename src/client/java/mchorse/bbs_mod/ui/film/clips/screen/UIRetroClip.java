package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.RetroClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link RetroClip}.
 */
public class UIRetroClip extends UIKeyframedScreenClip<RetroClip>
{
    public UITrackpad vintage;
    public UITrackpad vhs;
    public UITrackpad pixelation;
    public UITrackpad grainStrength;
    public UITrackpad grainSize;


    public UIRetroClip(RetroClip clip, IUIClipsDelegate editor)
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
        return "retro_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.vintage = this.trackpad(this.clip.vintage).limit(-10D, 10D).values(0.05D, 0.01D, 0.2D);
        this.vintage.tooltip(IKey.raw("Vintage film flicker and vertical scratches"));

        this.vhs = this.trackpad(this.clip.vhs).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.vhs.tooltip(IKey.raw("VHS scanlines, horizontal glitching, and static"));

        this.pixelation = this.trackpad(this.clip.pixelation).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.pixelation.tooltip(IKey.raw("Screen pixelation blockiness"));

        this.grainStrength = this.trackpad(this.clip.grainStrength).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.grainStrength.tooltip(IKey.raw("Film grain noise intensity"));

        this.grainSize = this.trackpad(this.clip.grainSize).limit(0.25D, 10D).values(0.1D, 0.05D, 0.5D);
        this.grainSize.tooltip(IKey.raw("Film grain particle size"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Retro & Grain"),
            UI.labelRow(IKey.raw("Vintage"), this.vintage),
            UI.labelRow(IKey.raw("VHS"), this.vhs),
            UI.labelRow(IKey.raw("Pixelation"), this.pixelation),
            UI.labelRow(IKey.raw("Grain Strength"), this.grainStrength),
            UI.labelRow(IKey.raw("Grain Size"), this.grainSize)
        ));
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate vintage, VHS, pixelation, and film grain over time")
        ));
    }
}
