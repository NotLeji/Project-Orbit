package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.tracks.TrackCatalog;
import mchorse.bbs_mod.film.replays.tracks.TrackDescriptor;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * Panel-first clip inspector for {@link PovClip} with multi-section keyframe track editor.
 */
public class UIPovClip extends UIClip<PovClip>
{
    private static final FoldState<String> SECTION_FOLDS = new FoldState<>(true);

    public UIButton selector;
    public UICirculate perspective;
    public UITrackpad fov;
    public UIButton editKeyframes;
    public UIKeyframeEditor keyframeEditor;

    public UIToggle headLook;
    public UIToggle hardcoreLook;
    public UIToggle blockOutline;

    public UIToggle hands;
    public UIToggle hud;
    public UITrackpad hudScale;
    public UITrackpad hudX;
    public UITrackpad hudY;
    public UIToggle gui;
    public UITrackpad guiScale;
    public UITrackpad guiX;
    public UITrackpad guiY;
    public UIToggle crosshair;
    public UIToggle actions;
    public UIToggle screenEffects;
    public UIToggle cursor;
    public UITrackpad cursorScale;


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

        this.selector = new UIButton(IKey.constant("Target: Select source"), (b) -> this.openSelectorMenu());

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

        this.keyframeEditor = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframeEditor.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, this.keyframeEditor.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframeEditor.view.duration(() -> this.clip.duration.get());
        this.keyframeEditor.setUndoId("pov_keyframes");

        this.editKeyframes = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.rebuildKeyframeSheets();
            this.editor.embedView(this.keyframeEditor);
            this.keyframeEditor.view.resetView();
            this.keyframeEditor.view.getGraph().clearSelection();
        });

        this.headLook = this.toggle(IKey.constant("Head look"), this.clip.headLook);
        this.hardcoreLook = this.toggle(IKey.constant("Hardcore look"), this.clip.hardcoreLook);
        this.blockOutline = this.toggle(IKey.constant("Block outline"), this.clip.blockOutline);

        this.hands = this.toggle(IKey.constant("Hands"), this.clip.hands);
        this.hud = this.toggle(IKey.constant("HUD"), this.clip.hud);
        this.hudScale = this.trackpad(this.clip.hudScale);
        this.hudScale.limit(0.05F, 10F).tooltip(IKey.constant("HUD Scale"));
        this.hudX = this.trackpad(this.clip.hudX);
        this.hudX.limit(-1000F, 1000F).tooltip(IKey.constant("HUD X Offset"));
        this.hudY = this.trackpad(this.clip.hudY);
        this.hudY.limit(-1000F, 1000F).tooltip(IKey.constant("HUD Y Offset"));
        this.gui = this.toggle(IKey.constant("GUI"), this.clip.gui);
        this.guiScale = this.trackpad(this.clip.guiScale);
        this.guiScale.limit(0.05F, 10F).tooltip(IKey.constant("GUI Scale"));
        this.guiX = this.trackpad(this.clip.guiX);
        this.guiX.limit(-1000F, 1000F).tooltip(IKey.constant("GUI X Offset"));
        this.guiY = this.trackpad(this.clip.guiY);
        this.guiY.limit(-1000F, 1000F).tooltip(IKey.constant("GUI Y Offset"));
        this.crosshair = this.toggle(IKey.constant("Crosshair"), this.clip.crosshair);
        this.actions = this.toggle(IKey.constant("Actions"), this.clip.actions);
        this.screenEffects = this.toggle(IKey.constant("Screen effects"), this.clip.screenEffects);
        this.cursor = this.toggle(IKey.constant("Cursor"), this.clip.cursor);
        this.cursorScale = this.trackpad(this.clip.cursorScale);
        this.cursorScale.limit(0.05F, 10F).tooltip(IKey.constant("Cursor Scale"));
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
            UI.label(IKey.constant("HUD Size & Offset")),
            this.hudScale,
            UI.row(this.hudX, this.hudY),
            this.gui,
            UI.label(IKey.constant("GUI Size & Offset")),
            this.guiScale,
            UI.row(this.guiX, this.guiY),
            this.crosshair,
            this.actions,
            this.screenEffects,
            this.cursor,
            UI.label(IKey.constant("Cursor Size")),
            this.cursorScale
        ));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.updateSelectorLabel();
        this.rebuildKeyframeSheets();
    }


    @Override
    public void applyUndoData(MapType data)
    {
        if ("pov_keyframes".equals(data.getString("embed")))
        {
            this.rebuildKeyframeSheets();
            this.editor.embedView(this.keyframeEditor);
            this.keyframeEditor.view.resetView();
        }

        super.applyUndoData(data);
    }


    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframeEditor.hasParent())
        {
            data.putString("embed", "pov_keyframes");
        }

        super.collectUndoData(data);
    }


    private void rebuildKeyframeSheets()
    {
        this.keyframeEditor.view.removeAllSheets();

        UIKeyframeSheet.Section camera = new UIKeyframeSheet.Section("pov_clip/camera", IKey.constant("POV Camera"), Icons.CAMERA, 0x40bfff);
        UIKeyframeSheet.Section layers = new UIKeyframeSheet.Section("pov_clip/layers", IKey.constant("POV Layers"), Icons.VISIBLE, Colors.GREEN);

        this.addSheet(camera, "FOV", 0x55AAFF, Icons.CAMERA, this.clip.fovKeyframes, this.clip.fov);
        this.addSheet(camera, "Perspective", Colors.ORANGE, Icons.USER, this.clip.perspectiveKeyframes, this.clip.perspective);
        this.addSheet(camera, "Head Look", Colors.YELLOW, Icons.VISIBLE, this.clip.headLookKeyframes, this.clip.headLook);
        this.addSheet(camera, "Hardcore Look", Colors.RED, Icons.LIMB, this.clip.hardcoreLookKeyframes, this.clip.hardcoreLook);
        this.addSheet(camera, "Block Outline", Colors.CYAN, Icons.BLOCK, this.clip.blockOutlineKeyframes, this.clip.blockOutline);

        this.addSheet(layers, "Hands", Colors.ORANGE, Icons.LIMB, this.clip.handsKeyframes, this.clip.hands);
        this.addSheet(layers, "HUD", Colors.CYAN, Icons.HOTBAR, this.clip.hudKeyframes, this.clip.hud);
        this.addSheet(layers, "HUD Scale", Colors.CYAN, Icons.SCALE, this.clip.hudScaleKeyframes, this.clip.hudScale);
        this.addSheet(layers, "HUD X", Colors.CYAN, Icons.HORIZONTAL, this.clip.hudXKeyframes, this.clip.hudX);
        this.addSheet(layers, "HUD Y", Colors.CYAN, Icons.VERTICAL, this.clip.hudYKeyframes, this.clip.hudY);
        this.addSheet(layers, "GUI", 0x40bfff, Icons.LAYOUT, this.clip.guiKeyframes, this.clip.gui);
        this.addSheet(layers, "GUI Scale", 0x40bfff, Icons.SCALE, this.clip.guiScaleKeyframes, this.clip.guiScale);
        this.addSheet(layers, "GUI X", 0x40bfff, Icons.HORIZONTAL, this.clip.guiXKeyframes, this.clip.guiX);
        this.addSheet(layers, "GUI Y", 0x40bfff, Icons.VERTICAL, this.clip.guiYKeyframes, this.clip.guiY);
        this.addSheet(layers, "Crosshair", Colors.WHITE, Icons.MORE, this.clip.crosshairKeyframes, this.clip.crosshair);
        this.addSheet(layers, "Actions", Colors.GREEN, Icons.ACTION, this.clip.actionsKeyframes, this.clip.actions);
        this.addSheet(layers, "Screen Effects", 0x9d6cff, Icons.FILTER, this.clip.screenEffectsKeyframes, this.clip.screenEffects);
        this.addSheet(layers, "Cursor", Colors.YELLOW, Icons.CURSOR, this.clip.cursorKeyframes, this.clip.cursor);
        this.addSheet(layers, "Cursor Scale", Colors.YELLOW, Icons.SCALE, this.clip.cursorScaleKeyframes, this.clip.cursorScale);

        Replay targetReplay = this.resolveTargetReplay();

        if (targetReplay != null)
        {
            this.addHandKeyframeSheets(targetReplay);
        }

        this.keyframeEditor.view.getDopeSheet().setExpanded(SECTION_FOLDS);
    }


    private Replay resolveTargetReplay()
    {
        UIFilmPanel filmPanel = this.getParent(UIFilmPanel.class);
        Film film = filmPanel == null ? null : filmPanel.getData();

        return PovCameraClips.resolveReplay(film, this.clip);
    }


    private void addHandKeyframeSheets(Replay replay)
    {
        RecordedHandData hand = replay.keyframes.hand;

        UIKeyframeSheet.Section handSection = new UIKeyframeSheet.Section("pov_section/hand", IKey.constant("Hand"), Icons.LIMB, 0x40bfff);
        UIKeyframeSheet.Section poseSection = new UIKeyframeSheet.Section("pov_section/pose", IKey.constant("Hand Pose"), Icons.POSE, Colors.ORANGE);
        UIKeyframeSheet.Section playbackSection = new UIKeyframeSheet.Section("pov_section/playback", IKey.constant("Hand Playback"), Icons.TIME, Colors.GREEN);

        this.addSheet(handSection, "Visible", Colors.WHITE, Icons.VISIBLE, hand.visible);
        this.addSheet(handSection, "Model", 0x9d6cff, Icons.MORPH, hand.model);
        this.addSheet(handSection, "Texture", Colors.CYAN, Icons.BUCKET, hand.texture);
        this.addSheet(handSection, "Color", Colors.YELLOW, Icons.COLOR, hand.color);
        this.addSheet(handSection, "Camera Offset", Colors.GREEN, Icons.CAMERA, hand.cameraOffset);
        this.addSheet(handSection, "Main Arm", Colors.CYAN, Icons.LIMB, hand.mainArm);
        this.addSheet(handSection, "World Interaction", Colors.ORANGE, Icons.BLOCK, hand.worldInteraction);
        this.addSheet(handSection, "Replay Interaction", Colors.MAGENTA, Icons.PLAYER, hand.replayInteraction);
        this.addSheet(handSection, "Color Overlay", Colors.RED, Icons.COLOR, hand.colorOverlay);

        Form effectiveBase = HandSampler.resolveBaseForm(replay);
        ModelForm modelBase = effectiveBase instanceof ModelForm modelForm ? modelForm : null;

        this.addSheet(poseSection, "Pose", Colors.ORANGE, Icons.POSE, hand.pose, modelBase != null ? modelBase.pose : null);
        this.addSheet(poseSection, "Item Pose", Colors.CYAN, Icons.BLOCK, hand.itemPose, null);
        this.addSheet(poseSection, "Right Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.rightHandVisible);
        this.addSheet(poseSection, "Right Hand Pose", Colors.RED, Icons.POSE, hand.rightPose);
        this.addSheet(poseSection, "Left Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.leftHandVisible);
        this.addSheet(poseSection, "Left Hand Pose", Colors.BLUE, Icons.POSE, hand.leftPose);

        if (effectiveBase != null)
        {
            List<TrackDescriptor> boneCatalog = TrackCatalog.forPart(effectiveBase, hand.handPoseTracks, "");
            List<UIKeyframeSheet> boneSheets = new ArrayList<>();

            UIReplaysEditorUtils.buildSheets(boneCatalog, boneSheets);

            for (UIKeyframeSheet sheet : boneSheets)
            {
                if (sheet.section == null)
                {
                    sheet.section = poseSection;
                }

                this.keyframeEditor.view.addSheet(sheet);
            }
        }

        this.addSheet(playbackSection, "Right Swing", Colors.RED, Icons.FORWARD, hand.rightSwingProgress);
        this.addSheet(playbackSection, "Left Swing", Colors.BLUE, Icons.FORWARD, hand.leftSwingProgress);
        this.addSheet(playbackSection, "Main Equip", Colors.ORANGE, Icons.ARROW_DOWN, hand.mainEquip);
        this.addSheet(playbackSection, "Off Equip", Colors.CYAN, Icons.ARROW_DOWN, hand.offEquip);
        this.addSheet(playbackSection, "Active Hand", Colors.YELLOW, Icons.LIMB, hand.activeHand);
        this.addSheet(playbackSection, "Active Item", Colors.GREEN, Icons.BLOCK, hand.activeItem);
        this.addSheet(playbackSection, "Use Particles", Colors.MAGENTA, Icons.PARTICLE, hand.showUseParticles);
        this.addSheet(playbackSection, "Use Time", Colors.CYAN, Icons.STOPWATCH, hand.useTime);
        this.addSheet(playbackSection, "Bob Phase", Colors.GREEN, Icons.CURVES, hand.bobPhase);
        this.addSheet(playbackSection, "Bob Strength", Colors.YELLOW, Icons.CURVES, hand.bobStrength);
        this.addSheet(playbackSection, "Render Yaw", Colors.YELLOW, Icons.VERTICAL, hand.renderYaw);
        this.addSheet(playbackSection, "Render Pitch", Colors.CYAN, Icons.HORIZONTAL, hand.renderPitch);
    }


    private void addSheet(UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        this.addSheet(section, label, color, icon, channel, null);
    }


    private void addSheet(UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel, BaseValueBasic property)
    {
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, property).icon(icon);

        sheet.section = section;
        this.keyframeEditor.view.addSheet(sheet);
    }


    private void openSelectorMenu()
    {
        UIFilmPanel filmPanel = this.getParent(UIFilmPanel.class);
        Film film = filmPanel == null ? null : filmPanel.getData();

        this.getContext().replaceContextMenu((menu) ->
        {
            if (film != null)
            {
                List<Replay> replays = film.replays.getList();

                for (int i = 0; i < replays.size(); i++)
                {
                    int index = i;
                    Replay replay = replays.get(i);

                    menu.action(Icons.USER, IKey.constant(index + ": " + replay.getName()), () ->
                    {
                        this.editor.editMultiple(this.clip.selector, (value) -> value.set(index));
                        this.updateSelectorLabel();
                        this.rebuildKeyframeSheets();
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
            this.selector.label = IKey.constant("Target: Select source");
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
