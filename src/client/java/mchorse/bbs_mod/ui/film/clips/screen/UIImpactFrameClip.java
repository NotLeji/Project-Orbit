package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ImpactFrameClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameEffect;
import mchorse.bbs_mod.camera.clips.screen.ImpactFramePreset;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Editor panel for {@link ImpactFrameClip}.
 */
public class UIImpactFrameClip extends UIKeyframedScreenClip<ImpactFrameClip>
{
    public UICirculate preset;
    public UICirculate mode;
    public UIColor shadowColor;
    public UIColor highlightColor;
    public UIColor flashColor;
    public UITrackpad threshold;
    public UITrackpad contrast;
    public UITrackpad invert;
    public UITrackpad edgeStrength;
    public UITrackpad opacity;
    public UITrackpad radialLines;
    public UITrackpad radialDensity;
    public UITrackpad radialZoom;
    public UITrackpad chromaticBurst;
    public UITrackpad centerX;
    public UITrackpad centerY;
    public UITrackpad seed;


    public UIImpactFrameClip(ImpactFrameClip clip, IUIClipsDelegate editor)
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
        return "impact_frame_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section tone = new UIKeyframeSheet.Section("impact/tone", IKey.raw("Tone & Colors"), Icons.LIGHT, 0xFFFFFF);
        UIKeyframeSheet.Section burst = new UIKeyframeSheet.Section("impact/burst", IKey.raw("Speedlines & Burst"), Icons.FILTER, 0xFF5533);

        return List.of(
            new TrackSpec(tone, "shadow_color", IKey.raw("Shadow Color"), 0x444444, Icons.BUCKET, this.clip.shadowColorChannel, null),
            new TrackSpec(tone, "highlight_color", IKey.raw("Highlight Color"), Colors.WHITE & Colors.RGB, Icons.BUCKET, this.clip.highlightColorChannel, null),
            new TrackSpec(tone, "flash_color", IKey.raw("Flash Color"), Colors.YELLOW, Icons.LIGHT, this.clip.flashColorChannel, null),
            new TrackSpec(tone, "threshold", IKey.raw("Threshold"), Colors.WHITE & Colors.RGB, Icons.LIGHT, this.clip.threshold, null),
            new TrackSpec(tone, "contrast", IKey.raw("Contrast"), Colors.ORANGE, Icons.LIGHT, this.clip.contrast, null),
            new TrackSpec(tone, "invert", IKey.raw("Invert"), Colors.CYAN, Icons.REFRESH, this.clip.invert, null),
            new TrackSpec(tone, "edge_strength", IKey.raw("Edge Ink"), Colors.MAGENTA, Icons.OUTLINE, this.clip.edgeStrength, null),
            new TrackSpec(tone, "opacity", IKey.raw("Opacity"), Colors.GREEN, Icons.FADING, this.clip.opacity, null),
            new TrackSpec(burst, "radial_lines", IKey.raw("Speedlines"), Colors.ORANGE, Icons.FILTER, this.clip.radialLines, null),
            new TrackSpec(burst, "radial_density", IKey.raw("Line Density"), Colors.YELLOW, Icons.MORE, this.clip.radialDensity, null),
            new TrackSpec(burst, "radial_zoom", IKey.raw("Radial Zoom"), Colors.RED, Icons.ORBIT, this.clip.radialZoom, null),
            new TrackSpec(burst, "chromatic_burst", IKey.raw("Chromatic Burst"), Colors.MAGENTA, Icons.FILTER, this.clip.chromaticBurst, null),
            new TrackSpec(burst, "center_x", IKey.raw("Center X"), Colors.RED, Icons.ALL_DIRECTIONS, this.clip.centerX, null),
            new TrackSpec(burst, "center_y", IKey.raw("Center Y"), Colors.GREEN, Icons.ALL_DIRECTIONS, this.clip.centerY, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.preset = this.bind(new UICirculate((b) ->
        {
            ImpactFramePreset selected = ImpactFramePreset.fromOrdinal(b.getValue());

            this.editor.editMultiple(this.clip.preset, (v) -> v.set(selected.ordinal()));

            if (selected != ImpactFramePreset.CUSTOM)
            {
                this.applyPresetToClip(selected);
                this.fillData();
            }
        }), () -> this.preset.setValue(this.clip.preset.get()));

        for (ImpactFramePreset p : ImpactFramePreset.values())
        {
            this.preset.addLabel(IKey.raw(p.getLabel()));
        }

        this.preset.tooltip(IKey.raw("Apply a built-in impact frame style preset"));

        this.mode = this.bind(new UICirculate((b) -> this.editor.editMultiple(this.clip.mode, (v) -> v.set(b.getValue()))), () -> this.mode.setValue(this.clip.mode.get()));
        this.mode.addLabel(IKey.raw("B&W / Duotone"));
        this.mode.addLabel(IKey.raw("Ink Overlay"));
        this.mode.addLabel(IKey.raw("Negative Invert"));
        this.mode.tooltip(IKey.raw("Compositing mode: duotone threshold, ink overlay, or negative invert"));

        this.shadowColor = this.autoColorInt(this.clip.shadowColor, Colors.A100, this.clip.shadowColorChannel);
        this.shadowColor.tooltip(IKey.raw("Dark ink color for shadows in duotone/ink mode"));
        this.highlightColor = this.autoColorInt(this.clip.highlightColor, Colors.WHITE, this.clip.highlightColorChannel);
        this.highlightColor.tooltip(IKey.raw("Bright paper color for highlights in duotone mode"));
        this.flashColor = this.autoColorInt(this.clip.flashColor, 0x00FFFFFF, this.clip.flashColorChannel).withAlpha();
        this.flashColor.tooltip(IKey.raw("Additive screen flash tint overlaid during impact"));

        this.threshold = this.autoTrackpad(this.clip.thresholdBase, ImpactFrameClip.DEFAULT_THRESHOLD, this.clip.threshold).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.threshold.tooltip(IKey.raw("Luminance cutoff separating shadow ink from highlight"));
        this.contrast = this.autoTrackpad(this.clip.contrastBase, ImpactFrameClip.DEFAULT_CONTRAST, this.clip.contrast).limit(1D, 25D).values(0.25D, 0.05D, 1D);
        this.contrast.tooltip(IKey.raw("Sharpness of the transition around the luminance threshold"));
        this.invert = this.autoTrackpad(this.clip.invertBase, ImpactFrameClip.DEFAULT_INVERT, this.clip.invert).limit(0D, 1D).values(0.05D, 0.01D, 0.25D);
        this.invert.tooltip(IKey.raw("Blend toward inverted shadow/highlight polarity"));
        this.edgeStrength = this.autoTrackpad(this.clip.edgeStrengthBase, ImpactFrameClip.DEFAULT_EDGE_STRENGTH, this.clip.edgeStrength).limit(0D, 3D).values(0.05D, 0.01D, 0.2D);
        this.edgeStrength.tooltip(IKey.raw("Intensity of detected ink outline edges"));
        this.opacity = this.autoTrackpad(this.clip.opacityBase, ImpactFrameClip.DEFAULT_OPACITY, this.clip.opacity).limit(0D, 1D).values(0.05D, 0.01D, 0.2D);
        this.opacity.tooltip(IKey.raw("Overall impact frame blend opacity"));

        this.radialLines = this.autoTrackpad(this.clip.radialLinesBase, ImpactFrameClip.DEFAULT_RADIAL_LINES, this.clip.radialLines).limit(0D, 1D).values(0.05D, 0.01D, 0.2D);
        this.radialLines.tooltip(IKey.raw("Strength of anime-style radial speedlines"));
        this.radialDensity = this.autoTrackpad(this.clip.radialDensityBase, ImpactFrameClip.DEFAULT_RADIAL_DENSITY, this.clip.radialDensity).limit(8D, 180D).values(2D, 0.5D, 10D);
        this.radialDensity.tooltip(IKey.raw("Number of radial speedline rays around the focal center"));
        this.radialZoom = this.autoTrackpad(this.clip.radialZoomBase, ImpactFrameClip.DEFAULT_RADIAL_ZOOM, this.clip.radialZoom).limit(0D, 0.3D).values(0.01D, 0.002D, 0.05D);
        this.radialZoom.tooltip(IKey.raw("Radial zoom blur pull away from the focal center"));
        this.chromaticBurst = this.autoTrackpad(this.clip.chromaticBurstBase, ImpactFrameClip.DEFAULT_CHROMATIC_BURST, this.clip.chromaticBurst).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.chromaticBurst.tooltip(IKey.raw("RGB split aberration expanding from the impact center"));
        this.centerX = this.autoTrackpad(this.clip.centerXBase, ImpactFrameClip.DEFAULT_CENTER, this.clip.centerX).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.centerX.tooltip(IKey.raw("Horizontal origin of speedlines, zoom, and chromatic burst (0..1)"));
        this.centerY = this.autoTrackpad(this.clip.centerYBase, ImpactFrameClip.DEFAULT_CENTER, this.clip.centerY).limit(0D, 1D).values(0.02D, 0.005D, 0.1D);
        this.centerY.tooltip(IKey.raw("Vertical origin of speedlines, zoom, and chromatic burst (0..1)"));

        this.seed = this.bind(new UITrackpad((v) -> this.editor.editMultiple(this.clip.seed, (val) -> val.set((int) Math.round(v)))), () -> this.seed.setValue(this.clip.seed.get()));
        this.seed.limit(0D, 9999D, true);
        this.seed.tooltip(IKey.raw("Random pattern seed for speedline placement"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection presetSection = this.section(
            IKey.raw("Preset & Mode"),
            UI.labelRow(IKey.raw("Preset"), this.preset),
            UI.labelRow(IKey.raw("Mode"), this.mode),
            UI.labelRow(IKey.raw("Shadow"), this.shadowColor),
            UI.labelRow(IKey.raw("Highlight"), this.highlightColor),
            UI.labelRow(IKey.raw("Flash Tint"), this.flashColor)
        );
        this.withResetMenu(presetSection, "Preset & Mode", this::resetTone);

        UISection toneSection = this.section(
            IKey.raw("Contrast & Ink"),
            UI.labelRow(IKey.raw("Threshold"), this.threshold),
            UI.labelRow(IKey.raw("Contrast"), this.contrast),
            UI.labelRow(IKey.raw("Invert"), this.invert),
            UI.labelRow(IKey.raw("Edge Ink"), this.edgeStrength),
            UI.labelRow(IKey.raw("Opacity"), this.opacity)
        );
        this.withResetMenu(toneSection, "Contrast & Ink", this::resetTone);

        UISection burstSection = this.section(
            IKey.raw("Speedlines & Radial Burst"),
            UI.labelRow(IKey.raw("Speedlines"), this.radialLines),
            UI.labelRow(IKey.raw("Line Density"), this.radialDensity),
            UI.labelRow(IKey.raw("Radial Zoom"), this.radialZoom),
            UI.labelRow(IKey.raw("Chromatic Burst"), this.chromaticBurst),
            UI.labelRow(IKey.raw("Center X"), this.centerX),
            UI.labelRow(IKey.raw("Center Y"), this.centerY),
            UI.labelRow(IKey.raw("Seed"), this.seed)
        );
        this.withResetMenu(burstSection, "Speedlines & Radial Burst", this::resetBurst);

        this.panels.add(presetSection, toneSection, burstSection);
        this.panels.add(this.section(IKey.raw("Keyframes"), this.edit));

        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Tone & Colors"), () -> this.runReset(this::resetTone));
            menu.action(Icons.REFRESH, IKey.raw("Reset Speedlines & Burst"), () -> this.runReset(this::resetBurst));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetTone();
        this.resetBurst();
    }


    private void applyPresetToClip(ImpactFramePreset p)
    {
        this.editor.editMultiple(this.clip.mode, (v) -> v.set(p.mode));
        this.editor.editMultiple(this.clip.thresholdBase, (v) -> v.set(p.threshold));
        this.editor.editMultiple(this.clip.contrastBase, (v) -> v.set(p.contrast));
        this.editor.editMultiple(this.clip.invertBase, (v) -> v.set(p.invert));
        this.editor.editMultiple(this.clip.shadowColor, (v) -> v.set(p.shadowColor));
        this.editor.editMultiple(this.clip.highlightColor, (v) -> v.set(p.highlightColor));
        this.editor.editMultiple(this.clip.flashColor, (v) -> v.set(p.flashColor));
        this.editor.editMultiple(this.clip.radialLinesBase, (v) -> v.set(p.radialLines));
        this.editor.editMultiple(this.clip.radialDensityBase, (v) -> v.set(p.radialDensity));
        this.editor.editMultiple(this.clip.radialZoomBase, (v) -> v.set(p.radialZoom));
        this.editor.editMultiple(this.clip.edgeStrengthBase, (v) -> v.set(p.edgeStrength));
        this.editor.editMultiple(this.clip.chromaticBurstBase, (v) -> v.set(p.chromaticBurst));
        this.editor.editMultiple(this.clip.opacityBase, (v) -> v.set(p.opacity));
    }


    private void resetTone()
    {
        this.editor.editMultiple(this.clip.preset, (v) -> v.set(ImpactFramePreset.CLASSIC_BW.ordinal()));
        this.editor.editMultiple(this.clip.mode, (v) -> v.set(ImpactFrameEffect.MODE_DUOTONE));
        this.resetColorInt(this.clip.shadowColor, Colors.A100, this.clip.shadowColorChannel);
        this.resetColorInt(this.clip.highlightColor, Colors.WHITE, this.clip.highlightColorChannel);
        this.resetColorInt(this.clip.flashColor, 0x00FFFFFF, this.clip.flashColorChannel);
        this.resetDouble(this.clip.thresholdBase, ImpactFrameClip.DEFAULT_THRESHOLD, this.clip.threshold);
        this.resetDouble(this.clip.contrastBase, ImpactFrameClip.DEFAULT_CONTRAST, this.clip.contrast);
        this.resetDouble(this.clip.invertBase, ImpactFrameClip.DEFAULT_INVERT, this.clip.invert);
        this.resetDouble(this.clip.edgeStrengthBase, ImpactFrameClip.DEFAULT_EDGE_STRENGTH, this.clip.edgeStrength);
        this.resetDouble(this.clip.opacityBase, ImpactFrameClip.DEFAULT_OPACITY, this.clip.opacity);
    }


    private void resetBurst()
    {
        this.resetDouble(this.clip.radialLinesBase, ImpactFrameClip.DEFAULT_RADIAL_LINES, this.clip.radialLines);
        this.resetDouble(this.clip.radialDensityBase, ImpactFrameClip.DEFAULT_RADIAL_DENSITY, this.clip.radialDensity);
        this.resetDouble(this.clip.radialZoomBase, ImpactFrameClip.DEFAULT_RADIAL_ZOOM, this.clip.radialZoom);
        this.resetDouble(this.clip.chromaticBurstBase, ImpactFrameClip.DEFAULT_CHROMATIC_BURST, this.clip.chromaticBurst);
        this.resetDouble(this.clip.centerXBase, ImpactFrameClip.DEFAULT_CENTER, this.clip.centerX);
        this.resetDouble(this.clip.centerYBase, ImpactFrameClip.DEFAULT_CENTER, this.clip.centerY);
        this.editor.editMultiple(this.clip.seed, (v) -> v.set(ImpactFrameClip.DEFAULT_SEED));
    }
}
