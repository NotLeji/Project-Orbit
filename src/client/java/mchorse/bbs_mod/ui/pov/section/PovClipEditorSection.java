package mchorse.bbs_mod.ui.pov.section;

import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keyframe track editor section inside {@link mchorse.bbs_mod.ui.pov.UIPovEditor} for the active {@link PovClip}.
 */
public class PovClipEditorSection extends UIElement
{
    private static final FoldState<String> EXPANDED = new FoldState<>();
    private static final Set<String> DISABLED_TRACKS = new LinkedHashSet<>();

    static
    {
        EXPANDED.set("pov_clip/camera", true);
        EXPANDED.set("pov_clip/hud", true);
    }

    private final UIProjectPanel filmPanel;
    public UIKeyframeEditor keyframeEditor;

    private PovClip activeClip;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;


    public PovClipEditorSection(UIProjectPanel filmPanel)
    {
        this.filmPanel = filmPanel;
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


    public void refresh()
    {
        this.activeClip = this.resolveTargetClip();
        this.rebuildSheets();
    }


    private PovClip resolveTargetClip()
    {
        Project film = this.filmPanel.getData();

        if (film == null)
        {
            return null;
        }

        if (this.filmPanel.cameraEditor != null && this.filmPanel.cameraEditor.getClip() instanceof PovClip selected)
        {
            return selected;
        }

        PovClip active = PovCameraClips.getActivePovClip(film.camera, this.filmPanel.getCursor());

        if (active != null)
        {
            return active;
        }

        for (Clip clip : film.camera.get())
        {
            if (clip instanceof PovClip pov)
            {
                return pov;
            }
        }

        return null;
    }


    private void rebuildSheets()
    {
        UIKeyframes lastView = this.keyframeEditor != null ? this.keyframeEditor.view : null;

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.removeFromParent();
            this.keyframeEditor = null;
        }

        Project film = this.filmPanel.getData();
        PovClip clip = this.activeClip;

        if (film == null || clip == null)
        {
            return;
        }

        List<UIKeyframeSheet> sheets = this.collectSheets(clip);
        Set<String> availableKeys = new LinkedHashSet<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            availableKeys.add(UICharactersEditor.getSheetFilterKey(sheet));
        }

        sheets.removeIf((sheet) ->
        {
            String filterKey = UICharactersEditor.getSheetFilterKey(sheet);

            return DISABLED_TRACKS.contains(Form.DISABLED_ALL)
                || DISABLED_TRACKS.contains(filterKey)
                || (sheet.id != null && DISABLED_TRACKS.contains(sheet.id));
        });

        this.keyframeEditor = new UIKeyframeEditor((consumer) -> new UIProjectKeyframes(this.filmPanel.cameraEditor, consumer)
        {
            @Override
            public long getClipOffset()
            {
                return clip.tick.get();
            }
        }).target(this.filmPanel.editArea);

        this.keyframeEditor.full(this);
        this.keyframeEditor.setUndoId("pov_clip_keyframe_editor");
        this.keyframeEditor.view.getDopeSheet().setEmptyState(UIKeys.KEYFRAMES_EMPTY_FILTERED, UIKeys.KEYFRAMES_EMPTY_FILTERED_HINT);

        boolean hadValidViewport = lastView != null && lastView.graphArea.w > 0 && lastView.getXAxis().getZoom() > 0D;

        if (hadValidViewport)
        {
            this.keyframeEditor.view.copyViewport(lastView);
        }

        this.keyframeEditor.view.rulerRenderer((context) -> UICharactersEditor.renderRuler(context, this.keyframeEditor.view, this.filmPanel.cameraEditor, film.camera, clip.tick.get()));
        this.keyframeEditor.view.duration(() -> clip.duration.get());
        this.keyframeEditor.view.context((menu) ->
        {
            menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> this.openSheetFilter(availableKeys, this.collectSheets(clip)));

            int mouseY = this.getContext() != null ? this.getContext().mouseY : 0;
            UIKeyframeSheet hovered = this.keyframeEditor.view.getGraph().getSheet(mouseY);

            if (hovered != null && !hovered.channel.isEmpty())
            {
                menu.action(Icons.CLOSE, IKey.constant("Clear " + (hovered.title == null ? hovered.id : hovered.title.get())), () ->
                {
                    this.filmPanel.cameraEditor.editMultiple(hovered.channel, KeyframeChannel::removeAll);
                    this.filmPanel.cameraEditor.markLastUndoNoMerging();
                });
            }
        });

        for (UIKeyframeSheet sheet : sheets)
        {
            this.keyframeEditor.view.addSheet(sheet);
        }

        this.keyframeEditor.view.getDopeSheet().setExpanded(EXPANDED);
        this.keyframeEditor.setTimelineVisible(this.timelineVisible);
        this.keyframeEditor.setPropertiesVisible(this.propertiesVisible);

        this.add(this.keyframeEditor);
        this.resize();

        if (!hadValidViewport && this.keyframeEditor.view.graphArea.w > 0)
        {
            this.keyframeEditor.view.resetView();
        }
    }


    private List<UIKeyframeSheet> collectSheets(PovClip clip)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        UIKeyframeSheet.Section camera = new UIKeyframeSheet.Section("pov_clip/camera", IKey.constant("POV Camera"), Icons.CAMERA, 0x40bfff);
        UIKeyframeSheet.Section hud = new UIKeyframeSheet.Section("pov_clip/hud", IKey.constant("HUD"), Icons.HOTBAR, Colors.CYAN);
        UIKeyframeSheet.Section gui = new UIKeyframeSheet.Section("pov_clip/gui", IKey.constant("GUI & Cursor"), Icons.LAYOUT, 0x40bfff);
        UIKeyframeSheet.Section layers = new UIKeyframeSheet.Section("pov_clip/layers", IKey.constant("POV Layers"), Icons.VISIBLE, Colors.GREEN);

        this.addSheet(sheets, camera, "FOV", 0x55AAFF, Icons.CAMERA, clip.fovKeyframes, clip.fov);
        this.addSheet(sheets, camera, "Perspective", Colors.ORANGE, Icons.USER, clip.perspectiveKeyframes, clip.perspective);
        this.addSheet(sheets, camera, "Head Look", Colors.YELLOW, Icons.VISIBLE, clip.headLookKeyframes, clip.headLook);
        this.addSheet(sheets, camera, "First-Person Model", Colors.GREEN, Icons.POSE, clip.firstPersonModelKeyframes, clip.firstPersonModel);
        this.addSheet(sheets, camera, "Block Outline", Colors.CYAN, Icons.BLOCK, clip.blockOutlineKeyframes, clip.blockOutline);

        this.addSheet(sheets, hud, "HUD", Colors.CYAN, Icons.HOTBAR, clip.hudKeyframes, clip.hud);
        this.addSheet(sheets, hud, "HUD Mode", Colors.YELLOW, Icons.PROPERTIES, clip.hudGameModeKeyframes, clip.hudGameMode);
        this.addSheet(sheets, hud, "Hearts", Colors.RED, Icons.HEART, clip.hudHeartsKeyframes, clip.hudHearts);
        this.addSheet(sheets, hud, "Food", Colors.ORANGE, Icons.CHICKEN, clip.hudFoodKeyframes, clip.hudFood);
        this.addSheet(sheets, hud, "Armor", Colors.LIGHTEST_GRAY, Icons.ARMOR_CHESTPLATE, clip.hudArmorKeyframes, clip.hudArmor);
        this.addSheet(sheets, hud, "Air", Colors.CYAN, Icons.BUBBLE, clip.hudAirKeyframes, clip.hudAir);
        this.addSheet(sheets, hud, "XP", Colors.GREEN, Icons.FIVE_STAR, clip.hudExperienceKeyframes, clip.hudExperience);
        this.addSheet(sheets, hud, "HUD Scale", Colors.CYAN, Icons.SCALE, clip.hudScaleKeyframes, clip.hudScale);
        this.addSheet(sheets, hud, "HUD X", Colors.CYAN, Icons.HORIZONTAL, clip.hudXKeyframes, clip.hudX);
        this.addSheet(sheets, hud, "HUD Y", Colors.CYAN, Icons.VERTICAL, clip.hudYKeyframes, clip.hudY);
        this.addSheet(sheets, hud, "Crosshair", Colors.WHITE, Icons.MORE, clip.crosshairKeyframes, clip.crosshair);

        this.addSheet(sheets, gui, "GUI", 0x40bfff, Icons.LAYOUT, clip.guiKeyframes, clip.gui);
        this.addSheet(sheets, gui, "GUI Scale", 0x40bfff, Icons.SCALE, clip.guiScaleKeyframes, clip.guiScale);
        this.addSheet(sheets, gui, "GUI X", 0x40bfff, Icons.HORIZONTAL, clip.guiXKeyframes, clip.guiX);
        this.addSheet(sheets, gui, "GUI Y", 0x40bfff, Icons.VERTICAL, clip.guiYKeyframes, clip.guiY);
        this.addSheet(sheets, gui, "Death Message", Colors.RED, Icons.SKULL, clip.deathMessageKeyframes, clip.deathMessage);
        this.addSheet(sheets, gui, "Cursor", Colors.YELLOW, Icons.CURSOR, clip.cursorKeyframes, clip.cursor);
        this.addSheet(sheets, gui, "Cursor Scale", Colors.YELLOW, Icons.SCALE, clip.cursorScaleKeyframes, clip.cursorScale);
        this.addSheet(sheets, gui, "Cursor X", Colors.YELLOW, Icons.HORIZONTAL, clip.cursorXKeyframes, clip.cursorX);
        this.addSheet(sheets, gui, "Cursor Y", Colors.YELLOW, Icons.VERTICAL, clip.cursorYKeyframes, clip.cursorY);

        this.addSheet(sheets, layers, "Hands", Colors.ORANGE, Icons.LIMB, clip.handsKeyframes, clip.hands);
        this.addSheet(sheets, layers, "Actions", Colors.GREEN, Icons.ACTION, clip.actionsKeyframes, clip.actions);
        this.addSheet(sheets, layers, "Screen Effects", 0x9d6cff, Icons.FILTER, clip.screenEffectsKeyframes, clip.screenEffects);

        return sheets;
    }


    private void addSheet(List<UIKeyframeSheet> out, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel, BaseValueBasic property)
    {
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, property).icon(icon);

        sheet.section = section;
        out.add(sheet);
    }


    private void openSheetFilter(Set<String> availableKeys, List<UIKeyframeSheet> allSheets)
    {
        Set<String> snapshot = new LinkedHashSet<>(DISABLED_TRACKS);
        Map<String, Integer> keyToColor = new HashMap<>();

        for (UIKeyframeSheet sheet : allSheets)
        {
            keyToColor.put(UICharactersEditor.getSheetFilterKey(sheet), sheet.color);
        }

        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(snapshot, availableKeys, keyToColor);

        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);
        panel.onClose((e) ->
        {
            DISABLED_TRACKS.clear();
            DISABLED_TRACKS.addAll(snapshot);
            this.rebuildSheets();
        });
    }
}
