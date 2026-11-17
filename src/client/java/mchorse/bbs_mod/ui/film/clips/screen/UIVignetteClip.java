package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section vignette = new UIKeyframeSheet.Section("vignette/main", IKey.raw("Vignette"), Icons.CIRCLE, 0x555555);

        return List.of(
            new TrackSpec(vignette, "color_channel", IKey.raw("Color"), Colors.WHITE & Colors.RGB, Icons.BUCKET, this.clip.colorChannel, null),
            new TrackSpec(vignette, "strength", IKey.raw("Strength"), Colors.RED, Icons.CIRCLE, this.clip.strength, null),
            new TrackSpec(vignette, "smoothness", IKey.raw("Smoothness"), Colors.CYAN, Icons.FADING, this.clip.smoothness, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.color = this.autoColorInt(this.clip.color, Colors.A100, this.clip.colorChannel);
        this.color.tooltip(IKey.raw("Color of the outer vignette ring"));

        this.strength = this.autoTrackpad(this.clip.strengthBase, 0D, this.clip.strength).limit(-4D, 4D).values(0.05D, 0.01D, 0.2D);
        this.strength.tooltip(IKey.raw("Vignette darkness/opacity strength"));

        this.smoothness = this.autoTrackpad(this.clip.smoothnessBase, VignetteClip.DEFAULT_SMOOTHNESS, this.clip.smoothness).limit(0D, 4D).values(0.05D, 0.01D, 0.2D);
        this.smoothness.tooltip(IKey.raw("Radial falloff feathering from screen edge toward center"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection vignette = this.section(
            IKey.raw("Vignette"),
            this.color,
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Smoothness"), this.smoothness)
        );
        this.withResetMenu(vignette, "Vignette", this::resetAllValues);

        this.panels.add(vignette);
        this.panels.add(this.section(IKey.raw("Keyframes (Strength & Smoothness)"), this.edit).tooltip(
            IKey.raw("Animate vignette darkness strength and radial smoothness")
        ));
        this.context((menu) -> menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll));
    }


    @Override
    protected void resetAllValues()
    {
        this.resetColorInt(this.clip.color, Colors.A100, this.clip.colorChannel);
        this.resetDouble(this.clip.strengthBase, 0D, this.clip.strength);
        this.resetDouble(this.clip.smoothnessBase, VignetteClip.DEFAULT_SMOOTHNESS, this.clip.smoothness);
    }
}
