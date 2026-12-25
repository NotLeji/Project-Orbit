package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.vfx.camera.FollowCurveClip;

/**
 * Editor panel for the {@link FollowCurveClip} camera modifier.
 */
public class UIFollowCurveClip extends UIClip<FollowCurveClip>
{
    public UIButton selector;
    public UIToggle align;
    public UIPointModule offset;
    public UIKeyframeEditor keyframes;
    public UIButton edit;


    public UIFollowCurveClip(FollowCurveClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.selector = VfxUI.tip(new UIButton(IKey.constant("Curve actor"), (b) ->
        {
            UIProjectPanel panel = this.getParent(UIProjectPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(),
                    this.clip.selector.get(), (i) -> this.clip.selector.set(i));
            }
        }), "Pick a 3D Curve actor (keyframe offset 0..1) or any replay actor (tracks its live motion)");

        this.align = VfxUI.tip(new UIToggle(IKey.constant("Align to curve"), (b) -> this.clip.align.set(b.getValue())),
            "Rotate camera forward along the curve tangent direction");
        this.offset = VfxUI.tip(new UIPointModule(this.editor, IKey.constant("Offset")).contextMenu(),
            "World-space XYZ camera offset from the curve point");

        /* Keyframe editor for the along-curve offset (embedded into the timeline area on Edit). */
        this.keyframes = new UIKeyframeEditor((consumer) -> new UIProjectKeyframes(this.editor, consumer));
        this.keyframes.view.rulerRenderer((context) ->
            UICharactersEditor.renderRuler(context, this.keyframes.view, (UIClipsPanel) this.editor,
                (Clips) this.clip.getParent(), this.clip.tick.get()));
        this.keyframes.view.single().duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("bbs_follow_curve_progress");

        this.edit = VfxUI.tip(new UIButton(IKey.constant("Edit offset keyframes"), (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.editSheet(this.keyframes.view.getGraph().getSheets().get(0));
            this.keyframes.view.getGraph().clearSelection();
        }), "Animate progress along the curve (0 = start, 1 = end)");
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(VfxUI.section(IKey.constant("Follow curve"),
            UI.label(IKey.constant("1. Pick Curve or replay actor  2. Keyframe offset (Curve only)")),
            this.selector, this.align, this.edit));
        this.panels.add(VfxUI.section(IKey.constant("Camera offset"), false, this.offset));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.align.setValue(this.clip.align.get());
        this.offset.fill(this.clip.offset);
        this.keyframes.setChannel(this.clip.progress, Colors.ACTIVE);
    }
}
