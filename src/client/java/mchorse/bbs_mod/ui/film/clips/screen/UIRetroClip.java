package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.RetroClip;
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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section retro = new UIKeyframeSheet.Section("retro/vhs", IKey.raw("Retro & VHS"), Icons.FILM, 0xcc7722);
        UIKeyframeSheet.Section grain = new UIKeyframeSheet.Section("retro/grain", IKey.raw("Film Grain"), Icons.PARTICLE, Colors.ORANGE);

        return List.of(
            new TrackSpec(retro, "vintage", IKey.raw("Vintage"), 0xcc7722, Icons.FILM, this.clip.vintageChannel, null),
            new TrackSpec(retro, "vhs", IKey.raw("VHS"), Colors.MAGENTA, Icons.LINE, this.clip.vhsChannel, null),
            new TrackSpec(retro, "pixelation", IKey.raw("Pixelation"), Colors.CYAN, Icons.FULLSCREEN, this.clip.pixelationChannel, null),
            new TrackSpec(grain, "grain_strength", IKey.raw("Grain Strength"), Colors.ORANGE, Icons.PARTICLE, this.clip.grainStrengthChannel, null),
            new TrackSpec(grain, "grain_size", IKey.raw("Grain Size"), Colors.YELLOW, Icons.SCALE, this.clip.grainSizeChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.vintage = this.autoTrackpad(this.clip.vintage, 0D, this.clip.vintageChannel).limit(-10D, 10D).values(0.05D, 0.01D, 0.2D);
        this.vintage.tooltip(IKey.raw("Vintage film flicker and vertical scratches"));

        this.vhs = this.autoTrackpad(this.clip.vhs, 0D, this.clip.vhsChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.vhs.tooltip(IKey.raw("VHS scanlines, horizontal glitching, and static"));

        this.pixelation = this.autoTrackpad(this.clip.pixelation, 0D, this.clip.pixelationChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.pixelation.tooltip(IKey.raw("Screen pixelation blockiness"));

        this.grainStrength = this.autoTrackpad(this.clip.grainStrength, 0D, this.clip.grainStrengthChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.grainStrength.tooltip(IKey.raw("Film grain noise intensity"));

        this.grainSize = this.autoTrackpad(this.clip.grainSize, RetroClip.DEFAULT_GRAIN_SIZE, this.clip.grainSizeChannel).limit(0.25D, 10D).values(0.1D, 0.05D, 0.5D);
        this.grainSize.tooltip(IKey.raw("Film grain particle size"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection retro = this.section(
            IKey.raw("Retro & Grain"),
            UI.labelRow(IKey.raw("Vintage"), this.vintage),
            UI.labelRow(IKey.raw("VHS"), this.vhs),
            UI.labelRow(IKey.raw("Pixelation"), this.pixelation),
            UI.labelRow(IKey.raw("Grain Strength"), this.grainStrength),
            UI.labelRow(IKey.raw("Grain Size"), this.grainSize)
        );
        this.withResetMenu(retro, "Retro & Grain", this::resetAllValues);

        this.panels.add(retro);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate vintage, VHS, pixelation, and film grain over time")
        ));
        this.context((menu) -> menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll));
    }


    @Override
    protected void resetAllValues()
    {
        this.resetDouble(this.clip.vintage, 0D, this.clip.vintageChannel);
        this.resetDouble(this.clip.vhs, 0D, this.clip.vhsChannel);
        this.resetDouble(this.clip.pixelation, 0D, this.clip.pixelationChannel);
        this.resetDouble(this.clip.grainStrength, 0D, this.clip.grainStrengthChannel);
        this.resetDouble(this.clip.grainSize, RetroClip.DEFAULT_GRAIN_SIZE, this.clip.grainSizeChannel);
    }
}
