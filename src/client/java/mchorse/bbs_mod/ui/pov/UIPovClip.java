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
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Panel-first clip inspector for {@link PovClip} with Lumetri-style auto-keyframed controls,
 * right-click reset menus, filterable clip tracks, and film-absolute hand keyframe access.
 */
public class UIPovClip extends UIClip<PovClip>
{
    private static final FoldState<String> SECTION_FOLDS = new FoldState<>(true);
    private static final Set<String> DISABLED_CLIP_TRACKS = new LinkedHashSet<>();
    private static final Set<String> DISABLED_HAND_TRACKS = new LinkedHashSet<>();

    public UIButton selector;
    public UICirculate perspective;
    public UITrackpad fov;
    public UIButton editKeyframes;
    public UIButton editHandKeyframes;
    public UIKeyframeEditor keyframeEditor;
    public UIKeyframeEditor handKeyframeEditor;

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
            int next = b.getValue();

            if (this.isAutoTrackEnabled())
            {
                float tick = this.getRelativeCursor();
                boolean firstPerson = next == 0;

                this.editor.editMultiple(this.clip.perspectiveKeyframes, (ch) -> ch.insert(tick, next));
                this.editor.editMultiple(this.clip.handsKeyframes, (ch) -> ch.insert(tick, firstPerson));
                this.editor.editMultiple(this.clip.crosshairKeyframes, (ch) -> ch.insert(tick, firstPerson));
            }
            else
            {
                this.clip.setPerspective(next);
            }

            this.hands.setValue(this.evalBool(this.clip.handsKeyframes, this.clip.hands));
            this.crosshair.setValue(this.evalBool(this.clip.crosshairKeyframes, this.clip.crosshair));
        });
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON);
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK);
        this.perspective.addLabel(UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT);
        this.withResetMenu(this.perspective, "Perspective", this::resetPerspective);
        this.bind(this.perspective, () ->
        {
            int val = this.clip.perspectiveKeyframes.isEmpty()
                ? this.clip.perspective.get()
                : MathUtils.clamp(this.clip.perspectiveKeyframes.interpolate(this.getRelativeCursor()), 0, 2);

            this.perspective.setValue(val);
        });

        this.fov = this.autoFloatTrackpad(this.clip.fov, 70F, this.clip.fovKeyframes, "FOV", 1F, 180F, 1D, 0.25D, 5D);
        this.fov.tooltip(IKey.constant("Field of View (right-click to reset)"));

        this.keyframeEditor = this.createClipKeyframeEditor();
        this.handKeyframeEditor = this.createHandKeyframeEditor();

        this.editKeyframes = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.rebuildKeyframeSheets();
            this.openEmbeddedEditor(this.keyframeEditor);
        });

        this.editHandKeyframes = new UIButton(IKey.constant("Edit Hand Keyframes"), (b) ->
        {
            this.rebuildHandKeyframeSheets();
            this.openEmbeddedEditor(this.handKeyframeEditor);
        });
        this.editHandKeyframes.tooltip(IKey.constant("Edit film-timeline Hand, Hand Pose, and Hand Playback keyframes"));

        this.headLook = this.autoToggle(IKey.constant("Head look"), this.clip.headLook, true, this.clip.headLookKeyframes, "Head Look");
        this.hardcoreLook = this.autoToggle(IKey.constant("Hardcore look"), this.clip.hardcoreLook, false, this.clip.hardcoreLookKeyframes, "Hardcore Look");
        this.blockOutline = this.autoToggle(IKey.constant("Block outline"), this.clip.blockOutline, true, this.clip.blockOutlineKeyframes, "Block Outline");

        this.hands = this.autoToggle(IKey.constant("Hands"), this.clip.hands, true, this.clip.handsKeyframes, "Hands");
        this.hud = this.autoToggle(IKey.constant("HUD"), this.clip.hud, true, this.clip.hudKeyframes, "HUD");
        this.hudScale = this.autoFloatTrackpad(this.clip.hudScale, 1F, this.clip.hudScaleKeyframes, "HUD Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.hudScale.tooltip(IKey.constant("HUD Scale (right-click to reset)"));
        this.hudX = this.autoFloatTrackpad(this.clip.hudX, 0F, this.clip.hudXKeyframes, "HUD X", -1000F, 1000F, 1D, 0.25D, 5D);
        this.hudX.tooltip(IKey.constant("HUD X Offset (right-click to reset)"));
        this.hudY = this.autoFloatTrackpad(this.clip.hudY, 0F, this.clip.hudYKeyframes, "HUD Y", -1000F, 1000F, 1D, 0.25D, 5D);
        this.hudY.tooltip(IKey.constant("HUD Y Offset (right-click to reset)"));

        this.gui = this.autoToggle(IKey.constant("GUI"), this.clip.gui, true, this.clip.guiKeyframes, "GUI");
        this.guiScale = this.autoFloatTrackpad(this.clip.guiScale, 1F, this.clip.guiScaleKeyframes, "GUI Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.guiScale.tooltip(IKey.constant("GUI Scale (right-click to reset)"));
        this.guiX = this.autoFloatTrackpad(this.clip.guiX, 0F, this.clip.guiXKeyframes, "GUI X", -1000F, 1000F, 1D, 0.25D, 5D);
        this.guiX.tooltip(IKey.constant("GUI X Offset (right-click to reset)"));
        this.guiY = this.autoFloatTrackpad(this.clip.guiY, 0F, this.clip.guiYKeyframes, "GUI Y", -1000F, 1000F, 1D, 0.25D, 5D);
        this.guiY.tooltip(IKey.constant("GUI Y Offset (right-click to reset)"));

        this.crosshair = this.autoToggle(IKey.constant("Crosshair"), this.clip.crosshair, true, this.clip.crosshairKeyframes, "Crosshair");
        this.actions = this.autoToggle(IKey.constant("Actions"), this.clip.actions, true, this.clip.actionsKeyframes, "Actions");
        this.screenEffects = this.autoToggle(IKey.constant("Screen effects"), this.clip.screenEffects, true, this.clip.screenEffectsKeyframes, "Screen Effects");
        this.cursor = this.autoToggle(IKey.constant("Cursor"), this.clip.cursor, true, this.clip.cursorKeyframes, "Cursor");
        this.cursorScale = this.autoFloatTrackpad(this.clip.cursorScale, 1F, this.clip.cursorScaleKeyframes, "Cursor Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.cursorScale.tooltip(IKey.constant("Cursor Scale (right-click to reset)"));
    }


    private UIKeyframeEditor createClipKeyframeEditor()
    {
        UIKeyframeEditor editor = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));

        editor.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, editor.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        editor.view.duration(() -> this.clip.duration.get());
        editor.view.getDopeSheet().setEmptyState(UIKeys.KEYFRAMES_EMPTY_FILTERED, UIKeys.KEYFRAMES_EMPTY_FILTERED_HINT);
        editor.setUndoId("pov_keyframes");
        editor.view.context((menu) ->
        {
            this.installTrackContextActions(menu, editor.view, false);
        });

        return editor;
    }


    private UIKeyframeEditor createHandKeyframeEditor()
    {
        UIKeyframeEditor editor = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer).absolute());

        editor.view.rulerRenderer((context) ->
        {
            UIReplaysEditor.renderRuler(context, editor.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), 0);
        });
        editor.view.duration(() ->
        {
            Film film = this.resolveFilm();

            return film == null ? this.clip.duration.get() : film.camera.calculateDuration();
        });
        editor.view.getDopeSheet().setEmptyState(UIKeys.KEYFRAMES_EMPTY_FILTERED, UIKeys.KEYFRAMES_EMPTY_FILTERED_HINT);
        editor.setUndoId("pov_hand_keyframes");
        editor.view.context((menu) ->
        {
            this.installTrackContextActions(menu, editor.view, true);
        });

        return editor;
    }


    private void openEmbeddedEditor(UIKeyframeEditor targetEditor)
    {
        this.editor.embedView(targetEditor);
        targetEditor.view.resetView();
        targetEditor.view.getGraph().clearSelection();
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection camera = this.section(
            IKey.constant("POV Camera"),
            this.selector,
            UI.label(IKey.constant("Perspective")),
            this.perspective,
            UI.label(UIKeys.CAMERA_PANELS_FOV),
            this.fov,
            this.editKeyframes,
            this.editHandKeyframes,
            this.headLook,
            this.hardcoreLook,
            this.blockOutline
        );

        this.withResetMenu(camera, "POV Camera", this::resetCameraSection);

        UISection layers = this.section(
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
        );

        this.withResetMenu(layers, "POV Layers", this::resetLayersSection);

        this.panels.add(camera, layers);
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.constant("Reset POV Camera"), () -> this.runReset(this::resetCameraSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset POV Layers"), () -> this.runReset(this::resetLayersSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset All POV"), this::resetAll);
        });
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.updateSelectorLabel();
        this.rebuildKeyframeSheets();
        this.rebuildHandKeyframeSheets();
    }


    @Override
    public void applyUndoData(MapType data)
    {
        String embed = data.getString("embed");

        if ("pov_keyframes".equals(embed))
        {
            this.rebuildKeyframeSheets();
            this.openEmbeddedEditor(this.keyframeEditor);
        }
        else if ("pov_hand_keyframes".equals(embed))
        {
            this.rebuildHandKeyframeSheets();
            this.openEmbeddedEditor(this.handKeyframeEditor);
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
        else if (this.handKeyframeEditor.hasParent())
        {
            data.putString("embed", "pov_hand_keyframes");
        }

        super.collectUndoData(data);
    }


    private UITrackpad autoFloatTrackpad(ValueFloat base, float def, KeyframeChannel<Float> channel,
        String label, float min, float max, double normal, double fine, double strong)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            float clamped = MathUtils.clamp(v.floatValue(), min, max);

            if (this.isAutoTrackEnabled())
            {
                float tick = this.getRelativeCursor();

                this.editor.editMultiple(channel, (ch) -> ch.insert(tick, clamped));
            }
            else
            {
                this.editor.editMultiple(base, (f) -> f.set(clamped));
            }
        });

        trackpad.limit(min, max).values(normal, fine, strong);
        this.withResetMenu(trackpad, label, () -> this.resetFloat(base, def, channel));

        return this.bind(trackpad, () ->
        {
            float val = channel.isEmpty()
                ? base.get()
                : MathUtils.clamp(channel.interpolate(this.getRelativeCursor()), min, max);

            trackpad.setValue(val);
        });
    }


    private UIToggle autoToggle(IKey label, ValueBoolean base, boolean def, KeyframeChannel<Boolean> channel, String resetName)
    {
        UIToggle toggle = new UIToggle(label, (b) ->
        {
            boolean next = b.getValue();

            if (this.isAutoTrackEnabled())
            {
                float tick = this.getRelativeCursor();

                this.editor.editMultiple(channel, (ch) -> ch.insert(tick, next));
            }
            else
            {
                this.editor.editMultiple(base, (v) -> v.set(next));
            }
        });

        this.withResetMenu(toggle, resetName, () -> this.resetBool(base, def, channel));

        return this.bind(toggle, () -> toggle.setValue(this.evalBool(channel, base)));
    }


    private boolean evalBool(KeyframeChannel<Boolean> channel, ValueBoolean fallback)
    {
        return channel.isEmpty() ? fallback.get() : Boolean.TRUE.equals(channel.interpolate(this.getRelativeCursor()));
    }


    private void withResetMenu(UIElement element, String label, Runnable action)
    {
        element.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.constant("Reset " + label), () -> this.runReset(action));
            menu.action(Icons.REFRESH, IKey.constant("Reset All POV"), this::resetAll);
        });
    }


    private void runReset(Runnable action)
    {
        action.run();
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }


    private void resetAll()
    {
        this.resetCameraSection();
        this.resetLayersSection();
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }


    private void resetCameraSection()
    {
        this.resetPerspective();
        this.resetFloat(this.clip.fov, 70F, this.clip.fovKeyframes);
        this.resetBool(this.clip.headLook, true, this.clip.headLookKeyframes);
        this.resetBool(this.clip.hardcoreLook, false, this.clip.hardcoreLookKeyframes);
        this.resetBool(this.clip.blockOutline, true, this.clip.blockOutlineKeyframes);
    }


    private void resetLayersSection()
    {
        this.resetBool(this.clip.hands, true, this.clip.handsKeyframes);
        this.resetBool(this.clip.hud, true, this.clip.hudKeyframes);
        this.resetFloat(this.clip.hudScale, 1F, this.clip.hudScaleKeyframes);
        this.resetFloat(this.clip.hudX, 0F, this.clip.hudXKeyframes);
        this.resetFloat(this.clip.hudY, 0F, this.clip.hudYKeyframes);
        this.resetBool(this.clip.gui, true, this.clip.guiKeyframes);
        this.resetFloat(this.clip.guiScale, 1F, this.clip.guiScaleKeyframes);
        this.resetFloat(this.clip.guiX, 0F, this.clip.guiXKeyframes);
        this.resetFloat(this.clip.guiY, 0F, this.clip.guiYKeyframes);
        this.resetBool(this.clip.crosshair, true, this.clip.crosshairKeyframes);
        this.resetBool(this.clip.actions, true, this.clip.actionsKeyframes);
        this.resetBool(this.clip.screenEffects, true, this.clip.screenEffectsKeyframes);
        this.resetBool(this.clip.cursor, true, this.clip.cursorKeyframes);
        this.resetFloat(this.clip.cursorScale, 1F, this.clip.cursorScaleKeyframes);
    }


    private void resetPerspective()
    {
        this.editor.editMultiple(this.clip.perspective, (v) -> v.set(0));

        if (!this.clip.perspectiveKeyframes.isEmpty())
        {
            this.editor.editMultiple(this.clip.perspectiveKeyframes, KeyframeChannel::removeAll);
        }
    }


    private void resetFloat(ValueFloat base, float def, KeyframeChannel<Float> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(def));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    private void resetBool(ValueBoolean base, boolean def, KeyframeChannel<Boolean> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(def));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    private void rebuildKeyframeSheets()
    {
        this.applySheetsToView(this.keyframeEditor, this.buildClipSheets(), DISABLED_CLIP_TRACKS);
    }


    private void rebuildHandKeyframeSheets()
    {
        List<UIKeyframeSheet> allSheets = new ArrayList<>();
        Replay targetReplay = this.resolveTargetReplay();

        if (targetReplay != null)
        {
            this.collectHandKeyframeSheets(targetReplay, allSheets);
        }

        this.applySheetsToView(this.handKeyframeEditor, allSheets, DISABLED_HAND_TRACKS);
    }


    private void applySheetsToView(UIKeyframeEditor targetEditor, List<UIKeyframeSheet> allSheets, Set<String> disabled)
    {
        targetEditor.view.removeAllSheets();

        for (UIKeyframeSheet sheet : allSheets)
        {
            String filterKey = UIReplaysEditor.getSheetFilterKey(sheet);

            if (!disabled.contains(Form.DISABLED_ALL) && !disabled.contains(filterKey)
                && (sheet.id == null || !disabled.contains(sheet.id)))
            {
                targetEditor.view.addSheet(sheet);
            }
        }

        targetEditor.view.getDopeSheet().setExpanded(SECTION_FOLDS);
    }


    private void installTrackContextActions(ContextMenuManager menu, UIKeyframes view, boolean handEditor)
    {
        menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> this.openTrackFilter(handEditor));

        int mouseY = this.getContext() != null ? this.getContext().mouseY : 0;
        UIKeyframeSheet hovered = view.getGraph().getSheet(mouseY);

        if (hovered != null && !hovered.channel.isEmpty())
        {
            menu.action(Icons.CLOSE, IKey.constant("Clear " + (hovered.title == null ? hovered.id : hovered.title.get())), () ->
            {
                this.editor.editMultiple(hovered.channel, KeyframeChannel::removeAll);
                this.editor.markLastUndoNoMerging();
                this.fillData();
            });
        }
    }


    private void openTrackFilter(boolean handEditor)
    {
        List<UIKeyframeSheet> allSheets = new ArrayList<>();

        if (handEditor)
        {
            Replay targetReplay = this.resolveTargetReplay();

            if (targetReplay != null)
            {
                this.collectHandKeyframeSheets(targetReplay, allSheets);
            }
        }
        else
        {
            allSheets = this.buildClipSheets();
        }

        Set<String> availableKeys = new LinkedHashSet<>();
        Map<String, Integer> keyToColor = new HashMap<>();

        for (UIKeyframeSheet sheet : allSheets)
        {
            String key = UIReplaysEditor.getSheetFilterKey(sheet);

            availableKeys.add(key);
            keyToColor.put(key, sheet.color);
        }

        Set<String> disabled = handEditor ? DISABLED_HAND_TRACKS : DISABLED_CLIP_TRACKS;
        Set<String> snapshot = new LinkedHashSet<>(disabled);
        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(snapshot, availableKeys, keyToColor);

        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);
        panel.onClose((e) ->
        {
            disabled.clear();
            disabled.addAll(snapshot);

            if (handEditor)
            {
                this.rebuildHandKeyframeSheets();
            }
            else
            {
                this.rebuildKeyframeSheets();
            }
        });
    }


    private List<UIKeyframeSheet> buildClipSheets()
    {
        List<UIKeyframeSheet> out = new ArrayList<>();
        UIKeyframeSheet.Section camera = new UIKeyframeSheet.Section("pov_clip/camera", IKey.constant("POV Camera"), Icons.CAMERA, 0x40bfff);
        UIKeyframeSheet.Section layers = new UIKeyframeSheet.Section("pov_clip/layers", IKey.constant("POV Layers"), Icons.VISIBLE, Colors.GREEN);

        this.collectSheet(out, camera, "FOV", 0x55AAFF, Icons.CAMERA, this.clip.fovKeyframes, this.clip.fov);
        this.collectSheet(out, camera, "Perspective", Colors.ORANGE, Icons.USER, this.clip.perspectiveKeyframes, this.clip.perspective);
        this.collectSheet(out, camera, "Head Look", Colors.YELLOW, Icons.VISIBLE, this.clip.headLookKeyframes, this.clip.headLook);
        this.collectSheet(out, camera, "Hardcore Look", Colors.RED, Icons.LIMB, this.clip.hardcoreLookKeyframes, this.clip.hardcoreLook);
        this.collectSheet(out, camera, "Block Outline", Colors.CYAN, Icons.BLOCK, this.clip.blockOutlineKeyframes, this.clip.blockOutline);

        this.collectSheet(out, layers, "Hands", Colors.ORANGE, Icons.LIMB, this.clip.handsKeyframes, this.clip.hands);
        this.collectSheet(out, layers, "HUD", Colors.CYAN, Icons.HOTBAR, this.clip.hudKeyframes, this.clip.hud);
        this.collectSheet(out, layers, "HUD Scale", Colors.CYAN, Icons.SCALE, this.clip.hudScaleKeyframes, this.clip.hudScale);
        this.collectSheet(out, layers, "HUD X", Colors.CYAN, Icons.HORIZONTAL, this.clip.hudXKeyframes, this.clip.hudX);
        this.collectSheet(out, layers, "HUD Y", Colors.CYAN, Icons.VERTICAL, this.clip.hudYKeyframes, this.clip.hudY);
        this.collectSheet(out, layers, "GUI", 0x40bfff, Icons.LAYOUT, this.clip.guiKeyframes, this.clip.gui);
        this.collectSheet(out, layers, "GUI Scale", 0x40bfff, Icons.SCALE, this.clip.guiScaleKeyframes, this.clip.guiScale);
        this.collectSheet(out, layers, "GUI X", 0x40bfff, Icons.HORIZONTAL, this.clip.guiXKeyframes, this.clip.guiX);
        this.collectSheet(out, layers, "GUI Y", 0x40bfff, Icons.VERTICAL, this.clip.guiYKeyframes, this.clip.guiY);
        this.collectSheet(out, layers, "Crosshair", Colors.WHITE, Icons.MORE, this.clip.crosshairKeyframes, this.clip.crosshair);
        this.collectSheet(out, layers, "Actions", Colors.GREEN, Icons.ACTION, this.clip.actionsKeyframes, this.clip.actions);
        this.collectSheet(out, layers, "Screen Effects", 0x9d6cff, Icons.FILTER, this.clip.screenEffectsKeyframes, this.clip.screenEffects);
        this.collectSheet(out, layers, "Cursor", Colors.YELLOW, Icons.CURSOR, this.clip.cursorKeyframes, this.clip.cursor);
        this.collectSheet(out, layers, "Cursor Scale", Colors.YELLOW, Icons.SCALE, this.clip.cursorScaleKeyframes, this.clip.cursorScale);

        return out;
    }


    private Film resolveFilm()
    {
        UIFilmPanel filmPanel = this.getParent(UIFilmPanel.class);

        return filmPanel == null ? null : filmPanel.getData();
    }


    private Replay resolveTargetReplay()
    {
        return PovCameraClips.resolveReplay(this.resolveFilm(), this.clip);
    }


    private void collectHandKeyframeSheets(Replay replay, List<UIKeyframeSheet> out)
    {
        RecordedHandData hand = replay.keyframes.hand;

        UIKeyframeSheet.Section handSection = new UIKeyframeSheet.Section("pov_section/hand", IKey.constant("Hand"), Icons.LIMB, 0x40bfff);
        UIKeyframeSheet.Section poseSection = new UIKeyframeSheet.Section("pov_section/pose", IKey.constant("Hand Pose"), Icons.POSE, Colors.ORANGE);
        UIKeyframeSheet.Section playbackSection = new UIKeyframeSheet.Section("pov_section/playback", IKey.constant("Hand Playback"), Icons.TIME, Colors.GREEN);

        this.collectSheet(out, handSection, "Visible", Colors.WHITE, Icons.VISIBLE, hand.visible, null);
        this.collectSheet(out, handSection, "Model", 0x9d6cff, Icons.MORPH, hand.model, null);
        this.collectSheet(out, handSection, "Texture", Colors.CYAN, Icons.BUCKET, hand.texture, null);
        this.collectSheet(out, handSection, "Color", Colors.YELLOW, Icons.COLOR, hand.color, null);
        this.collectSheet(out, handSection, "Camera Offset", Colors.GREEN, Icons.CAMERA, hand.cameraOffset, null);
        this.collectSheet(out, handSection, "Main Arm", Colors.CYAN, Icons.LIMB, hand.mainArm, null);
        this.collectSheet(out, handSection, "World Interaction", Colors.ORANGE, Icons.BLOCK, hand.worldInteraction, null);
        this.collectSheet(out, handSection, "Replay Interaction", Colors.MAGENTA, Icons.PLAYER, hand.replayInteraction, null);
        this.collectSheet(out, handSection, "Color Overlay", Colors.RED, Icons.COLOR, hand.colorOverlay, null);

        Form effectiveBase = HandSampler.resolveBaseForm(replay);
        ModelForm modelBase = effectiveBase instanceof ModelForm modelForm ? modelForm : null;

        this.collectSheet(out, poseSection, "Pose", Colors.ORANGE, Icons.POSE, hand.pose, modelBase != null ? modelBase.pose : null);
        this.collectSheet(out, poseSection, "Item Pose", Colors.CYAN, Icons.BLOCK, hand.itemPose, null);
        this.collectSheet(out, poseSection, "Right Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.rightHandVisible, null);
        this.collectSheet(out, poseSection, "Right Hand Pose", Colors.RED, Icons.POSE, hand.rightPose, null);
        this.collectSheet(out, poseSection, "Left Hand Visible", Colors.WHITE, Icons.VISIBLE, hand.leftHandVisible, null);
        this.collectSheet(out, poseSection, "Left Hand Pose", Colors.BLUE, Icons.POSE, hand.leftPose, null);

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

                out.add(sheet);
            }
        }

        this.collectSheet(out, playbackSection, "Right Swing", Colors.RED, Icons.FORWARD, hand.rightSwingProgress, null);
        this.collectSheet(out, playbackSection, "Left Swing", Colors.BLUE, Icons.FORWARD, hand.leftSwingProgress, null);
        this.collectSheet(out, playbackSection, "Main Equip", Colors.ORANGE, Icons.ARROW_DOWN, hand.mainEquip, null);
        this.collectSheet(out, playbackSection, "Off Equip", Colors.CYAN, Icons.ARROW_DOWN, hand.offEquip, null);
        this.collectSheet(out, playbackSection, "Active Hand", Colors.YELLOW, Icons.LIMB, hand.activeHand, null);
        this.collectSheet(out, playbackSection, "Active Item", Colors.GREEN, Icons.BLOCK, hand.activeItem, null);
        this.collectSheet(out, playbackSection, "Use Particles", Colors.MAGENTA, Icons.PARTICLE, hand.showUseParticles, null);
        this.collectSheet(out, playbackSection, "Use Time", Colors.CYAN, Icons.STOPWATCH, hand.useTime, null);
        this.collectSheet(out, playbackSection, "Bob Phase", Colors.GREEN, Icons.CURVES, hand.bobPhase, null);
        this.collectSheet(out, playbackSection, "Bob Strength", Colors.YELLOW, Icons.CURVES, hand.bobStrength, null);
        this.collectSheet(out, playbackSection, "Render Yaw", Colors.YELLOW, Icons.VERTICAL, hand.renderYaw, null);
        this.collectSheet(out, playbackSection, "Render Pitch", Colors.CYAN, Icons.HORIZONTAL, hand.renderPitch, null);
    }


    private void collectSheet(List<UIKeyframeSheet> out, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel, BaseValueBasic property)
    {
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, property).icon(icon);

        sheet.section = section;
        out.add(sheet);
    }


    private void openSelectorMenu()
    {
        Film film = this.resolveFilm();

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
                        this.rebuildHandKeyframeSheets();
                    });
                }
            }
        });
    }


    private void updateSelectorLabel()
    {
        int index = this.clip.selector.get();
        Film film = this.resolveFilm();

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
