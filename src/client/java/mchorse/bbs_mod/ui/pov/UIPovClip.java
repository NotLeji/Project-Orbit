package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import org.joml.Vector4f;

import java.util.List;

/**
 * Compact quick-controls clip inspector for {@link PovClip}; detailed keyframe tracks live in {@link UIPovEditor}.
 */
public class UIPovClip extends UIClip<PovClip>
{
    public UIButton selector;
    public UICirculate perspective;
    public UITrackpad fov;

    public UIToggle headLook;
    public UIToggle firstPersonModel;
    public UIToggle blockOutline;

    public UIToggle hud;
    public UICirculate hudGameMode;
    public UIToggle hudHearts;
    public UIToggle hudFood;
    public UIToggle hudArmor;
    public UIToggle hudAir;
    public UIToggle hudExperience;
    public UITrackpad hudScale;
    public UITrackpad hudX;
    public UITrackpad hudY;
    public UIToggle crosshair;

    public UIToggle gui;
    public UITrackpad guiScale;
    public UITrackpad guiX;
    public UITrackpad guiY;
    public UITextbox deathMessage;

    public UIToggle cursor;
    public UITrackpad cursorScale;
    public UITrackpad cursorX;
    public UITrackpad cursorY;
    public UIButton cursorTexture;
    public UIButton cursorCrop;

    public UIToggle hands;
    public UIToggle worldLayer;
    public UIToggle actions;
    public UIToggle screenEffects;


    public UIPovClip(PovClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected boolean hasKeyframeTracks()
    {
        return true;
    }


    private boolean shouldAutoKeyframe()
    {
        return this.isAutoTrackEnabled() || (BBSSettings.autoKeyframe != null && BBSSettings.autoKeyframe.get());
    }


    private <V> void insertAutoKeyframe(KeyframeChannel<V> channel, V value)
    {
        float tick = this.getRelativeCursor();

        this.editor.editMultiple(channel, (ch) -> ch.insert(tick, value));
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerCameraUI();
        this.registerHudUI();
        this.registerGuiUI();
        this.registerCursorUI();
        this.registerLayersUI();
    }


    private void registerCameraUI()
    {
        this.selector = new UIButton(IKey.constant("Target: Select source"), (b) -> this.openSelectorMenu());
        this.selector.tooltip(IKey.constant("Choose which replay actor supplies POV camera, hands, HUD, and GUI"));

        this.perspective = new UICirculate((b) ->
        {
            int next = b.getValue();

            if (this.shouldAutoKeyframe())
            {
                this.insertAutoKeyframe(this.clip.perspectiveKeyframes, next);
                boolean firstPerson = next == 0;
                this.insertAutoKeyframe(this.clip.handsKeyframes, firstPerson);
                this.insertAutoKeyframe(this.clip.crosshairKeyframes, firstPerson);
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
        this.perspective.tooltip(IKey.constant("Switch between First-person, Third-person Back, and Third-person Front (right-click to reset)"));
        this.withResetMenu(this.perspective, "Perspective", this::resetPerspective);
        this.bind(this.perspective, () ->
        {
            int val = this.clip.perspectiveKeyframes.isEmpty()
                ? this.clip.perspective.get()
                : MathUtils.clamp(this.clip.perspectiveKeyframes.interpolate(this.getRelativeCursor()), 0, 2);

            this.perspective.setValue(val);
        });

        this.fov = this.quickFloatTrackpad(this.clip.fov, 70F, this.clip.fovKeyframes, "FOV", 1F, 180F, 1D, 0.25D, 5D);
        this.fov.tooltip(IKey.constant("Field of View in degrees; right-click to reset"));

        this.headLook = this.quickToggle(IKey.constant("Head look"), this.clip.headLook, true, this.clip.headLookKeyframes, "Head Look");
        this.headLook.tooltip(IKey.constant("Lock camera position and look angles to the replay actor's head"));
        this.firstPersonModel = this.quickToggle(IKey.constant("First-person model"), this.clip.firstPersonModel, false, this.clip.firstPersonModelKeyframes, "First-Person Model");
        this.firstPersonModel.tooltip(IKey.constant("Render full 3D body in 1st person with head hidden (tr7zw style)"));
        this.blockOutline = this.quickToggle(IKey.constant("Block outline"), this.clip.blockOutline, true, this.clip.blockOutlineKeyframes, "Block Outline");
        this.blockOutline.tooltip(IKey.constant("Show vanilla targeted block outline wireframe in 1st person"));
    }


    private void registerHudUI()
    {
        this.hud = this.quickToggle(IKey.constant("Show HUD"), this.clip.hud, true, this.clip.hudKeyframes, "HUD");
        this.hud.tooltip(IKey.constant("Show/hide hotbar, vitals, XP, crosshair, chat, boss bars, toasts, and status HUD icons"));
        this.hudGameMode = new UICirculate((b) ->
        {
            if (this.shouldAutoKeyframe())
            {
                this.insertAutoKeyframe(this.clip.hudGameModeKeyframes, b.getValue());
            }
            else
            {
                this.editor.editMultiple(this.clip.hudGameMode, (v) -> v.set(b.getValue()));
            }
        });
        this.hudGameMode.addLabel(IKey.constant("Auto"));
        this.hudGameMode.addLabel(IKey.constant("Survival"));
        this.hudGameMode.addLabel(IKey.constant("Creative"));
        this.hudGameMode.addLabel(IKey.constant("Hardcore"));
        this.hudGameMode.addLabel(IKey.constant("Spectator"));
        this.hudGameMode.tooltip(IKey.constant("Auto follows recorded Survival/Creative/Hardcore/Spectator mode, or force a HUD style (right-click to reset)"));
        this.withResetMenu(this.hudGameMode, "HUD Mode", () -> this.resetTrack(this.clip.hudGameMode, PovClip.HUD_MODE_AUTO, this.clip.hudGameModeKeyframes));
        this.bind(this.hudGameMode, () ->
        {
            int val = this.clip.hudGameModeKeyframes.isEmpty()
                ? this.clip.hudGameMode.get()
                : MathUtils.clamp(this.clip.hudGameModeKeyframes.interpolate(this.getRelativeCursor()), PovClip.HUD_MODE_AUTO, PovClip.HUD_MODE_SPECTATOR);

            this.hudGameMode.setValue(val);
        });
        this.hudHearts = this.quickToggle(IKey.constant("Hearts"), this.clip.hudHearts, true, this.clip.hudHeartsKeyframes, "Hearts");
        this.hudHearts.tooltip(IKey.constant("Show health and absorption hearts"));
        this.hudFood = this.quickToggle(IKey.constant("Food"), this.clip.hudFood, true, this.clip.hudFoodKeyframes, "Food");
        this.hudFood.tooltip(IKey.constant("Show hunger bar and mount hearts"));
        this.hudArmor = this.quickToggle(IKey.constant("Armor"), this.clip.hudArmor, true, this.clip.hudArmorKeyframes, "Armor");
        this.hudArmor.tooltip(IKey.constant("Show armor bar"));
        this.hudAir = this.quickToggle(IKey.constant("Air"), this.clip.hudAir, true, this.clip.hudAirKeyframes, "Air");
        this.hudAir.tooltip(IKey.constant("Show oxygen bubbles underwater"));
        this.hudExperience = this.quickToggle(IKey.constant("XP"), this.clip.hudExperience, true, this.clip.hudExperienceKeyframes, "XP");
        this.hudExperience.tooltip(IKey.constant("Show experience bar and level"));
        this.crosshair = this.quickToggle(IKey.constant("Crosshair"), this.clip.crosshair, true, this.clip.crosshairKeyframes, "Crosshair");
        this.crosshair.tooltip(IKey.constant("Show center crosshair"));
        this.hudScale = this.quickFloatTrackpad(this.clip.hudScale, 1F, this.clip.hudScaleKeyframes, "HUD Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.hudScale.tooltip(IKey.constant("Resize hotbar, vitals, crosshair, chat, boss bars, toasts, and status icons (right-click to reset)"));
        this.hudX = this.quickFloatTrackpad(this.clip.hudX, 0F, this.clip.hudXKeyframes, "HUD X", -1000F, 1000F, 1D, 0.25D, 5D);
        this.hudX.tooltip(IKey.constant("Horizontal HUD offset in pixels (right-click to reset)"));
        this.hudY = this.quickFloatTrackpad(this.clip.hudY, 0F, this.clip.hudYKeyframes, "HUD Y", -1000F, 1000F, 1D, 0.25D, 5D);
        this.hudY.tooltip(IKey.constant("Vertical HUD offset in pixels (right-click to reset)"));
    }


    private void registerGuiUI()
    {
        this.gui = this.quickToggle(IKey.constant("Show GUI & Menus"), this.clip.gui, true, this.clip.guiKeyframes, "GUI");
        this.gui.tooltip(IKey.constant("Show/hide inventories, containers, Pause Menu, and Death Screen"));
        this.guiScale = this.quickFloatTrackpad(this.clip.guiScale, 1F, this.clip.guiScaleKeyframes, "GUI Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.guiScale.tooltip(IKey.constant("Resize inventories, Pause Menu, Death Screen, and effect icons (right-click to reset)"));
        this.guiX = this.quickFloatTrackpad(this.clip.guiX, 0F, this.clip.guiXKeyframes, "GUI X", -1000F, 1000F, 1D, 0.25D, 5D);
        this.guiX.tooltip(IKey.constant("Horizontal GUI & menu offset in pixels (right-click to reset)"));
        this.guiY = this.quickFloatTrackpad(this.clip.guiY, 0F, this.clip.guiYKeyframes, "GUI Y", -1000F, 1000F, 1D, 0.25D, 5D);
        this.guiY.tooltip(IKey.constant("Vertical GUI & menu offset in pixels (right-click to reset)"));

        this.deathMessage = new UITextbox(512, (text) ->
        {
            String value = text == null ? "" : text;

            if (this.shouldAutoKeyframe())
            {
                this.insertAutoKeyframe(this.clip.deathMessageKeyframes, value);
            }
            else
            {
                this.editor.editMultiple(this.clip.deathMessage, (v) -> v.set(value));
            }
        });
        this.deathMessage.placeholder(IKey.constant("Auto (vanilla death message)"));
        this.deathMessage.tooltip(IKey.constant("Custom Death Screen message; leave empty to use automatic death message (right-click to reset)"));
        this.withResetMenu(this.deathMessage, "Death Message", () -> this.resetTrack(this.clip.deathMessage, "", this.clip.deathMessageKeyframes));
        this.bind(this.deathMessage, () ->
        {
            if (!this.deathMessage.isFocused())
            {
                String val = this.clip.deathMessageKeyframes.isEmpty()
                    ? this.clip.deathMessage.get()
                    : this.clip.deathMessageKeyframes.interpolate(this.getRelativeCursor());

                this.deathMessage.setText(val == null ? "" : val);
            }
        });
    }


    private void registerCursorUI()
    {
        this.cursor = this.quickToggle(IKey.constant("Show Cursor"), this.clip.cursor, true, this.clip.cursorKeyframes, "Cursor");
        this.cursor.tooltip(IKey.constant("Show/hide recorded mouse cursor over GUIs and menus"));
        this.cursorScale = this.quickFloatTrackpad(this.clip.cursorScale, 1F, this.clip.cursorScaleKeyframes, "Cursor Scale", 0.05F, 10F, 0.05D, 0.01D, 0.25D);
        this.cursorScale.tooltip(IKey.constant("Resize GUI cursor pointer (right-click to reset)"));
        this.cursorX = this.quickFloatTrackpad(this.clip.cursorX, 0F, this.clip.cursorXKeyframes, "Cursor X", -1000F, 1000F, 1D, 0.25D, 5D);
        this.cursorX.tooltip(IKey.constant("Horizontal cursor offset in pixels (right-click to reset)"));
        this.cursorY = this.quickFloatTrackpad(this.clip.cursorY, 0F, this.clip.cursorYKeyframes, "Cursor Y", -1000F, 1000F, 1D, 0.25D, 5D);
        this.cursorY.tooltip(IKey.constant("Vertical cursor offset in pixels (right-click to reset)"));
        this.cursorTexture = new UIButton(IKey.constant("Texture"), (b) ->
        {
            Link current = this.resolveCursorTexture();

            UITexturePicker.open(this.getContext(), current, (link) ->
            {
                this.editor.editMultiple(this.clip.cursorTexture, (value) -> value.set(link));
            });
        });
        this.cursorTexture.tooltip(IKey.constant("Pick custom POV GUI cursor PNG (right-click to reset)"));
        this.withResetMenu(this.cursorTexture, "Cursor Texture", this::resetCursorTexture);

        this.cursorCrop = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_EDIT_CROP, (b) ->
        {
            Link texture = this.resolveCursorTexture();
            Vector4f crop = this.resolveCursorCrop();

            UIOverlay.addOverlay(this.getContext(), new UICursorCropOverlayPanel(texture, crop, (updated) ->
            {
                this.editor.editMultiple(this.clip.cursorCrop, (value) -> value.set(updated));
            }), 0.5F, 0.5F);
        });
        this.cursorCrop.tooltip(IKey.constant("Crop custom cursor texture region (right-click to reset)"));
        this.withResetMenu(this.cursorCrop, "Cursor Crop", this::resetCursorCrop);
    }


    private void registerLayersUI()
    {
        this.hands = this.quickToggle(IKey.constant("1P Hands"), this.clip.hands, true, this.clip.handsKeyframes, "Hands");
        this.hands.tooltip(IKey.constant("Render animated first-person hands and held items"));
        this.worldLayer = new UIToggle(IKey.constant("World layer"), (b) ->
        {
            Character target = this.resolveTargetReplay();

            if (target == null)
            {
                return;
            }

            float tick = this.getRelativeCursor();
            boolean autoKeyframe = this.shouldAutoKeyframe();

            applyWorldLayer(target.keyframes.hand, tick, b.getValue(), autoKeyframe);
        });
        this.worldLayer.tooltip(IKey.constant("OFF = separate POV layer (no wall clipping); ON = depth-test with world & actors"));
        this.bind(this.worldLayer, () ->
        {
            Character target = this.resolveTargetReplay();

            this.worldLayer.setValue(target != null && isWorldLayerEnabled(target.keyframes.hand, this.getRelativeCursor()));
        });
        this.actions = this.quickToggle(IKey.constant("World Actions & Chat"), this.clip.actions, true, this.clip.actionsKeyframes, "Actions");
        this.actions.tooltip(IKey.constant("Render chat, boss bars, toasts, status icons, and 1P particles"));
        this.screenEffects = this.quickToggle(IKey.constant("Screen effects"), this.clip.screenEffects, true, this.clip.screenEffectsKeyframes, "Screen Effects");
        this.screenEffects.tooltip(IKey.constant("Render fire, underwater, spyglass, frost, portal, nausea, totem, and darkness"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection source = this.section(IKey.constant("POV Source"), this.selector);

        UISection camera = this.section(
            IKey.constant("Camera"),
            UI.labelRow(IKey.constant("Perspective"), this.perspective),
            UI.labelRow(UIKeys.CAMERA_PANELS_FOV, this.fov),
            this.headLook,
            this.firstPersonModel,
            this.blockOutline
        );

        this.withResetMenu(camera, "Camera", this::resetCameraSection);

        UISection hudSection = this.section(
            IKey.constant("HUD"),
            this.hud,
            UI.labelRow(IKey.constant("Game Mode"), this.hudGameMode),
            UI.labelRow(IKey.constant("Scale"), this.hudScale),
            UI.labelRow(IKey.constant("Offset X / Y"), UI.row(this.hudX, this.hudY)),
            UI.row(this.hudHearts, this.hudFood),
            UI.row(this.hudArmor, this.hudAir),
            UI.row(this.hudExperience, this.crosshair)
        );

        this.withResetMenu(hudSection, "HUD", this::resetHudSection);

        UISection guiSection = this.section(
            IKey.constant("GUI & Menus"),
            this.gui,
            UI.labelRow(IKey.constant("Scale"), this.guiScale),
            UI.labelRow(IKey.constant("Offset X / Y"), UI.row(this.guiX, this.guiY)),
            UI.labelRow(IKey.constant("Death message"), this.deathMessage)
        );

        this.withResetMenu(guiSection, "GUI & Menus", this::resetGuiSection);

        UISection cursorSection = this.section(
            IKey.constant("Cursor"),
            this.cursor,
            UI.labelRow(IKey.constant("Size"), this.cursorScale),
            UI.labelRow(IKey.constant("Offset X / Y"), UI.row(this.cursorX, this.cursorY)),
            UI.row(this.cursorTexture, this.cursorCrop)
        );

        this.withResetMenu(cursorSection, "Cursor", this::resetCursorSection);

        UISection layers = this.section(
            IKey.constant("POV Layers"),
            this.hands,
            this.worldLayer,
            this.actions,
            this.screenEffects
        );

        this.withResetMenu(layers, "POV Layers", this::resetLayersSection);

        this.panels.add(source, camera, hudSection, guiSection, cursorSection, layers);
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.constant("Reset POV Camera"), () -> this.runReset(this::resetCameraSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset HUD"), () -> this.runReset(this::resetHudSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset GUI"), () -> this.runReset(this::resetGuiSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset Cursor"), () -> this.runReset(this::resetCursorSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset POV Layers"), () -> this.runReset(this::resetLayersSection));
            menu.action(Icons.REFRESH, IKey.constant("Reset All POV"), this::resetAll);
        });
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.updateSelectorLabel();
    }


    private UITrackpad quickFloatTrackpad(ValueFloat base, float def, KeyframeChannel<Float> channel,
        String label, float min, float max, double normal, double fine, double strong)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            float clamped = MathUtils.clamp(v.floatValue(), min, max);

            if (this.shouldAutoKeyframe())
            {
                this.insertAutoKeyframe(channel, clamped);
            }
            else
            {
                this.editor.editMultiple(base, (f) -> f.set(clamped));
            }
        });

        trackpad.limit(min, max).values(normal, fine, strong);
        this.withResetMenu(trackpad, label, () -> this.resetTrack(base, def, channel));

        return this.bind(trackpad, () ->
        {
            float val = channel.isEmpty()
                ? base.get()
                : MathUtils.clamp(channel.interpolate(this.getRelativeCursor()), min, max);

            trackpad.setValue(val);
        });
    }


    private UIToggle quickToggle(IKey label, ValueBoolean base, boolean def, KeyframeChannel<Boolean> channel, String resetName)
    {
        UIToggle toggle = new UIToggle(label, (b) ->
        {
            if (this.shouldAutoKeyframe())
            {
                this.insertAutoKeyframe(channel, b.getValue());
            }
            else
            {
                this.editor.editMultiple(base, (v) -> v.set(b.getValue()));
            }
        });

        this.withResetMenu(toggle, resetName, () -> this.resetTrack(base, def, channel));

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
        this.resetHudSection();
        this.resetGuiSection();
        this.resetCursorSection();
        this.resetLayersSection();
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }


    private void resetCameraSection()
    {
        this.resetPerspective();
        this.resetTrack(this.clip.fov, 70F, this.clip.fovKeyframes);
        this.resetTrack(this.clip.headLook, true, this.clip.headLookKeyframes);
        this.resetTrack(this.clip.firstPersonModel, false, this.clip.firstPersonModelKeyframes);
        this.resetTrack(this.clip.blockOutline, true, this.clip.blockOutlineKeyframes);
    }


    private void resetHudSection()
    {
        this.resetTrack(this.clip.hud, true, this.clip.hudKeyframes);
        this.resetTrack(this.clip.hudGameMode, PovClip.HUD_MODE_AUTO, this.clip.hudGameModeKeyframes);
        this.resetTrack(this.clip.hudHearts, true, this.clip.hudHeartsKeyframes);
        this.resetTrack(this.clip.hudFood, true, this.clip.hudFoodKeyframes);
        this.resetTrack(this.clip.hudArmor, true, this.clip.hudArmorKeyframes);
        this.resetTrack(this.clip.hudAir, true, this.clip.hudAirKeyframes);
        this.resetTrack(this.clip.hudExperience, true, this.clip.hudExperienceKeyframes);
        this.resetTrack(this.clip.crosshair, true, this.clip.crosshairKeyframes);
        this.resetTrack(this.clip.hudScale, 1F, this.clip.hudScaleKeyframes);
        this.resetTrack(this.clip.hudX, 0F, this.clip.hudXKeyframes);
        this.resetTrack(this.clip.hudY, 0F, this.clip.hudYKeyframes);
    }


    private void resetGuiSection()
    {
        this.resetTrack(this.clip.gui, true, this.clip.guiKeyframes);
        this.resetTrack(this.clip.guiScale, 1F, this.clip.guiScaleKeyframes);
        this.resetTrack(this.clip.guiX, 0F, this.clip.guiXKeyframes);
        this.resetTrack(this.clip.guiY, 0F, this.clip.guiYKeyframes);
        this.resetTrack(this.clip.deathMessage, "", this.clip.deathMessageKeyframes);
    }


    private void resetCursorSection()
    {
        this.resetTrack(this.clip.cursor, true, this.clip.cursorKeyframes);
        this.resetTrack(this.clip.cursorScale, 1F, this.clip.cursorScaleKeyframes);
        this.resetTrack(this.clip.cursorX, 0F, this.clip.cursorXKeyframes);
        this.resetTrack(this.clip.cursorY, 0F, this.clip.cursorYKeyframes);
        this.resetCursorTexture();
        this.resetCursorCrop();
    }


    private void resetLayersSection()
    {
        this.resetTrack(this.clip.hands, true, this.clip.handsKeyframes);
        this.resetTrack(this.clip.actions, true, this.clip.actionsKeyframes);
        this.resetTrack(this.clip.screenEffects, true, this.clip.screenEffectsKeyframes);
        Character target = this.resolveTargetReplay();

        if (target != null)
        {
            target.keyframes.hand.worldInteraction.removeAll();
            target.keyframes.hand.replayInteraction.removeAll();
        }
    }


    private Link resolveCursorTexture()
    {
        Link clipTexture = this.clip.cursorTexture.get();

        if (clipTexture != null)
        {
            return clipTexture;
        }

        return BBSSettings.povCursorTexture != null ? BBSSettings.povCursorTexture.get() : null;
    }


    private Vector4f resolveCursorCrop()
    {
        Vector4f clipCrop = this.clip.cursorCrop.get();

        if (this.clip.cursorTexture.get() != null || clipCrop.lengthSquared() > 0F)
        {
            return clipCrop;
        }

        return BBSSettings.povCursorCrop != null ? BBSSettings.povCursorCrop.get() : new Vector4f();
    }


    private void resetCursorTexture()
    {
        this.editor.editMultiple(this.clip.cursorTexture, (value) -> value.set(null));
    }


    private void resetCursorCrop()
    {
        this.editor.editMultiple(this.clip.cursorCrop, (value) -> value.set(new Vector4f(0F, 0F, 0F, 0F)));
    }


    private void resetPerspective()
    {
        this.resetTrack(this.clip.perspective, 0, this.clip.perspectiveKeyframes);
    }


    private <V> void resetTrack(BaseValueBasic<V> base, V def, KeyframeChannel<V> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(def));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    public static boolean isWorldLayerEnabled(RecordedHandData hand, float tick)
    {
        if (hand == null)
        {
            return false;
        }

        boolean world = hand.worldInteraction.isEmpty() || hand.worldInteraction.interpolate(tick, true);
        boolean replay = hand.replayInteraction.isEmpty() || hand.replayInteraction.interpolate(tick, true);

        return world && replay;
    }


    public static void applyWorldLayer(RecordedHandData hand, float tick, boolean enabled, boolean autoKeyframe)
    {
        if (hand == null)
        {
            return;
        }

        if (autoKeyframe)
        {
            hand.worldInteraction.insert(tick, enabled);
            hand.replayInteraction.insert(tick, enabled);
        }
        else
        {
            hand.worldInteraction.removeAll();
            hand.replayInteraction.removeAll();

            if (!enabled)
            {
                hand.worldInteraction.insert(0F, false);
                hand.replayInteraction.insert(0F, false);
            }
        }
    }


    private Character resolveTargetReplay()
    {
        Project film = this.resolveFilm();
        int index = this.clip.selector.get();

        if (film == null || index < 0 || index >= film.replays.getList().size())
        {
            return null;
        }

        return film.replays.getList().get(index);
    }



    private Project resolveFilm()
    {
        UIProjectPanel filmPanel = this.getParent(UIProjectPanel.class);

        return filmPanel == null ? null : filmPanel.getData();
    }


    private void openSelectorMenu()
    {
        Project film = this.resolveFilm();

        this.getContext().replaceContextMenu((menu) ->
        {
            if (film != null)
            {
                List<Character> replays = film.replays.getList();

                for (int i = 0; i < replays.size(); i++)
                {
                    int index = i;
                    Character replay = replays.get(i);

                    menu.action(Icons.USER, IKey.constant(index + ": " + replay.getName()), () ->
                    {
                        this.editor.editMultiple(this.clip.selector, (value) -> value.set(index));
                        this.updateSelectorLabel();
                    });
                }
            }
        });
    }


    private void updateSelectorLabel()
    {
        int index = this.clip.selector.get();
        Project film = this.resolveFilm();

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
