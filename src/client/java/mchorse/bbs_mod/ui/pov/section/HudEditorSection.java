package mchorse.bbs_mod.ui.pov.section;

import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditorUtils;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fake HUD, hotbar, inventory, and vitals keyframe editor section inside {@code UIPovEditor}.
 */
public class HudEditorSection extends UIElement
{
    private final UIProjectPanel filmPanel;
    private final Map<String, FoldState<String>> expandedByReplay = new HashMap<>();

    public UIKeyframeEditor keyframeEditor;

    private Character replay;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;


    /**
     * Returns whether {@code channelId} is intentionally hidden from the HUD editor timeline.
     */
    public static boolean isHiddenChannel(String channelId)
    {
        return "hotbar_attack_cooldown".equals(channelId);
    }


    /**
     * Builds the ordered list of HUD, hotbar, inventory, and vitals sheets for {@code replay}.
     */
    public static List<UIKeyframeSheet> buildHudSheets(Character replay)
    {
        return replay == null ? new ArrayList<>() : buildHudSheets(replay.keyframes);
    }


    /**
     * Builds the ordered list of HUD, hotbar, inventory, and vitals sheets for {@code keyframes}.
     */
    public static List<UIKeyframeSheet> buildHudSheets(CharacterKeyframes keyframes)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        if (keyframes == null)
        {
            return sheets;
        }

        RecordedHudData hud = keyframes.hud;

        UIKeyframeSheet.Section hudSection = new UIKeyframeSheet.Section("pov_section/hud_layout", IKey.constant("HUD"), Icons.LAYOUT, 0x40bfff);
        UIKeyframeSheet.Section hotbarSection = new UIKeyframeSheet.Section("pov_section/hud_hotbar", IKey.constant("Hotbar"), Icons.HOTBAR, Colors.ORANGE);
        UIKeyframeSheet.Section vitalsSection = new UIKeyframeSheet.Section("pov_section/hud_vitals", IKey.constant("Vitals"), Icons.HEART, Colors.RED);

        UIKeyframeSheet layoutSheet = createSheet(hudSection, "Layout", Colors.GREEN, Icons.ALL_DIRECTIONS, hud.layout);

        sheets.add(layoutSheet);
        addChildSheet(sheets, hudSection, layoutSheet, "Slots", Colors.CYAN, Icons.HOTBAR, hud.slotsLayout);
        addChildSheet(sheets, hudSection, layoutSheet, "Hearts", Colors.RED, Icons.HEART, hud.heartsLayout);
        addChildSheet(sheets, hudSection, layoutSheet, "Food", Colors.ORANGE, Icons.CHICKEN, hud.foodLayout);
        addChildSheet(sheets, hudSection, layoutSheet, "Experience", Colors.GREEN, Icons.FIVE_STAR, hud.expLayout);

        addSheet(sheets, hudSection, "Visible", Colors.WHITE, Icons.VISIBLE, hud.visible);
        addSheet(sheets, hudSection, "Status Bars", Colors.CYAN, Icons.HEART, hud.statusBarsVisible);
        addSheet(sheets, hudSection, "Crosshair", Colors.WHITE, Icons.OUTLINE_SPHERE, hud.crosshair);
        addSheet(sheets, hudSection, "Absorption Flash", Colors.YELLOW, Icons.HEART_ALT, hud.absorptionFlash);
        addSheet(sheets, hudSection, "Cursor Layout", Colors.MAGENTA, Icons.POINTER, hud.cursorLayout);
        addSheet(sheets, hudSection, "Cursor Visible", Colors.WHITE, Icons.VISIBLE, hud.cursorVisible);
        addSheet(sheets, hudSection, "Cursor Item", Colors.YELLOW, Icons.BLOCK, hud.cursorItem);

        addSheet(sheets, hotbarSection, "Selected Slot", Colors.YELLOW, Icons.HOTBAR, keyframes.selectedSlot);
        addSheet(sheets, hotbarSection, "Offhand", Colors.CYAN, Icons.LIMB, keyframes.offHand);

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            addSheet(sheets, hotbarSection, "Hotbar " + (i + 1), Colors.ORANGE, Icons.BLOCK, keyframes.hotbar.get(i));
        }

        UIKeyframeSheet inventoryAnchor = createSheet(hotbarSection, "Inventory Slots", Colors.LIGHTEST_GRAY, Icons.FOLDER, hud.inventorySlots);

        sheets.add(inventoryAnchor);

        for (int i = 0; i < RecordedHudData.INVENTORY_SIZE; i++)
        {
            addChildSheet(sheets, hotbarSection, inventoryAnchor, "Inv " + (i + 1), Colors.LIGHTEST_GRAY, Icons.BLOCK, hud.inventory.get(i));
        }

        addVitalsSheets(sheets, vitalsSection, hud);

        sheets.removeIf((sheet) -> isHiddenChannel(sheet.id));

        return sheets;
    }


    private static void addVitalsSheets(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, RecordedHudData hud)
    {
        addSheet(sheets, section, "Health", Colors.RED, Icons.HEART, hud.health);
        addSheet(sheets, section, "Previous Health", 0xff8080, Icons.HEART_ALT, hud.previousHealth);
        addSheet(sheets, section, "Health Container", 0xc03030, Icons.HEART, hud.healthContainer);
        addSheet(sheets, section, "Absorption", Colors.YELLOW, Icons.HEART, hud.absorption);
        addSheet(sheets, section, "Absorption Container", 0xc0a020, Icons.HEART, hud.absorptionContainer);
        addSheet(sheets, section, "Heart Type", Colors.MAGENTA, Icons.SKULL, hud.heartType);
        addSheet(sheets, section, "Hardcore", Colors.RED, Icons.SKULL, hud.hardcore);
        addSheet(sheets, section, "Regeneration", Colors.MAGENTA, Icons.HEART, hud.regeneration);
        addSheet(sheets, section, "Armor", Colors.LIGHTEST_GRAY, Icons.ARMOR_CHESTPLATE, hud.armor);
        addSheet(sheets, section, "Hunger", Colors.ORANGE, Icons.CHICKEN, hud.hunger);
        addSheet(sheets, section, "Hunger Effect", Colors.GREEN, Icons.CHICKEN, hud.hungerEffect);
        addSheet(sheets, section, "Mount Health", Colors.ORANGE, Icons.HEART, hud.mountHealth);
        addSheet(sheets, section, "Mount Container", 0xc07030, Icons.HEART, hud.mountHealthContainer);
        addSheet(sheets, section, "Air", Colors.CYAN, Icons.BUBBLE, hud.air);
        addSheet(sheets, section, "Experience", Colors.GREEN, Icons.CURVES, hud.experience);
        addSheet(sheets, section, "Experience Level", Colors.GREEN, Icons.FONT, hud.experienceLevel);
        addSheet(sheets, section, "Heart Flash", Colors.WHITE, Icons.FADING, hud.heartFlash);
    }


    private static UIKeyframeSheet createSheet(UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, null).icon(icon);

        sheet.section = section;

        return sheet;
    }


    private static void addSheet(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        sheets.add(createSheet(section, label, color, icon, channel));
    }


    private static void addChildSheet(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, UIKeyframeSheet parent, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        UIKeyframeSheet sheet = createSheet(section, label, color, icon, channel);

        sheet.setParent(parent);
        sheets.add(sheet);
    }


    public HudEditorSection(UIProjectPanel filmPanel)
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

        List<UIKeyframeSheet> sheets = buildHudSheets(this.replay);
        Set<String> availableKeys = new LinkedHashSet<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            availableKeys.add(UICharactersEditor.getSheetFilterKey(sheet));
        }

        Set<String> disabled = this.replay.keyframes.hud.disabledTracks.get();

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
        this.keyframeEditor.setUndoId("pov_hud_keyframe_editor");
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

        Set<String> disabledSet = new LinkedHashSet<>(this.replay.keyframes.hud.disabledTracks.get());
        Map<String, Integer> keyToColor = new HashMap<>();

        for (UIKeyframeSheet listed : visibleSheets)
        {
            keyToColor.put(UICharactersEditor.getSheetFilterKey(listed), listed.color);
        }

        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(disabledSet, availableKeys, keyToColor);

        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);
        panel.onClose((e) ->
        {
            this.replay.keyframes.hud.disabledTracks.set(disabledSet);
            this.rebuildSheets();
        });
    }


    private FoldState<String> getExpandedTracks()
    {
        String key = this.replay == null ? "" : this.replay.getId();

        return this.expandedByReplay.computeIfAbsent(key, (k) ->
        {
            FoldState<String> folds = new FoldState<>();

            folds.set("pov_section/hud_layout", true);
            folds.set("pov_section/hud_hotbar", true);
            folds.set("hotbar_layout", false);
            folds.set("hotbar_inventory_slots", false);

            return folds;
        });
    }


    public UIPropTransform getEditableTransform()
    {
        return UICharactersEditorUtils.getEditableTransform(this.keyframeEditor);
    }
}
