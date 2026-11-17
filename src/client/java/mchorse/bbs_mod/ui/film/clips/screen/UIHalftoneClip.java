package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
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
 * Editor panel for {@link HalftoneClip}.
 */
public class UIHalftoneClip extends UIKeyframedScreenClip<HalftoneClip>
{
    public UICirculate mode;
    public UIColor inkColor;
    public UITrackpad cells;
    public UITrackpad highlightThreshold;
    public UITrackpad dotSoftness;
    public UITrackpad angle;


    public UIHalftoneClip(HalftoneClip clip, IUIClipsDelegate editor)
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
        return "halftone_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section pattern = new UIKeyframeSheet.Section("halftone/pattern", IKey.raw("Halftone Pattern"), Icons.MORE, 0x888888);

        return List.of(
            new TrackSpec(pattern, "ink_color", IKey.raw("Ink Color"), Colors.WHITE & Colors.RGB, Icons.BUCKET, this.clip.inkColorChannel, null),
            new TrackSpec(pattern, "cells", IKey.raw("Cells"), Colors.WHITE & Colors.RGB, Icons.MORE, this.clip.cells, null),
            new TrackSpec(pattern, "highlight_threshold", IKey.raw("Highlight Thresh"), Colors.YELLOW, Icons.LIGHT, this.clip.highlightThreshold, null),
            new TrackSpec(pattern, "dot_softness", IKey.raw("Dot Softness"), Colors.CYAN, Icons.FADING, this.clip.dotSoftness, null),
            new TrackSpec(pattern, "angle", IKey.raw("Angle"), Colors.ORANGE, Icons.ORBIT, this.clip.angle, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.mode = this.bind(new UICirculate((b) -> this.editor.editMultiple(this.clip.mode, (value) ->
        {
            value.set(b.getValue());
        })), () -> this.mode.setValue(this.clip.mode.get()));
        this.mode.addLabel(IKey.raw("B&W"));
        this.mode.addLabel(IKey.raw("Color"));
        this.mode.tooltip(IKey.raw("Halftone rendering mode: B&W (ink on white paper) or Color (ink dots over original color)"));

        this.inkColor = this.autoColorInt(this.clip.inkColor, Colors.A100, this.clip.inkColorChannel);
        this.inkColor.tooltip(IKey.raw("Ink color for halftone dots (in both B&W and Color modes)"));

        this.cells = this.autoTrackpad(this.clip.cellsBase, HalftoneClip.DEFAULT_CELLS, this.clip.cells).limit(1D, 500D).values(1D, 0.25D, 10D);
        this.cells.tooltip(IKey.raw("Halftone dot grid density across the screen"));

        this.highlightThreshold = this.autoTrackpad(this.clip.highlightThresholdBase, HalftoneClip.DEFAULT_HIGHLIGHT_THRESHOLD, this.clip.highlightThreshold).limit(0.01D, 1D).values(0.02D, 0.005D, 0.1D);
        this.highlightThreshold.tooltip(IKey.raw("Luminance threshold above which paper stays white"));

        this.dotSoftness = this.autoTrackpad(this.clip.dotSoftnessBase, HalftoneClip.DEFAULT_DOT_SOFTNESS, this.clip.dotSoftness).limit(0.001D, 1D).values(0.01D, 0.002D, 0.05D);
        this.dotSoftness.tooltip(IKey.raw("Edge softness of each halftone dot"));

        this.angle = this.autoTrackpad(this.clip.angleBase, HalftoneClip.DEFAULT_ANGLE, this.clip.angle).limit(-180D, 180D).values(1D, 0.25D, 5D);
        this.angle.tooltip(IKey.raw("Rotation angle of the halftone grid in degrees"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(IKey.raw("Mode & Ink"), this.mode, this.inkColor));
        this.panels.add(this.section(
            IKey.raw("Halftone Pattern"),
            UI.labelRow(IKey.raw("Cells"), this.cells),
            UI.labelRow(IKey.raw("Highlight Thresh"), this.highlightThreshold),
            UI.labelRow(IKey.raw("Dot Softness"), this.dotSoftness),
            UI.labelRow(IKey.raw("Angle"), this.angle)
        ));
        this.panels.add(this.section(IKey.raw("Keyframes (Cells, Highlight Thresh, Dot Softness, Angle)"), this.edit).tooltip(
            IKey.raw("Animate halftone cells density, highlight threshold, dot softness, and grid angle")
        ));
    }
}
