package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.DofFocusClip;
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
 * Editor panel for {@link DofFocusClip}.
 */
public class UIDofFocusClip extends UIKeyframedScreenClip<DofFocusClip>
{
    public UIPointModule point;
    public UITrackpad smoothing;


    public UIDofFocusClip(DofFocusClip clip, IUIClipsDelegate editor)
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
        return "dof_focus_keyframes";
    }


    @Override
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section focus = new UIKeyframeSheet.Section("dof/focus", IKey.raw("DoF Focus"), Icons.VISIBLE, 0x33bbff);

        return List.of(
            new TrackSpec(focus, "x", IKey.raw("Focus X"), Colors.RED, Icons.X, this.clip.xChannel, null),
            new TrackSpec(focus, "y", IKey.raw("Focus Y"), Colors.GREEN, Icons.Y, this.clip.yChannel, null),
            new TrackSpec(focus, "smoothing", IKey.raw("Smoothing"), Colors.CYAN, Icons.FADING, this.clip.smoothingChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.point = this.autoPoint2D(
            IKey.raw("Focus Point"),
            this.clip.point,
            DofFocusClip.DEFAULT_CENTER_X,
            DofFocusClip.DEFAULT_CENTER_Y,
            this.clip.xChannel,
            this.clip.yChannel,
            true
        );
        this.point.x.values(0.01D, 0.001D, 0.05D);
        this.point.y.values(0.01D, 0.001D, 0.05D);
        this.point.x.tooltip(IKey.raw("Focus horizontal coordinate (0.0 = left, 0.5 = center, 1.0 = right). Drag reticle or Alt+Click in viewport."));
        this.point.y.tooltip(IKey.raw("Focus vertical coordinate (0.0 = top, 0.5 = center, 1.0 = bottom). Drag reticle or Alt+Click in viewport."));

        this.smoothing = this.autoOverrideTrackpad(this.clip.smoothing, DofFocusClip.DEFAULT_SMOOTHING, this.clip.smoothingChannel).limit(-1D, 10D).values(0.05D, 0.01D, 0.25D);
        this.smoothing.tooltip(IKey.raw("DoF transition smoothing in seconds (-1 = shaderpack default, 0 = instant snap)"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection focusSection = this.section(
            IKey.raw("Shader Depth of Field"),
            UI.labelRow(IKey.raw("Smoothing"), this.smoothing)
        );

        this.withResetMenu(focusSection, "Shader Depth of Field", this::resetSmoothing);
        this.panels.add(this.point, focusSection);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate the focus point (rack focus) and smoothing across keyframes")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Focus Point"), () -> this.runReset(this::resetCenter));
            menu.action(Icons.REFRESH, IKey.raw("Reset Smoothing"), () -> this.runReset(this::resetSmoothing));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAll()
    {
        this.resetCenter();
        this.resetSmoothing();
    }


    private void resetCenter()
    {
        this.resetPoint2D(
            this.clip.point,
            DofFocusClip.DEFAULT_CENTER_X,
            DofFocusClip.DEFAULT_CENTER_Y,
            this.clip.xChannel,
            this.clip.yChannel
        );
    }


    private void resetSmoothing()
    {
        this.resetDouble(this.clip.smoothing, DofFocusClip.DEFAULT_SMOOTHING, this.clip.smoothingChannel);
    }
}
