package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.LensOpticsClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link LensOpticsClip}.
 */
public class UILensOpticsClip extends UIKeyframedScreenClip<LensOpticsClip>
{
    public UITrackpad distortion;
    public UITrackpad distanceFactor;
    public UITrackpad radiusX;
    public UITrackpad radiusY;
    public UITrackpad hardness;
    public UITrackpad sharpen;
    public UIPointModule center;

    public UITrackpad chromaticStrength;
    public UIPointModule chromaticCenter;


    public UILensOpticsClip(LensOpticsClip clip, IUIClipsDelegate editor)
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
        return "lens_optics_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.distortion = this.trackpad(this.clip.distortion).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.distortion.tooltip(IKey.raw("Fisheye/barrel lens distortion strength"));

        this.distanceFactor = this.trackpad(this.clip.distanceFactor).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.distanceFactor.tooltip(IKey.raw("Framing distance compensation for positive lens distortion"));

        this.radiusX = this.trackpad(this.clip.radiusX).limit(0D, 5D).values(0.05D, 0.01D, 0.2D);
        this.radiusX.tooltip(IKey.raw("Horizontal lens distortion mask radius"));

        this.radiusY = this.trackpad(this.clip.radiusY).limit(0D, 5D).values(0.05D, 0.01D, 0.2D);
        this.radiusY.tooltip(IKey.raw("Vertical lens distortion mask radius"));

        this.hardness = this.trackpad(this.clip.hardness).limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.hardness.tooltip(IKey.raw("Edge hardness of the lens distortion falloff"));

        this.sharpen = this.trackpad(this.clip.sharpen).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.sharpen.tooltip(IKey.raw("Center sharpen compensation for fisheye lens"));

        this.center = this.bind(
            new UIPointModule(this.editor, IKey.raw("Lens Center")).only2d().contextMenu(),
            () -> this.center.fill(this.clip.center)
        );
        this.center.x.values(0.01D, 0.001D, 0.05D);
        this.center.y.values(0.01D, 0.001D, 0.05D);

        this.chromaticStrength = this.trackpad(this.clip.chromaticStrength).limit(-10D, 10D).values(0.05D, 0.01D, 0.2D);
        this.chromaticStrength.tooltip(IKey.raw("RGB chromatic aberration edge split strength"));

        this.chromaticCenter = this.bind(
            new UIPointModule(this.editor, IKey.raw("Chromatic Center")).only2d().contextMenu(),
            () -> this.chromaticCenter.fill(this.clip.chromaticCenter)
        );
        this.chromaticCenter.x.values(0.01D, 0.001D, 0.05D);
        this.chromaticCenter.y.values(0.01D, 0.001D, 0.05D);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Lens Distortion"),
            UI.labelRow(IKey.raw("Distortion"), this.distortion),
            UI.labelRow(IKey.raw("Distance Factor"), this.distanceFactor),
            UI.labelRow(IKey.raw("Radius X"), this.radiusX),
            UI.labelRow(IKey.raw("Radius Y"), this.radiusY),
            UI.labelRow(IKey.raw("Hardness"), this.hardness),
            UI.labelRow(IKey.raw("Sharpen"), this.sharpen)
        ));
        this.panels.add(this.center);
        this.panels.add(this.section(
            IKey.raw("Chromatic Aberration"),
            UI.labelRow(IKey.raw("Strength"), this.chromaticStrength)
        ));
        this.panels.add(this.chromaticCenter);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate lens distortion, radius, center, and chromatic aberration")
        ));
    }
}
