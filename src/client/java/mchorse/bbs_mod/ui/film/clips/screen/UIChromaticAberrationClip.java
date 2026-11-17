package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.ChromaticAberrationClip;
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
 * Editor panel for {@link ChromaticAberrationClip}.
 */
public class UIChromaticAberrationClip extends UIKeyframedScreenClip<ChromaticAberrationClip>
{
    public UITrackpad strength;
    public UITrackpad radius;
    public UITrackpad feather;
    public UIPointModule center;


    public UIChromaticAberrationClip(ChromaticAberrationClip clip, IUIClipsDelegate editor)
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
        return "chromatic_aberration_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section section = new UIKeyframeSheet.Section("chromatic/aberration", IKey.raw("Chromatic Aberration"), Icons.FILTER, 0xcc3388);
        UIKeyframeSheet.Section gizmo = new UIKeyframeSheet.Section("chromatic/gizmo", IKey.raw("Circle Gizmo"), Icons.CIRCLE, Colors.CYAN);

        return List.of(
            new TrackSpec(section, "chromatic_aberration", IKey.raw("Strength"), 0xcc3388, Icons.FILTER, this.clip.strengthChannel, null),
            new TrackSpec(gizmo, "chromatic_aberration_radius", IKey.raw("Radius"), Colors.CYAN, Icons.CIRCLE, this.clip.radiusChannel, null),
            new TrackSpec(gizmo, "chromatic_aberration_feather", IKey.raw("Feather"), Colors.YELLOW, Icons.FADING, this.clip.featherChannel, null),
            new TrackSpec(gizmo, "chromatic_aberration_center_x", IKey.raw("Center X"), Colors.RED, Icons.X, this.clip.centerXChannel, null),
            new TrackSpec(gizmo, "chromatic_aberration_center_y", IKey.raw("Center Y"), Colors.GREEN, Icons.Y, this.clip.centerYChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.strength = this.autoTrackpad(this.clip.strength, 0D, this.clip.strengthChannel).limit(-10D, 10D).values(0.05D, 0.01D, 0.2D);
        this.strength.tooltip(IKey.raw("RGB chromatic aberration edge split strength"));

        this.radius = this.autoTrackpad(this.clip.radius, ChromaticAberrationClip.DEFAULT_RADIUS, this.clip.radiusChannel).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.radius.tooltip(IKey.raw("Inner clear radius where RGB splitting stays zero"));

        this.feather = this.autoTrackpad(this.clip.feather, ChromaticAberrationClip.DEFAULT_FEATHER, this.clip.featherChannel).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.feather.tooltip(IKey.raw("Soft transition feather outside the clear radius"));

        this.center = this.autoPoint2D(
            IKey.raw("Chromatic Center"),
            this.clip.center,
            ChromaticAberrationClip.DEFAULT_CENTER_X,
            ChromaticAberrationClip.DEFAULT_CENTER_Y,
            this.clip.centerXChannel,
            this.clip.centerYChannel,
            false
        );
        this.center.x.values(0.01D, 0.001D, 0.05D);
        this.center.y.values(0.01D, 0.001D, 0.05D);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection aberration = this.section(
            IKey.raw("Chromatic Aberration"),
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Radius"), this.radius),
            UI.labelRow(IKey.raw("Feather"), this.feather)
        );
        this.withResetMenu(aberration, "Chromatic Aberration", this::resetAberration);

        this.panels.add(aberration, this.center);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate chromatic aberration strength, radius, feather, and optical center")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Chromatic Aberration"), () -> this.runReset(this::resetAberration));
            menu.action(Icons.REFRESH, IKey.raw("Reset Center"), () -> this.runReset(this::resetCenter));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetAberration();
        this.resetCenter();
    }


    private void resetAberration()
    {
        this.resetDouble(this.clip.strength, 0D, this.clip.strengthChannel);
        this.resetDouble(this.clip.radius, ChromaticAberrationClip.DEFAULT_RADIUS, this.clip.radiusChannel);
        this.resetDouble(this.clip.feather, ChromaticAberrationClip.DEFAULT_FEATHER, this.clip.featherChannel);
    }


    private void resetCenter()
    {
        this.resetPoint2D(
            this.clip.center,
            ChromaticAberrationClip.DEFAULT_CENTER_X,
            ChromaticAberrationClip.DEFAULT_CENTER_Y,
            this.clip.centerXChannel,
            this.clip.centerYChannel
        );
    }
}
