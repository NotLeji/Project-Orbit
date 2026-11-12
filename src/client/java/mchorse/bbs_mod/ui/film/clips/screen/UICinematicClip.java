package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.data.types.MapType;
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
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link CinematicClip}.
 */
public class UICinematicClip extends UIClip<CinematicClip>
{
    public UIButton editAll;
    public UIKeyframeEditor keyframes;
    public UIPointModule radialBlurCenter;

    public UICinematicClip(CinematicClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, this.keyframes.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("cinematic_keyframes");

        this.editAll = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.editAll.keys().register(Keys.FORMS_EDIT, () -> this.editAll.clickItself());

        this.radialBlurCenter = this.bind(
            new UIPointModule(this.editor, IKey.raw("Radial Blur Center")).only2d().contextMenu(),
            () -> this.radialBlurCenter.fill(this.clip.radialBlurCenter)
        );
        this.radialBlurCenter.x.values(0.01D, 0.001D, 0.05D);
        this.radialBlurCenter.y.values(0.01D, 0.001D, 0.05D);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Keyframe Tracks"),
            this.editAll
        ).tooltip(IKey.raw("Open timeline dope sheet to animate all cinematic tracks: Vintage film, Film Grain, Lens Distortion, VHS, and Atmosphere")));

        this.panels.add(this.radialBlurCenter);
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


    @Override
    public void applyUndoData(MapType data)
    {
        if ("cinematic_keyframes".equals(data.getString("embed")))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }

        super.applyUndoData(data);
    }


    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "cinematic_keyframes");
        }

        super.collectUndoData(data);
    }
}
