package mchorse.bbs_mod.ui.pov.section;

import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackCatalog;
import mchorse.bbs_mod.film.replays.tracks.TrackDescriptor;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.pov.hand.HandSampler;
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
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Pair;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * POV body-part keyframe editor section operating on {@code pov_base_form} and
 * {@code pov_bodypart_tracks}.
 */
public class BodyPartEditorSection extends UIElement
{
    private final UIProjectPanel filmPanel;
    private final Map<String, FoldState<String>> expandedByReplay = new HashMap<>();

    public UIKeyframeEditor keyframeEditor;

    private Character replay;
    private String selectedPartPath = "";
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;


    public BodyPartEditorSection(UIProjectPanel filmPanel)
    {
        this.filmPanel = filmPanel;
    }


    public void setReplay(Character replay, String partPath)
    {
        this.replay = replay;
        this.selectedPartPath = partPath == null ? "" : partPath;
        this.rebuildSheets();
    }


    public void selectBodyPart(String partPath)
    {
        String normalized = partPath == null ? "" : partPath;

        if (this.selectedPartPath.equals(normalized) && this.keyframeEditor != null)
        {
            return;
        }

        this.selectedPartPath = normalized;
        this.rebuildSheets();
    }


    public String getSelectedPartPath()
    {
        return this.selectedPartPath;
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
        Form baseForm = this.replay == null ? null : HandSampler.resolveBaseForm(this.replay);

        if (this.replay == null || film == null || baseForm == null)
        {
            return;
        }

        List<TrackDescriptor> catalog = TrackCatalog.forPart(baseForm, this.replay.keyframes.hand.bodypartTracks, this.selectedPartPath);
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        UICharactersEditorUtils.buildSheets(catalog, sheets);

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
        this.keyframeEditor.setUndoId("pov_bodypart_keyframe_editor");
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
            int mouseY = this.getContext().mouseY;
            UIKeyframeSheet sheet = this.keyframeEditor.view.getGraph().getSheet(mouseY);

            UICharactersEditorUtils.addOverlayTrackAction(menu, sheet, (parent) ->
            {
                this.getExpandedTracks().set(parent.toKey(), true);
                this.rebuildSheets();
            });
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

        return this.expandedByReplay.computeIfAbsent(key, (k) -> new FoldState<>());
    }


    public Pair<String, TransformSpace> getSelectedBone()
    {
        return this.keyframeEditor == null ? null : this.keyframeEditor.getBone();
    }


    public UIPropTransform getEditableTransform()
    {
        return UICharactersEditorUtils.getEditableTransform(this.keyframeEditor);
    }
}
