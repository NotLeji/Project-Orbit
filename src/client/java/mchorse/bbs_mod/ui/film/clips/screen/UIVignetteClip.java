package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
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
    public UITrackpad radius;
    public UIPointModule center;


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
        UIKeyframeSheet.Section gizmo = new UIKeyframeSheet.Section("vignette/gizmo", IKey.raw("Circle Gizmo"), Icons.CIRCLE, Colors.CYAN);

        return List.of(
            new TrackSpec(vignette, "color_channel", IKey.raw("Color"), Colors.WHITE & Colors.RGB, Icons.BUCKET, this.clip.colorChannel, null),
            new TrackSpec(vignette, "strength", IKey.raw("Strength"), Colors.RED, Icons.CIRCLE, this.clip.strength, null),
            new TrackSpec(gizmo, "radius", IKey.raw("Radius"), Colors.CYAN, Icons.CIRCLE, this.clip.radius, null),
            new TrackSpec(gizmo, "smoothness", IKey.raw("Smoothness"), Colors.YELLOW, Icons.FADING, this.clip.smoothness, null),
            new TrackSpec(gizmo, "center_x", IKey.raw("Center X"), Colors.RED, Icons.X, this.clip.centerX, null),
            new TrackSpec(gizmo, "center_y", IKey.raw("Center Y"), Colors.GREEN, Icons.Y, this.clip.centerY, null)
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

        this.radius = this.autoTrackpad(this.clip.radiusBase, VignetteClip.DEFAULT_RADIUS, this.clip.radius).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.radius.tooltip(IKey.raw("Inner clear radius where the vignette stays transparent"));

        this.center = this.autoPoint2D(
            IKey.raw("Vignette Center"),
            this.clip.center,
            VignetteClip.DEFAULT_CENTER_X,
            VignetteClip.DEFAULT_CENTER_Y,
            this.clip.centerX,
            this.clip.centerY,
            false
        );
        this.center.x.values(0.01D, 0.001D, 0.05D);
        this.center.y.values(0.01D, 0.001D, 0.05D);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection vignette = this.section(
            IKey.raw("Vignette"),
            this.color,
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Radius"), this.radius),
            UI.labelRow(IKey.raw("Smoothness"), this.smoothness)
        );
        this.withResetMenu(vignette, "Vignette", this::resetVignette);

        this.panels.add(vignette, this.center);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate vignette color, strength, circle gizmo radius, smoothness, and center")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Vignette"), () -> this.runReset(this::resetVignette));
            menu.action(Icons.REFRESH, IKey.raw("Reset Center"), () -> this.runReset(this::resetCenter));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetVignette();
        this.resetCenter();
    }


    private void resetVignette()
    {
        this.resetColorInt(this.clip.color, Colors.A100, this.clip.colorChannel);
        this.resetDouble(this.clip.strengthBase, 0D, this.clip.strength);
        this.resetDouble(this.clip.radiusBase, VignetteClip.DEFAULT_RADIUS, this.clip.radius);
        this.resetDouble(this.clip.smoothnessBase, VignetteClip.DEFAULT_SMOOTHNESS, this.clip.smoothness);
    }


    private void resetCenter()
    {
        this.resetPoint2D(
            this.clip.center,
            VignetteClip.DEFAULT_CENTER_X,
            VignetteClip.DEFAULT_CENTER_Y,
            this.clip.centerX,
            this.clip.centerY
        );
    }
}
