package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.RadialBlurClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link RadialBlurClip}.
 */
public class UIRadialBlurClip extends UIClip<RadialBlurClip>
{
    public UITrackpad strength;
    public UITrackpad radius;
    public UITrackpad feather;
    public UIPointModule point;
    public UIButton edit;
    public UIKeyframeEditor keyframes;


    public UIRadialBlurClip(RadialBlurClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.strength = this.bind(new UITrackpad((v) ->
        {
            this.editor.editMultiple(this.clip.strength, (d) -> d.set(v));
        }).limit(0D, 10D).values(0.05D, 0.01D, 0.2D), () -> this.strength.setValue(this.clip.strength.get()));
        this.strength.tooltip(IKey.raw("Radial blur intensity"));

        this.radius = this.trackpad(this.clip.radius).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.radius.tooltip(IKey.raw("Inner clear radius where the image stays sharp"));

        this.feather = this.trackpad(this.clip.feather).limit(0D, 2D).values(0.02D, 0.005D, 0.1D);
        this.feather.tooltip(IKey.raw("Soft transition feather outside the clear radius"));

        this.point = this.bind(
            new UIPointModule(this.editor, IKey.raw("Center Position")).only2d().contextMenu(),
            () -> this.point.fill(this.clip.point)
        );
        this.point.x.values(0.01D, 0.001D, 0.05D);
        this.point.y.values(0.01D, 0.001D, 0.05D);
        this.point.x.tooltip(IKey.raw("Center horizontal coordinate (0.0 = left, 0.5 = center, 1.0 = right)"));
        this.point.y.tooltip(IKey.raw("Center vertical coordinate (0.0 = top, 0.5 = center, 1.0 = bottom)"));

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, this.keyframes.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("radial_blur_keyframes");

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Blur Intensity"),
            UI.labelRow(IKey.raw("Strength"), this.strength),
            UI.labelRow(IKey.raw("Radius"), this.radius),
            UI.labelRow(IKey.raw("Feather"), this.feather)
        ));
        this.panels.add(this.point);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate blur intensity, radius, feather, and center across keyframes")
        ));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.keyframes.view.removeAllSheets();

        for (KeyframeChannel<?> channel : this.clip.channels)
        {
            int sheetColor = channel.getId().hashCode() & Colors.RGB;

            this.keyframes.view.addSheet(new UIKeyframeSheet(channel.getId(), IKey.constant(channel.getId()), sheetColor, channel, null));
        }
    }
}
