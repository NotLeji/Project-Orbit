package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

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
    protected void registerUI()
    {
        super.registerUI();

        this.mode = this.bind(new UICirculate((b) -> this.editor.editMultiple(this.clip.mode, (value) ->
        {
            value.set(b.getValue());
        })), () -> this.mode.setValue(this.clip.mode.get()));
        this.mode.addLabel(IKey.raw("B&W"));
        this.mode.addLabel(IKey.raw("Color"));
        this.mode.tooltip(IKey.raw("Halftone rendering mode: B&W (custom ink on paper) or Color (dots keep original pixel color)"));

        this.inkColor = this.color(this.clip.inkColor);
        this.inkColor.tooltip(IKey.raw("Ink color for B&W halftone screen-tone (default black)"));

        this.cells = this.trackpad(this.clip.cellsBase).limit(1D, 500D).values(1D, 0.25D, 10D);
        this.cells.tooltip(IKey.raw("Halftone dot grid density across the screen"));

        this.highlightThreshold = this.trackpad(this.clip.highlightThresholdBase).limit(0.01D, 1D).values(0.02D, 0.005D, 0.1D);
        this.highlightThreshold.tooltip(IKey.raw("Luminance threshold above which paper stays white"));

        this.dotSoftness = this.trackpad(this.clip.dotSoftnessBase).limit(0.001D, 1D).values(0.01D, 0.002D, 0.05D);
        this.dotSoftness.tooltip(IKey.raw("Edge softness of each halftone dot"));

        this.angle = this.trackpad(this.clip.angleBase).limit(-180D, 180D).values(1D, 0.25D, 5D);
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
