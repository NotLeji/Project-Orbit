package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.List;

/**
 * Panel-first clip inspector for {@link PovClip} with embedded FOV keyframe track editor.
 */
public class UIPovClip extends UIClip<PovClip>
{
    public UIButton selector;
    public UICirculate perspective;
    public UITrackpad fov;
    public UIButton editKeyframes;
    public UIKeyframeEditor fovEditor;

    public UIToggle headLook;
    public UIToggle hardcoreLook;
    public UIToggle blockOutline;

    public UIToggle hands;
    public UIToggle hud;
    public UIToggle crosshair;
    public UIToggle actions;
    public UIToggle screenEffects;
    public UIToggle cursor;
    public UIToggle cameraShake;


    public UIPovClip(PovClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected boolean hasKeyframeTracks()
    {
        return true;
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.selector = new UIButton(IKey.constant("Target: Auto (-1)"), (b) -> this.openSelectorMenu());

        this.perspective = new UICirculate((b) ->
        {
            this.clip.setPerspective(b.getValue());
            this.hands.setValue(this.clip.hands.get());
            this.crosshair.setValue(this.clip.crosshair.get());
        });
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON);
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK);
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT);
        this.bind(this.perspective, () -> this.perspective.setValue(this.clip.perspective.get()));

        this.fov = this.trackpad(this.clip.fov);
        this.fov.limit(1F, 180F);

        this.fovEditor = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.fovEditor.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, this.fovEditor.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.fovEditor.view.single().duration(() -> this.clip.duration.get());
        this.fovEditor.setUndoId("pov_fov_keyframes");

        this.editKeyframes = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.editor.embedView(this.fovEditor);
            this.fovEditor.view.resetView();
            this.fovEditor.view.getGraph().clearSelection();
        });

        this.headLook = this.toggle(IKey.constant("Head look"), this.clip.headLook);
        this.hardcoreLook = this.toggle(IKey.constant("Hardcore look"), this.clip.hardcoreLook);
        this.blockOutline = this.toggle(IKey.constant("Block outline"), this.clip.blockOutline);

        this.hands = this.toggle(IKey.constant("Hands"), this.clip.hands);
        this.hud = this.toggle(IKey.constant("HUD"), this.clip.hud);
        this.crosshair = this.toggle(IKey.constant("Crosshair"), this.clip.crosshair);
        this.actions = this.toggle(IKey.constant("Actions"), this.clip.actions);
        this.screenEffects = this.toggle(IKey.constant("Screen effects"), this.clip.screenEffects);
        this.cursor = this.toggle(IKey.constant("Cursor"), this.clip.cursor);
        this.cameraShake = this.toggle(IKey.constant("Camera shake"), this.clip.cameraShake);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("POV Camera"),
            this.selector,
            UI.label(IKey.constant("Perspective")),
            this.perspective,
            UI.label(UIKeys.CAMERA_PANELS_FOV),
            this.fov,
            this.editKeyframes,
            this.headLook,
            this.hardcoreLook,
            this.blockOutline
        ));

        this.panels.add(this.section(
            IKey.constant("POV Layers"),
            this.hands,
            this.hud,
            this.crosshair,
            this.actions,
            this.screenEffects,
            this.cursor,
            this.cameraShake
        ));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.updateSelectorLabel();
        this.fovEditor.setChannel(this.clip.fovKeyframes, 0x55AAFF);
    }


    @Override
    public void applyUndoData(MapType data)
    {
        if ("pov_fov_keyframes".equals(data.getString("embed")))
        {
            this.editor.embedView(this.fovEditor);
            this.fovEditor.view.resetView();
        }

        super.applyUndoData(data);
    }


    @Override
    public void collectUndoData(MapType data)
    {
        if (this.fovEditor.hasParent())
        {
            data.putString("embed", "pov_fov_keyframes");
        }

        super.collectUndoData(data);
    }


    private void openSelectorMenu()
    {
        UIFilmPanel filmPanel = this.getParent(UIFilmPanel.class);
        Film film = filmPanel == null ? null : filmPanel.getData();

        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.VISIBLE, IKey.constant("Auto (First-person replay)"), () ->
            {
                this.clip.selector.set(-1);
                this.updateSelectorLabel();
            });

            if (film != null)
            {
                List<Replay> replays = film.replays.getList();

                for (int i = 0; i < replays.size(); i++)
                {
                    int index = i;
                    Replay replay = replays.get(i);

                    menu.action(Icons.USER, IKey.constant(index + ": " + replay.getName()), () ->
                    {
                        this.clip.selector.set(index);
                        this.updateSelectorLabel();
                    });
                }
            }
        });
    }


    private void updateSelectorLabel()
    {
        int index = this.clip.selector.get();
        UIFilmPanel filmPanel = this.getParent(UIFilmPanel.class);
        Film film = filmPanel == null ? null : filmPanel.getData();

        if (index < 0)
        {
            this.selector.label = IKey.constant("Target: Auto (-1)");
        }
        else if (film != null && index < film.replays.getList().size())
        {
            this.selector.label = IKey.constant("Target: " + index + " (" + film.replays.getList().get(index).getName() + ")");
        }
        else
        {
            this.selector.label = IKey.constant("Target: " + index);
        }
    }
}
