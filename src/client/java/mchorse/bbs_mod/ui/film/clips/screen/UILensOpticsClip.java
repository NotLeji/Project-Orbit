package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.LensOpticsClip;
import mchorse.bbs_mod.camera.clips.screen.LensRadiusSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section lens = new UIKeyframeSheet.Section("lens/optics", IKey.raw("Lens Distortion"), Icons.CAMERA, 0xff8800);
        UIKeyframeSheet.Section center = new UIKeyframeSheet.Section("lens/center", IKey.raw("Lens Center"), Icons.ALL_DIRECTIONS, 0x40bfff);

        return List.of(
            new TrackSpec(lens, "lensDistortion", IKey.raw("Distortion"), 0xff8800, Icons.CAMERA, this.clip.distortionChannel, null),
            new TrackSpec(lens, "lens_distance_factor", IKey.raw("Distance Factor"), Colors.YELLOW, Icons.LINE, this.clip.distanceFactorChannel, null),
            new TrackSpec(lens, "lens_radius", IKey.raw("Radius"), Colors.CYAN, Icons.CIRCLE, this.clip.radiusChannel, null),
            new TrackSpec(lens, "lens_hardness", IKey.raw("Hardness"), Colors.ORANGE, Icons.FADING, this.clip.hardnessChannel, null),
            new TrackSpec(lens, "lens_sharpen", IKey.raw("Sharpen"), Colors.WHITE & Colors.RGB, Icons.FILTER, this.clip.sharpenChannel, null),
            new TrackSpec(center, "lens_center_x", IKey.raw("Center X"), Colors.RED, Icons.X, this.clip.centerXChannel, null),
            new TrackSpec(center, "lens_center_y", IKey.raw("Center Y"), Colors.GREEN, Icons.Y, this.clip.centerYChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.distortion = this.autoTrackpad(this.clip.distortion, 0D, this.clip.distortionChannel).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.distortion.tooltip(IKey.raw("Fisheye/barrel lens distortion strength"));

        this.distanceFactor = this.autoTrackpad(this.clip.distanceFactor, 0D, this.clip.distanceFactorChannel).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.distanceFactor.tooltip(IKey.raw("Framing distance compensation for positive lens distortion"));

        this.radiusX = this.radiusTrackpad(this.clip.radiusX, true).limit(0D, 5D).values(0.05D, 0.01D, 0.2D);
        this.radiusX.tooltip(IKey.raw("Horizontal lens distortion mask radius"));
        this.withResetMenu(this.radiusX, "Radius X", () -> this.resetRadius(this.clip.radiusX));

        this.radiusY = this.radiusTrackpad(this.clip.radiusY, false).limit(0D, 5D).values(0.05D, 0.01D, 0.2D);
        this.radiusY.tooltip(IKey.raw("Vertical lens distortion mask radius"));
        this.withResetMenu(this.radiusY, "Radius Y", () -> this.resetRadius(this.clip.radiusY));

        this.hardness = this.autoTrackpad(this.clip.hardness, LensOpticsClip.DEFAULT_HARDNESS, this.clip.hardnessChannel).limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.hardness.tooltip(IKey.raw("Edge hardness of the lens distortion falloff"));

        this.sharpen = this.autoTrackpad(this.clip.sharpen, LensOpticsClip.DEFAULT_SHARPEN, this.clip.sharpenChannel).limit(-5D, 5D).values(0.05D, 0.01D, 0.2D);
        this.sharpen.tooltip(IKey.raw("Center sharpen compensation for fisheye lens"));

        this.center = this.autoPoint2D(
            IKey.raw("Lens Center"),
            this.clip.center,
            LensOpticsClip.DEFAULT_CENTER_X,
            LensOpticsClip.DEFAULT_CENTER_Y,
            this.clip.centerXChannel,
            this.clip.centerYChannel,
            false
        );
        this.center.x.values(0.01D, 0.001D, 0.05D);
        this.center.y.values(0.01D, 0.001D, 0.05D);
    }


    private UITrackpad radiusTrackpad(ValueDouble base, boolean xAxis)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                float t = this.getRelativeCursor();
                LensRadiusSettings current = this.clip.radiusChannel.isEmpty() ? null : this.clip.radiusChannel.interpolate(t);
                float curX = current == null ? 1F : current.x;
                float curY = current == null ? 1F : current.y;
                float rx = xAxis ? (float) (v - (this.clip.radiusX.get() - LensOpticsClip.DEFAULT_RADIUS)) : curX;
                float ry = xAxis ? curY : (float) (v - (this.clip.radiusY.get() - LensOpticsClip.DEFAULT_RADIUS));

                this.insertAutoKeyframe(this.clip.radiusChannel, new LensRadiusSettings(rx, ry));
            }
            else
            {
                this.editor.editMultiple(base, (d) -> d.set(v));
            }
        });

        return this.bind(trackpad, () ->
        {
            if (this.clip.radiusChannel.isEmpty())
            {
                trackpad.setValue(base.get());

                return;
            }

            LensRadiusSettings settings = this.clip.radiusChannel.interpolate(this.getRelativeCursor());
            float channelVal = settings == null ? 1F : (xAxis ? settings.x : settings.y);

            trackpad.setValue((base.get() - LensOpticsClip.DEFAULT_RADIUS) + channelVal);
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection lens = this.section(
            IKey.raw("Lens Distortion"),
            UI.labelRow(IKey.raw("Distortion"), this.distortion),
            UI.labelRow(IKey.raw("Distance Factor"), this.distanceFactor),
            UI.labelRow(IKey.raw("Radius X"), this.radiusX),
            UI.labelRow(IKey.raw("Radius Y"), this.radiusY),
            UI.labelRow(IKey.raw("Hardness"), this.hardness),
            UI.labelRow(IKey.raw("Sharpen"), this.sharpen)
        );
        this.withResetMenu(lens, "Lens Distortion", this::resetLens);

        this.panels.add(lens, this.center);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate lens distortion, radius, hardness, sharpen, and center")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Lens Distortion"), () -> this.runReset(this::resetLens));
            menu.action(Icons.REFRESH, IKey.raw("Reset Center"), () -> this.runReset(this::resetCenter));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetLens();
        this.resetCenter();
    }


    private void resetRadius(ValueDouble base)
    {
        this.editor.editMultiple(base, (v) -> v.set(LensOpticsClip.DEFAULT_RADIUS));

        if (!this.clip.radiusChannel.isEmpty())
        {
            this.editor.editMultiple(this.clip.radiusChannel, KeyframeChannel::removeAll);
        }
    }


    private void resetLens()
    {
        this.resetDouble(this.clip.distortion, 0D, this.clip.distortionChannel);
        this.resetDouble(this.clip.distanceFactor, 0D, this.clip.distanceFactorChannel);
        this.editor.editMultiple(this.clip.radiusX, (v) -> v.set(LensOpticsClip.DEFAULT_RADIUS));
        this.editor.editMultiple(this.clip.radiusY, (v) -> v.set(LensOpticsClip.DEFAULT_RADIUS));

        if (!this.clip.radiusChannel.isEmpty())
        {
            this.editor.editMultiple(this.clip.radiusChannel, KeyframeChannel::removeAll);
        }

        this.resetDouble(this.clip.hardness, LensOpticsClip.DEFAULT_HARDNESS, this.clip.hardnessChannel);
        this.resetDouble(this.clip.sharpen, LensOpticsClip.DEFAULT_SHARPEN, this.clip.sharpenChannel);
    }


    private void resetCenter()
    {
        this.resetPoint2D(
            this.clip.center,
            LensOpticsClip.DEFAULT_CENTER_X,
            LensOpticsClip.DEFAULT_CENTER_Y,
            this.clip.centerXChannel,
            this.clip.centerYChannel
        );
    }
}
