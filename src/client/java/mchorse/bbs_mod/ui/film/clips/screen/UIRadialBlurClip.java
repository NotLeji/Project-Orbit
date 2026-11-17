package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.RadialBlurClip;
import mchorse.bbs_mod.l10n.keys.IKey;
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
 * Editor panel for {@link RadialBlurClip}.
 */
public class UIRadialBlurClip extends UIKeyframedScreenClip<RadialBlurClip>
{
    public UITrackpad strength;
    public UITrackpad radius;
    public UITrackpad feather;
    public UIPointModule point;


    public UIRadialBlurClip(RadialBlurClip clip, IUIClipsDelegate editor)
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
        return "radial_blur_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section blur = new UIKeyframeSheet.Section("radial/blur", IKey.raw("Radial Blur"), Icons.SPHERE, 0x8844aa);
        UIKeyframeSheet.Section center = new UIKeyframeSheet.Section("radial/center", IKey.raw("Center Position"), Icons.ALL_DIRECTIONS, 0x40bfff);

        return List.of(
            new TrackSpec(blur, "strength", IKey.raw("Strength"), 0x8844aa, Icons.SPHERE, this.clip.strengthChannel, null),
            new TrackSpec(blur, "radius", IKey.raw("Radius"), Colors.CYAN, Icons.CIRCLE, this.clip.radiusChannel, null),
            new TrackSpec(blur, "feather", IKey.raw("Feather"), Colors.YELLOW, Icons.FADING, this.clip.featherChannel, null),
            new TrackSpec(center, "x", IKey.raw("Center X"), Colors.RED, Icons.X, this.clip.xChannel, null),
            new TrackSpec(center, "y", IKey.raw("Center Y"), Colors.GREEN, Icons.Y, this.clip.yChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.strength = this.autoOverrideTrackpad(this.clip.strength, RadialBlurClip.DEFAULT_STRENGTH, this.clip.strengthChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.strength.tooltip(IKey.raw("Radial blur intensity"));

        this.radius = this.autoOverrideTrackpad(this.clip.radius, RadialBlurClip.DEFAULT_RADIUS, this.clip.radiusChannel).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.radius.tooltip(IKey.raw("Inner clear radius where the image stays sharp"));

        this.feather = this.autoOverrideTrackpad(this.clip.feather, RadialBlurClip.DEFAULT_FEATHER, this.clip.featherChannel).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.feather.tooltip(IKey.raw("Soft transition feather outside the clear radius"));

        this.point = this.autoPoint2D(
            IKey.raw("Center Position"),
            this.clip.point,
            RadialBlurClip.DEFAULT_CENTER_X,
            RadialBlurClip.DEFAULT_CENTER_Y,
            this.clip.xChannel,
            this.clip.yChannel,
            true
        );
        this.point.x.values(0.01D, 0.001D, 0.05D);
        this.point.y.values(0.01D, 0.001D, 0.05D);
        this.point.x.tooltip(IKey.raw("Center horizontal coordinate (0.0 = left, 0.5 = center, 1.0 = right)"));
        this.point.y.tooltip(IKey.raw("Center vertical coordinate (0.0 = top, 0.5 = center, 1.0 = bottom)"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection blur = this.section(
            IKey.raw("Blur Intensity"),
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Radius"), this.radius),
            UI.labelRow(IKey.raw("Feather"), this.feather)
        );
        this.withResetMenu(blur, "Blur Intensity", this::resetBlur);

        this.panels.add(blur, this.point);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate blur intensity, radius, feather, and center across keyframes")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Blur Intensity"), () -> this.runReset(this::resetBlur));
            menu.action(Icons.REFRESH, IKey.raw("Reset Center"), () -> this.runReset(this::resetCenter));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetBlur();
        this.resetCenter();
    }


    private void resetBlur()
    {
        this.resetDouble(this.clip.strength, RadialBlurClip.DEFAULT_STRENGTH, this.clip.strengthChannel);
        this.resetDouble(this.clip.radius, RadialBlurClip.DEFAULT_RADIUS, this.clip.radiusChannel);
        this.resetDouble(this.clip.feather, RadialBlurClip.DEFAULT_FEATHER, this.clip.featherChannel);
    }


    private void resetCenter()
    {
        this.resetPoint2D(
            this.clip.point,
            RadialBlurClip.DEFAULT_CENTER_X,
            RadialBlurClip.DEFAULT_CENTER_Y,
            this.clip.xChannel,
            this.clip.yChannel
        );
    }
}
