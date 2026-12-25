package mchorse.bbs_mod.ui.pov.section;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackCatalog;
import mchorse.bbs_mod.film.replays.tracks.TrackDescriptor;
import mchorse.bbs_mod.film.replays.tracks.TrackKind;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.hand.HandBoneHierarchy;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditorUtils;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseTransformKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * First-person hand keyframe editor section inside {@code UIPovEditor}.
 */
public class HandEditorSection extends UIElement
{
    private final UIProjectPanel filmPanel;
    private final Map<String, FoldState<String>> expandedByReplay = new HashMap<>();

    public UIKeyframeEditor keyframeEditor;

    private Character replay;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;


    public HandEditorSection(UIProjectPanel filmPanel)
    {
        this.filmPanel = filmPanel;
    }


    public void setReplay(Character replay)
    {
        this.replay = replay;
        this.rebuildSheets();
    }


    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setTimelineVisible(visible);
        }
    }


    public void setPropertiesVisible(boolean visible)
    {
        this.propertiesVisible = visible;

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setPropertiesVisible(visible);
        }
    }


    public void rebuildSheets()
    {
        UIKeyframes lastView = this.keyframeEditor != null ? this.keyframeEditor.view : null;

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.removeFromParent();
            this.keyframeEditor = null;
        }

        Project film = this.filmPanel.getData();

        if (this.replay == null || film == null)
        {
            return;
        }

        List<UIKeyframeSheet> sheets = this.collectSheets();
        Set<String> availableKeys = new LinkedHashSet<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            availableKeys.add(UICharactersEditor.getSheetFilterKey(sheet));
        }

        Set<String> disabled = this.replay.keyframes.hand.disabledTracks.get();

        sheets.removeIf((sheet) ->
        {
            String filterKey = UICharactersEditor.getSheetFilterKey(sheet);

            return disabled.contains(Form.DISABLED_ALL)
                || disabled.contains(filterKey)
                || (sheet.id != null && disabled.contains(sheet.id));
        });

        UICharactersEditorUtils.pruneTree(sheets);

        this.keyframeEditor = new UIKeyframeEditor((consumer) -> new UIProjectKeyframes(this.filmPanel.cameraEditor, consumer).absolute())
            .target(this.filmPanel.editArea);
        this.keyframeEditor.full(this);
        this.keyframeEditor.setUndoId("pov_hand_keyframe_editor");
        this.keyframeEditor.view.getDopeSheet().setEmptyState(UIKeys.KEYFRAMES_EMPTY_FILTERED, UIKeys.KEYFRAMES_EMPTY_FILTERED_HINT);

        boolean hadValidViewport = lastView != null && lastView.graphArea.w > 0 && lastView.getXAxis().getZoom() > 0D;

        if (hadValidViewport)
        {
            this.keyframeEditor.view.copyViewport(lastView);
        }

        this.keyframeEditor.view.rulerRenderer((context) -> UICharactersEditor.renderRuler(context, this.keyframeEditor.view, this.filmPanel.cameraEditor, film.camera, 0));
        this.keyframeEditor.view.duration(() -> film.camera.calculateDuration());
        this.keyframeEditor.view.context((menu) ->
        {
            menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> this.openSheetFilter(availableKeys, sheets));
        });

        for (UIKeyframeSheet sheet : sheets)
        {
            this.keyframeEditor.view.addSheet(sheet);
        }

        this.keyframeEditor.view.getDopeSheet().setExpanded(this.getExpandedTracks());
        this.keyframeEditor.setTimelineVisible(this.timelineVisible);
        this.keyframeEditor.setPropertiesVisible(this.propertiesVisible);

        this.add(this.keyframeEditor);
        this.resize();

        if (!hadValidViewport && this.keyframeEditor.view.graphArea.w > 0)
        {
            this.keyframeEditor.view.resetView();
        }
    }


    private void openSheetFilter(Set<String> availableKeys, List<UIKeyframeSheet> visibleSheets)
    {
        if (this.replay == null)
        {
            return;
        }

        Set<String> disabledSet = new LinkedHashSet<>(this.replay.keyframes.hand.disabledTracks.get());
        Map<String, Integer> keyToColor = new HashMap<>();

        for (UIKeyframeSheet listed : visibleSheets)
        {
            keyToColor.put(UICharactersEditor.getSheetFilterKey(listed), listed.color);
        }

        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(disabledSet, availableKeys, keyToColor);

        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);
        panel.onClose((e) ->
        {
            this.replay.keyframes.hand.disabledTracks.set(disabledSet);
            this.rebuildSheets();
        });
    }


    private FoldState<String> getExpandedTracks()
    {
        String key = this.replay == null ? "" : this.replay.getId();

        return this.expandedByReplay.computeIfAbsent(key, (k) ->
        {
            FoldState<String> folds = new FoldState<>();

            folds.set("pov_section/hand", true);
            folds.set("pov_section/pose", true);

            return folds;
        });
    }


    private List<UIKeyframeSheet> collectSheets()
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        RecordedHandData hand = this.replay.keyframes.hand;

        UIKeyframeSheet.Section handSection = new UIKeyframeSheet.Section("pov_section/hand", IKey.constant("Hand"), Icons.LIMB, 0x40bfff);
        UIKeyframeSheet.Section poseSection = new UIKeyframeSheet.Section("pov_section/pose", IKey.constant("Pose"), Icons.POSE, Colors.ORANGE);
        UIKeyframeSheet.Section playbackSection = new UIKeyframeSheet.Section("pov_section/playback", IKey.constant("Playback"), Icons.TIME, Colors.GREEN);

        this.addSheet(sheets, handSection, "Visible", Colors.WHITE, Icons.VISIBLE, hand.visible);
        this.addSheet(sheets, handSection, "Model", 0x9d6cff, Icons.MORPH, hand.model);
        this.addSheet(sheets, handSection, "Texture", Colors.CYAN, Icons.BUCKET, hand.texture);
        this.addSheet(sheets, handSection, "Color", Colors.YELLOW, Icons.COLOR, hand.color);
        this.addSheet(sheets, handSection, "Camera Offset", Colors.GREEN, Icons.CAMERA, hand.cameraOffset);
        this.addSheet(sheets, handSection, "Main Arm", Colors.CYAN, Icons.LIMB, hand.mainArm);
        this.addSheet(sheets, handSection, "World Interaction", Colors.ORANGE, Icons.BLOCK, hand.worldInteraction);
        this.addSheet(sheets, handSection, "Replay Interaction", Colors.MAGENTA, Icons.PLAYER, hand.replayInteraction);
        this.addSheet(sheets, handSection, "Color Overlay", Colors.RED, Icons.COLOR, hand.colorOverlay);

        Form effectiveBase = HandSampler.resolveBaseForm(this.replay);
        ModelForm modelBase = effectiveBase instanceof ModelForm modelForm ? modelForm : null;

        this.addSheet(sheets, poseSection, "Pose", Colors.ORANGE, Icons.POSE, hand.pose, modelBase != null ? modelBase.pose : null);
        this.addSheet(sheets, poseSection, "Item Pose", Colors.CYAN, Icons.BLOCK, hand.itemPose, null);
        this.addSheet(sheets, poseSection, "Right Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.rightHandVisible);
        this.addSheet(sheets, poseSection, "Right Hand Pose (Main)", Colors.RED, Icons.POSE, hand.rightPose);
        this.addSheet(sheets, poseSection, "Left Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.leftHandVisible);
        this.addSheet(sheets, poseSection, "Left Hand Pose (Off)", Colors.BLUE, Icons.POSE, hand.leftPose);

        if (effectiveBase != null)
        {
            List<TrackDescriptor> boneCatalog = TrackCatalog.forPart(effectiveBase, hand.handPoseTracks, "");
            IBoneHierarchy hierarchy = FormUtilsClient.getBoneHierarchy(effectiveBase);
            HandBoneHierarchy handBones = hierarchy == null ? null : new HandBoneHierarchy(hierarchy, HandBoneUtils.resolveMainBone(effectiveBase), HandBoneUtils.resolveOffhandBone(effectiveBase));
            boolean hasHandBones = handBones != null && !handBones.getRootGroupKeys().isEmpty();

            if (hasHandBones)
            {
                boneCatalog.removeIf((descriptor) ->
                {
                    if (descriptor.channel() != null && !descriptor.channel().isEmpty())
                    {
                        return false;
                    }

                    if (!descriptor.id().is(TrackKind.BONE) && !descriptor.id().is(TrackKind.BONE_CONSTRAINT))
                    {
                        return true;
                    }

                    return !handBones.isHandBone(descriptor.id().subject());
                });
            }

            List<UIKeyframeSheet> boneSheets = new ArrayList<>();

            UICharactersEditorUtils.buildSheets(boneCatalog, boneSheets);

            for (UIKeyframeSheet sheet : boneSheets)
            {
                if (sheet.section == null)
                {
                    sheet.section = poseSection;
                }

                sheets.add(sheet);
            }
        }

        this.addSheet(sheets, playbackSection, "Right Swing", Colors.RED, Icons.FORWARD, hand.rightSwingProgress);
        this.addSheet(sheets, playbackSection, "Left Swing", Colors.BLUE, Icons.FORWARD, hand.leftSwingProgress);
        this.addSheet(sheets, playbackSection, "Main Equip", Colors.ORANGE, Icons.ARROW_DOWN, hand.mainEquip);
        this.addSheet(sheets, playbackSection, "Off Equip", Colors.CYAN, Icons.ARROW_DOWN, hand.offEquip);
        this.addSheet(sheets, playbackSection, "Active Hand", Colors.YELLOW, Icons.LIMB, hand.activeHand);
        this.addSheet(sheets, playbackSection, "Active Item", Colors.GREEN, Icons.BLOCK, hand.activeItem);
        this.addSheet(sheets, playbackSection, "Use Particles", Colors.MAGENTA, Icons.PARTICLE, hand.showUseParticles);
        this.addSheet(sheets, playbackSection, "Use Time", Colors.CYAN, Icons.STOPWATCH, hand.useTime);
        this.addSheet(sheets, playbackSection, "Bob Phase", Colors.GREEN, Icons.CURVES, hand.bobPhase);
        this.addSheet(sheets, playbackSection, "Bob Strength", Colors.YELLOW, Icons.CURVES, hand.bobStrength);
        this.addSheet(sheets, playbackSection, "Render Yaw", Colors.YELLOW, Icons.VERTICAL, hand.renderYaw);
        this.addSheet(sheets, playbackSection, "Render Pitch", Colors.CYAN, Icons.HORIZONTAL, hand.renderPitch);

        return sheets;
    }


    private void addSheet(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        this.addSheet(sheets, section, label, color, icon, channel, null);
    }


    private void addSheet(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel, BaseValueBasic property)
    {
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, property).icon(icon);

        sheet.section = section;
        sheets.add(sheet);
    }


    /**
     * Returns the selected POV bone name and transform space when a bone/pose editor is active.
     */
    public Pair<String, TransformSpace> getSelectedBone()
    {
        if (this.keyframeEditor == null || this.keyframeEditor.editor == null)
        {
            return null;
        }

        Pair<String, TransformSpace> bone = this.keyframeEditor.getBone();

        if (bone != null)
        {
            return bone;
        }

        if (this.keyframeEditor.editor instanceof UIPoseKeyframeFactory poseFactory)
        {
            String current = poseFactory.poseEditor.groups.list.getCurrentFirst();

            if (current != null && !current.isEmpty())
            {
                return new Pair<>(current, poseFactory.poseEditor.transform.getSpace());
            }

            UIKeyframeSheet sheet = this.keyframeEditor.view.getGraph().getSheet(poseFactory.getKeyframe());
            String channelId = sheet != null && sheet.channel != null ? sheet.channel.getId() : null;

            if ("pov_hand_item_pose".equals(channelId))
            {
                return new Pair<>(HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM, poseFactory.poseEditor.transform.getSpace());
            }
        }

        if (this.keyframeEditor.editor instanceof UIPoseTransformKeyframeFactory poseTransform && this.replay != null)
        {
            UIKeyframeSheet sheet = this.keyframeEditor.view.getGraph().getSheet(poseTransform.getKeyframe());
            String channelId = sheet != null && sheet.channel != null ? sheet.channel.getId() : null;

            if ("pov_hand_right_pose".equals(channelId) || "pov_hand_left_pose".equals(channelId))
            {
                Form effectiveBase = HandSampler.resolveBaseForm(this.replay);
                float tick = this.replay.getTick(this.filmPanel.getCursor());
                boolean leftMain = !this.replay.keyframes.hand.mainArm.isEmpty() && Boolean.TRUE.equals(this.replay.keyframes.hand.mainArm.interpolate(tick));
                String rightBone = leftMain ? HandBoneUtils.resolveOffhandBone(effectiveBase) : HandBoneUtils.resolveMainBone(effectiveBase);
                String leftBone = leftMain ? HandBoneUtils.resolveMainBone(effectiveBase) : HandBoneUtils.resolveOffhandBone(effectiveBase);
                String targetBone = "pov_hand_right_pose".equals(channelId) ? rightBone : leftBone;

                return new Pair<>(targetBone, poseTransform.transform.getSpace());
            }
        }

        return null;
    }


    public UIPropTransform getEditableTransform()
    {
        return UICharactersEditorUtils.getEditableTransform(this.keyframeEditor);
    }


    public void selectBone(String bone, boolean insert)
    {
        if (this.keyframeEditor == null || bone == null || bone.isEmpty())
        {
            return;
        }

        Form effectiveBase = HandSampler.resolveBaseForm(this.replay);

        if (effectiveBase != null)
        {
            UICharactersEditorUtils.pickForm(this.keyframeEditor, this.filmPanel, effectiveBase, bone, insert);
        }
    }
}
