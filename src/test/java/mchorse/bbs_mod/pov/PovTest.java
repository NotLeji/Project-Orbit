package mchorse.bbs_mod.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.actions.ActionRecorder;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;
import mchorse.bbs_mod.client.renderer.ItemUseEffects;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.modifiers.AngleClip;
import mchorse.bbs_mod.camera.clips.modifiers.RemapperClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.TranslateClip;
import mchorse.bbs_mod.camera.clips.overwrite.DollyClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.LookAtTarget;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterItemUse;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackDescriptor;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.film.replays.tracks.TrackStyle;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.pov.actions.CameraShakePovActionClip;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.pov.actions.ParticleEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionTimelineFactory;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPresets;
import mchorse.bbs_mod.pov.actions.ViewParticlePovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiClipNormalizer;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.GuiActionRenderer;
import mchorse.bbs_mod.pov.gui.GuiRecipeBook;
import mchorse.bbs_mod.pov.gui.GuiSlotDragPreview;
import mchorse.bbs_mod.pov.gui.GuiStandardLayoutRenderer;
import mchorse.bbs_mod.pov.gui.GuiTypeEntry;
import mchorse.bbs_mod.pov.gui.screens.BookScreenRenderer;
import mchorse.bbs_mod.pov.camera.CameraShakeApplier;
import mchorse.bbs_mod.pov.camera.PovBlockOutlineRenderer;
import mchorse.bbs_mod.pov.camera.PovEffectSuppression;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.camera.PovHeadLookEvaluator;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.camera.PovPlayerProtection;
import mchorse.bbs_mod.pov.camera.PovSmoothSneak;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.gui.CreativeInventoryTabs;
import mchorse.bbs_mod.pov.gui.PovItemTooltipTracker;
import mchorse.bbs_mod.pov.hand.HandBoneHierarchy;
import mchorse.bbs_mod.pov.hand.HandPlaybackSession;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.pov.hand.HandState;
import mchorse.bbs_mod.pov.hand.HandStateApplier;
import mchorse.bbs_mod.pov.hand.PovBodyPartGizmoDrag;
import mchorse.bbs_mod.pov.hand.PovBodyPartPlayback;
import mchorse.bbs_mod.pov.hand.PovHandDepthManager;
import mchorse.bbs_mod.pov.hand.PovHandMatrices;
import mchorse.bbs_mod.pov.hand.PovHandPicking;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.pov.hand.PovItemPose;
import mchorse.bbs_mod.pov.hud.AttackIndicatorRenderer;
import mchorse.bbs_mod.pov.hud.HeldItemTooltipRenderer;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.hud.PovCrosshairRenderer;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.ui.pov.UIPovClip;
import mchorse.bbs_mod.pov.hud.VitalsRenderer;
import mchorse.bbs_mod.pov.overlay.BossBarActionRenderer;
import mchorse.bbs_mod.pov.overlay.ChatHistoryRenderer;
import mchorse.bbs_mod.pov.overlay.ChatInputBarRenderer;
import mchorse.bbs_mod.pov.overlay.ChatMorphHelper;
import mchorse.bbs_mod.pov.overlay.MenuActionRenderer;
import mchorse.bbs_mod.pov.overlay.ParticleActionRenderer;
import mchorse.bbs_mod.pov.overlay.PovCursorRenderer;
import mchorse.bbs_mod.pov.overlay.PovDarknessHelper;
import mchorse.bbs_mod.pov.overlay.PovNauseaApplier;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import mchorse.bbs_mod.pov.overlay.PovSpyglassZoomHelper;
import mchorse.bbs_mod.pov.overlay.ScreenEffectActionRenderer;
import mchorse.bbs_mod.pov.overlay.StatusEffectsActionRenderer;
import mchorse.bbs_mod.pov.overlay.ToastActionRenderer;
import mchorse.bbs_mod.pov.recording.ActiveRecordingRange;
import mchorse.bbs_mod.pov.recording.BossBarRecorder;
import mchorse.bbs_mod.pov.recording.CameraShakeRecorder;
import mchorse.bbs_mod.pov.recording.ChatRecorder;
import mchorse.bbs_mod.pov.recording.GuiRecorder;
import mchorse.bbs_mod.pov.recording.HandRecorder;
import mchorse.bbs_mod.pov.recording.HudRecorder;
import mchorse.bbs_mod.pov.recording.MenuRecorder;
import mchorse.bbs_mod.pov.recording.ParticleRecorder;
import mchorse.bbs_mod.pov.recording.PovRecordingSession;
import mchorse.bbs_mod.pov.recording.ScreenEffectRecorder;
import mchorse.bbs_mod.pov.recording.StatusEffectRecorder;
import mchorse.bbs_mod.pov.recording.ToastRecorder;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.pov.PovOverlayGizmo;
import mchorse.bbs_mod.ui.pov.UIConstrainedNumericKeyframeFactory;
import mchorse.bbs_mod.ui.pov.UIHotbarIntegerKeyframeFactory;
import mchorse.bbs_mod.ui.pov.UIHotbarItemKeyframeFactory;
import mchorse.bbs_mod.ui.pov.UIModelKeyframeFactory;
import mchorse.bbs_mod.ui.pov.UIPovEditor;
import mchorse.bbs_mod.ui.pov.UIPovHandEditor;
import mchorse.bbs_mod.ui.pov.actions.UIFormattedTextarea;
import mchorse.bbs_mod.ui.pov.section.HudEditorSection;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.LingeringPotionItem;
import net.minecraft.item.PotionItem;
import net.minecraft.item.SplashPotionItem;
import net.minecraft.item.ThrowablePotionItem;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Headless verification suite for BBS native POV systems.
 */
public class PovTest
{
    private static int failures;


    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        testHudDataRoundTrip();
        testHandDataRoundTripAndAuthoredWhitelist();
        testRecordedPovActions();
        testModelFormFpPropertiesAndEnsureOverlays();
        testReplayKeyframesContainsPovChannels();
        testPovClipSerializationAndPerspective();
        testPovClipLayerPrecedence();
        testPovSmoothSneakEma();
        testHeadBoneResolution();
        testWorldSpaceHandKeyframeEyeAndAngleSync();
        testPovCameraModeAndF4ClockAndProtection();
        testHandSamplingMathAndInheritance();
        testHandStateApplierAndPlaybackSession();
        testHandProjectionItemPoseMatricesAndDepthModes();
        testHandEditorFovHierarchySuppressionAndModelFactory();
        testHotbarLayoutTooltipCrosshairAttackAndBlockOutline();
        testVitalsAndPovHudLogic();
        testHudEditorFactoriesAndEffectSuppression();
        testPovActionClipsSerializationAndRangeTrimming();
        testOverlayRenderersCursorAndShakeMath();
        testGuiSchemasChannelsNormalizerAndClip();
        testRecordingRangeBoundariesAndSubRecorders();
        testActionRecordersDeduplicationAndThresholds();
        testRecordingSessionMergeAndActionSuppression();
        testPovClipExplicitSelectorKeyframesAndOverlayGizmoMath();
        testPotionFixesAndHudAnchoredScaling();
        testAtlasInsetStatusPlaybackSpatialAudioAndPovTrackBounds();
        testDamageFlashCriticalAndSpectatorHudMode();
        testMultiReplayDamageHpNameTagAndChatUnification();

        if (failures > 0)
        {
            throw new AssertionError(failures + " PovTest checks failed");
        }

        System.out.println("PovTest: all checks passed!");
    }


    private static void testHudDataRoundTrip()
    {
        RecordedHudData hud = new RecordedHudData();
        Transform layout = new Transform();

        layout.translate.set(12F, -4F, 0F);
        hud.layout.insert(0F, layout);
        hud.visible.insert(0F, false);
        hud.statusBarsVisible.insert(5F, true);
        hud.crosshair.insert(0F, false);
        hud.absorptionFlash.insert(0F, true);
        hud.health.insert(10F, 16);
        hud.previousHealth.insert(10F, 20);
        hud.healthContainer.insert(10F, 40);
        hud.absorption.insert(10F, 4);
        hud.absorptionContainer.insert(10F, 8);
        hud.heartType.insert(10F, 2);
        hud.hardcore.insert(10F, true);
        hud.regeneration.insert(10F, true);
        hud.armor.insert(10F, 15);
        hud.hunger.insert(10F, 18);
        hud.hungerEffect.insert(10F, true);
        hud.mountHealth.insert(10F, 22);
        hud.mountHealthContainer.insert(10F, 30);
        hud.air.insert(10F, 150);
        hud.experience.insert(10F, 0.75D);
        hud.experienceLevel.insert(10F, 42);
        hud.heartFlash.insert(10F, true);
        hud.attackCooldown.insert(10F, 0.5F);
        hud.inventorySlots.insert(0F, true);
        hud.disabledTracks.get().add("hotbar_air");

        BaseType data = hud.toData();
        RecordedHudData loaded = new RecordedHudData();

        loaded.fromData(data);

        check(loaded.inventory.size() == 27, "HUD has 27 inventory channels");
        check("hotbar_inv_26".equals(loaded.inventory.get(26).getId()), "HUD inventory channel 26 id is hotbar_inv_26");
        check(Math.abs(loaded.layout.interpolate(0F).translate.x - 12F) < 0.001F, "HUD layout round-trips");
        check(!loaded.visible.interpolate(0F), "HUD visible round-trips");
        check(!loaded.crosshair.interpolate(0F), "HUD crosshair round-trips");
        check(loaded.absorptionFlash.interpolate(0F), "HUD absorption_flash round-trips");
        check(loaded.health.interpolate(10F) == 16, "HUD health round-trips");
        check(loaded.healthContainer.interpolate(10F) == 40, "HUD health_container round-trips");
        check(loaded.heartType.interpolate(10F) == 2, "HUD heart_type round-trips");
        check(loaded.hardcore.interpolate(10F), "HUD hardcore round-trips");
        check(loaded.mountHealthContainer.interpolate(10F) == 30, "HUD mount_health_container round-trips");
        check(Math.abs(loaded.experience.interpolate(10F) - 0.75D) < 0.001D, "HUD experience round-trips");
        check(loaded.experienceLevel.interpolate(10F) == 42, "HUD experience_level round-trips");
        check(Math.abs(loaded.attackCooldown.interpolate(10F) - 0.5F) < 0.001F, "HUD attack_cooldown round-trips");
        check(loaded.disabledTracks.get().contains("hotbar_air"), "HUD disabled tracks round-trip");
    }


    private static void testHandDataRoundTripAndAuthoredWhitelist()
    {
        RecordedHandData hand = new RecordedHandData();
        Pose pose = new Pose();
        PoseTransform armTransform = new PoseTransform();
        PoseTransform rightPose = new PoseTransform();

        armTransform.translate.set(0.5F, 0F, 0F);
        pose.transforms.put("right_arm", armTransform);
        rightPose.translate.set(1F, 2F, 3F);

        hand.visible.insert(0F, false);
        hand.model.insert(0F, "player/alex");
        hand.texture.insert(0F, Link.assets("textures/test.png"));
        hand.color.insert(0F, Color.rgba(0x80FF00FF));
        hand.pose.insert(0F, pose);
        hand.rightPose.insert(0F, rightPose);
        hand.mainArm.insert(0F, true);
        hand.rightSwingProgress.insert(2F, 0.45F);
        hand.mainEquip.insert(2F, 0.25F);
        hand.activeHand.insert(2F, 1);
        hand.useTime.insert(2F, 12);
        hand.bobPhase.insert(2F, 3.5F);
        hand.bobStrength.insert(2F, 0.8F);
        hand.renderYaw.insert(2F, 90F);
        hand.renderPitch.insert(2F, -15F);

        BaseType data = hand.toData();
        RecordedHandData loaded = new RecordedHandData();

        loaded.fromData(data);

        check(!loaded.visible.interpolate(0F), "Hand visible round-trips");
        check("player/alex".equals(loaded.model.interpolate(0F)), "Hand model round-trips");
        check(Link.assets("textures/test.png").equals(loaded.texture.interpolate(0F)), "Hand texture round-trips");
        check(Math.abs(loaded.rightPose.interpolate(0F).translate.x - 1F) < 0.001F, "Hand right pose round-trips");
        check(loaded.mainArm.interpolate(0F), "Hand main arm round-trips");
        check(Math.abs(loaded.rightSwingProgress.interpolate(2F) - 0.45F) < 0.001F, "Hand swing progress round-trips");
        check(loaded.activeHand.interpolate(2F) == 1, "Hand active hand round-trips");
        check(loaded.useTime.interpolate(2F) == 12, "Hand use time round-trips");
        check(Math.abs(loaded.renderYaw.interpolate(2F) - 90F) < 0.001F, "Hand render yaw round-trips");

        String[] authored = {
            "hotbar_layout", "hotbar_visible", "hotbar_status_bars_visible", "hotbar_crosshair",
            "hotbar_absorption_flash", "pov_hand_visible", "pov_hand_model", "pov_hand_texture",
            "pov_hand_color", "pov_hand_camera_offset", "pov_hand_pose", "pov_hand_item_pose",
            "pov_hand_right_hand_visible", "pov_hand_left_hand_visible", "pov_hand_right_pose",
            "pov_hand_left_pose", "pov_hand_main_arm"
        };

        for (String id : authored)
        {
            check(RecordedHandData.isAuthoredChannel(id), "Authored channel recognized: " + id);
        }

        check(!RecordedHandData.isAuthoredChannel("pov_hand_right_swing_progress"), "Playback channel is not authored");
        check(!RecordedHandData.isAuthoredChannel("pov_hand_color_overlay"), "Config overlay channel is not authored");
        check(!RecordedHandData.isAuthoredChannel("hotbar_health"), "Vitals channel is not authored");
    }


    private static void testRecordedPovActions()
    {
        RecordedPovActions actions = new RecordedPovActions();

        check("pov_actions".equals(actions.getId()), "RecordedPovActions uses id pov_actions");
        check(actions.getClips(0).isEmpty(), "RecordedPovActions starts empty");
    }


    private static void testModelFormFpPropertiesAndEnsureOverlays()
    {
        BBSSettings.recordingTransformOverlays = new ValueInt("transform_overlays", 2);
        BBSSettings.recordingPoseOverlays = new ValueInt("pose_overlays", 1);

        ModelForm form = new ModelForm();

        form.fpMain.set("custom_right");
        form.fpOffhand.set("custom_left");
        form.boneTracks.set(false);

        HandBoneUtils.ensureOverlays(form);

        check(form.boneTracks.get(), "ensureOverlays enables root boneTracks");
        check(form.get("transform_overlay0") != null && form.get("transform_overlay1") != null, "ensureOverlays creates transform overlays");
        check(form.get("pose_overlay0") != null, "ensureOverlays creates pose overlays");
        check("custom_right".equals(HandBoneUtils.resolveMainBone(form)), "resolveMainBone returns fpMain");
        check("custom_left".equals(HandBoneUtils.resolveOffhandBone(form)), "resolveOffhandBone returns fpOffhand");

        ModelForm defaults = new ModelForm();
        ModelForm deserialized = new ModelForm();

        deserialized.fpMain.fromData(form.fpMain.toData());
        deserialized.fpOffhand.fromData(form.fpOffhand.toData());

        check("right_arm".equals(HandBoneUtils.resolveMainBone(defaults)), "resolveMainBone falls back to right_arm");
        check("left_arm".equals(HandBoneUtils.resolveOffhandBone(defaults)), "resolveOffhandBone falls back to left_arm");
        check("custom_right".equals(deserialized.fpMain.get()), "ModelForm.fpMain round-trips");
        check("custom_left".equals(deserialized.fpOffhand.get()), "ModelForm.fpOffhand round-trips");
    }


    private static void testReplayKeyframesContainsPovChannels()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("test_pov_keyframes");

        keyframes.hud.health.insert(0F, 14);
        keyframes.hand.mainArm.insert(0F, true);

        MapType data = (MapType) keyframes.toData();
        CharacterKeyframes loaded = new CharacterKeyframes("loaded");

        loaded.fromData(data);

        check(keyframes.get("hotbar_health") == keyframes.hud.health, "hotbar_health registered directly on ReplayKeyframes");
        check(keyframes.get("pov_hand_main_arm") == keyframes.hand.mainArm, "pov_hand_main_arm registered directly on ReplayKeyframes");
        check(keyframes.get("pov_base_form") == keyframes.hand.baseForm, "pov_base_form registered directly on ReplayKeyframes");
        check(loaded.hud.health.interpolate(0F) == 14, "ReplayKeyframes round-trips HUD health");
        check(loaded.hand.mainArm.interpolate(0F), "ReplayKeyframes round-trips Hand mainArm");

        try
        {
            check(Character.class.getField("povEnabled").getType() == ValueBoolean.class, "Replay has povEnabled");
            check(Character.class.getField("povCameraShake").getType() == ValueBoolean.class, "Replay has povCameraShake");
            check(Character.class.getField("povActions").getType() == RecordedPovActions.class, "Replay has povActions");
        }
        catch (NoSuchFieldException e)
        {
            check(false, "Replay missing POV field: " + e.getMessage());
        }
    }


    private static void testPovClipSerializationAndPerspective()
    {
        PovClip clip = new PovClip();

        clip.selector.set(2);
        clip.hands.set(false);
        clip.hud.set(false);
        clip.crosshair.set(false);
        clip.actions.set(false);
        clip.screenEffects.set(false);
        clip.cursor.set(false);
        clip.cameraShake.set(false);
        clip.headLook.set(false);
        clip.blockOutline.set(false);
        clip.fov.set(95F);
        clip.hudScale.set(1.5F);
        clip.hudX.set(12F);
        clip.hudY.set(-8F);
        clip.guiScale.set(0.75F);
        clip.guiX.set(-16F);
        clip.guiY.set(20F);
        clip.setPerspective(1);

        check(!clip.hands.get() && !clip.crosshair.get(), "3P perspective disables hands and crosshair");
        clip.setPerspective(0);
        check(clip.hands.get() && clip.crosshair.get(), "1P perspective re-enables hands and crosshair");

        clip.setPerspective(2);
        BaseType data = clip.toData();
        PovClip loaded = new PovClip();

        loaded.fromData(data);

        check(loaded.selector.get() == 2, "PovClip selector round-trips");
        check(!loaded.hud.get() && !loaded.actions.get() && !loaded.screenEffects.get(), "PovClip output toggles round-trip");
        check(!loaded.cursor.get() && !loaded.cameraShake.get() && !loaded.blockOutline.get(), "PovClip extra toggles round-trip");
        check(!loaded.headLook.get(), "PovClip headLook flag round-trips");
        check(loaded.perspective.get() == 2, "PovClip perspective round-trips");
        check(Math.abs(loaded.fov.get() - 95F) < 0.001F, "PovClip fov round-trips");
        check(Math.abs(loaded.hudScale.get() - 1.5F) < 0.001F
            && Math.abs(loaded.hudX.get() - 12F) < 0.001F
            && Math.abs(loaded.hudY.get() - (-8F)) < 0.001F, "PovClip HUD scale & offset round-trip");
        check(Math.abs(loaded.guiScale.get() - 0.75F) < 0.001F
            && Math.abs(loaded.guiX.get() - (-16F)) < 0.001F
            && Math.abs(loaded.guiY.get() - 20F) < 0.001F, "PovClip GUI scale & offset round-trip");
        check(!loaded.hands.get() && !loaded.crosshair.get(), "PovClip 3P hands/crosshair state round-trips");
    }


    private static void testPovClipLayerPrecedence()
    {
        ClipFactory factory = new ClipFactory();

        factory.register(Link.bbs("pov"), PovClip.class);
        Clips clips = new Clips("camera", factory);
        PovClip low = new PovClip();
        PovClip high = new PovClip();
        PovClip disabled = new PovClip();

        low.tick.set(0);
        low.duration.set(100);
        low.layer.set(1);

        high.tick.set(10);
        high.duration.set(20);
        high.layer.set(4);

        disabled.tick.set(10);
        disabled.duration.set(20);
        disabled.layer.set(9);
        disabled.enabled.set(false);

        clips.addClip(low);
        clips.addClip(high);
        clips.addClip(disabled);

        check(PovCameraClips.isTopPovClip(clips, low, 5), "Low layer POV clip wins when alone");
        check(!PovCameraClips.isTopPovClip(clips, low, 15), "Low layer POV clip loses when overlapped");
        check(PovCameraClips.isTopPovClip(clips, high, 15), "Highest enabled layer POV clip wins");
        check(!PovCameraClips.isTopPovClip(clips, disabled, 15), "Disabled higher layer POV clip is ignored");

        Clips legacyClips = new Clips("camera", factory);
        IdleClip idle = new IdleClip();

        idle.layer.set(9);
        idle.duration.set(120);
        legacyClips.addClip(idle);

        PovClip migrated = PovCameraClips.createLegacyClip(legacyClips, 0, 120);

        check(migrated != null, "createLegacyClip creates PovClip");
        check(migrated.layer.get() == 10, "createLegacyClip places clip at topLayer + 1");
        check(migrated.duration.get() == 120, "createLegacyClip spans full duration");
        check(PovCameraClips.createLegacyClip(legacyClips, 0, 120) == null, "createLegacyClip skips when PovClip already exists");

        Clips cutawayClips = new Clips("camera", factory);
        PovClip basePov = new PovClip();

        basePov.tick.set(0);
        basePov.duration.set(100);
        basePov.layer.set(1);
        cutawayClips.addClip(basePov);

        IdleClip lowerIdle = new IdleClip();

        lowerIdle.tick.set(0);
        lowerIdle.duration.set(100);
        lowerIdle.layer.set(0);
        cutawayClips.addClip(lowerIdle);
        check(PovCameraClips.isTopPovClip(cutawayClips, basePov, 5), "Lower IdleClip does not suppress higher PovClip");

        IdleClip upperIdle = new IdleClip();

        upperIdle.tick.set(10);
        upperIdle.duration.set(20);
        upperIdle.layer.set(2);
        cutawayClips.addClip(upperIdle);
        check(PovCameraClips.getActivePovClip(cutawayClips, 15) == null, "Higher enabled IdleClip suppresses active PovClip");
        check(!PovCameraClips.isTopPovClip(cutawayClips, basePov, 15), "Higher enabled IdleClip clears isTopPovClip");
        check(PovCameraClips.isHighestPovClip(cutawayClips, basePov, 15), "isHighestPovClip stays true for enveloped transition under IdleClip");
        check(PovCameraClips.getActivePovClip(cutawayClips, 5) == basePov, "PovClip resumes outside IdleClip range");

        upperIdle.enabled.set(false);
        check(PovCameraClips.getActivePovClip(cutawayClips, 15) == basePov, "Disabled higher IdleClip does not suppress PovClip");
        upperIdle.enabled.set(true);

        PovClip topPov = new PovClip();

        topPov.tick.set(15);
        topPov.duration.set(10);
        topPov.layer.set(3);
        cutawayClips.addClip(topPov);
        check(PovCameraClips.getActivePovClip(cutawayClips, 18) == topPov, "PovClip stacked above IdleClip becomes active again");

        TranslateClip translate = new TranslateClip();

        translate.tick.set(0);
        translate.duration.set(100);
        translate.layer.set(5);
        AngleClip angle = new AngleClip();

        angle.tick.set(0);
        angle.duration.set(100);
        angle.layer.set(6);
        ShakeClip shake = new ShakeClip();

        shake.tick.set(0);
        shake.duration.set(100);
        shake.layer.set(7);
        cutawayClips.addClip(translate);
        cutawayClips.addClip(angle);
        cutawayClips.addClip(shake);
        check(PovCameraClips.getActivePovClip(cutawayClips, 5) == basePov, "Higher modifier clips keep PovClip active");

        KeyframeClip additiveKf = new KeyframeClip();

        additiveKf.tick.set(0);
        additiveKf.duration.set(100);
        additiveKf.layer.set(8);
        additiveKf.additive.set(true);
        additiveKf.x.insert(0F, 1D);
        cutawayClips.addClip(additiveKf);
        check(PovCameraClips.getActivePovClip(cutawayClips, 5) == basePov, "Higher additive KeyframeClip keeps PovClip active");

        KeyframeClip emptyKf = new KeyframeClip();

        emptyKf.tick.set(0);
        emptyKf.duration.set(100);
        emptyKf.layer.set(9);
        cutawayClips.addClip(emptyKf);
        check(PovCameraClips.getActivePovClip(cutawayClips, 5) == basePov, "Empty non-additive KeyframeClip does not suppress PovClip");

        PathClip emptyPath = new PathClip();

        emptyPath.tick.set(0);
        emptyPath.duration.set(100);
        emptyPath.layer.set(10);
        cutawayClips.addClip(emptyPath);
        check(PovCameraClips.getActivePovClip(cutawayClips, 5) == basePov, "Empty PathClip does not suppress PovClip");

        DollyClip dolly = new DollyClip();

        dolly.tick.set(30);
        dolly.duration.set(10);
        dolly.layer.set(11);
        cutawayClips.addClip(dolly);
        check(PovCameraClips.getActivePovClip(cutawayClips, 35) == null, "Higher DollyClip suppresses PovClip");

        PathClip path = new PathClip();

        path.tick.set(40);
        path.duration.set(10);
        path.layer.set(11);
        path.points.add(new Position(0F, 0F, 0F, 0F, 0F));
        cutawayClips.addClip(path);
        check(PovCameraClips.getActivePovClip(cutawayClips, 45) == null, "Higher non-empty PathClip suppresses PovClip");

        KeyframeClip overwriteKf = new KeyframeClip();

        overwriteKf.tick.set(50);
        overwriteKf.duration.set(10);
        overwriteKf.layer.set(11);
        overwriteKf.x.insert(0F, 5D);
        cutawayClips.addClip(overwriteKf);
        check(PovCameraClips.getActivePovClip(cutawayClips, 55) == null, "Higher non-additive KeyframeClip with pose channels suppresses PovClip");

        Clips hideClips = new Clips("camera", factory);
        PovClip filmPov = new PovClip();
        IdleClip filmIdle = new IdleClip();

        filmPov.tick.set(0);
        filmPov.duration.set(40);
        filmPov.layer.set(0);
        filmPov.selector.set(0);
        filmIdle.tick.set(10);
        filmIdle.duration.set(10);
        filmIdle.layer.set(1);
        hideClips.addClip(filmPov);
        hideClips.addClip(filmIdle);
        check(PovCameraClips.getHiddenReplayIndex(hideClips, 1, 5) == 0, "PovClip hides replay when not overlapped by IdleClip");
        check(PovCameraClips.getHiddenReplayIndex(hideClips, 1, 15) == -1, "Higher IdleClip un-hides POV replay during cutaway");
    }


    private static void testPovSmoothSneakEma()
    {
        KeyframeChannel<Double> sneaking = new KeyframeChannel<>("sneaking", KeyframeFactories.DOUBLE);

        sneaking.insert(0F, 0D);
        sneaking.insert(9F, 0D);
        sneaking.insert(10F, 1D);

        double standing = 1.62D;
        double sneak = PovSmoothSneak.computeSneakTarget(1.5D);

        check(Math.abs(sneak - 1.275D) < 0.001D, "Sneak target matches max(0.4, 1.5 * 0.85)");
        check(Math.abs(PovSmoothSneak.computeSneakTarget(0.2D) - 0.4D) < 0.001D, "Sneak target clamps at 0.4");

        double beforeSneak = PovSmoothSneak.computeEyeHeight(sneaking, 0, 9F, standing, sneak);
        double atStartSneak = PovSmoothSneak.computeEyeHeight(sneaking, 0, 10F, standing, sneak);
        double midFrac = PovSmoothSneak.computeEyeHeight(sneaking, 0, 10.5F, standing, sneak);
        double settledSneak = PovSmoothSneak.computeEyeHeight(sneaking, 0, 30F, standing, sneak);

        check(Math.abs(beforeSneak - standing) < 0.001D, "Before sneak eye height equals standing");
        check(atStartSneak < standing && atStartSneak > sneak, "At sneak start tick, EMA moves halfway toward sneak");
        check(Math.abs(atStartSneak - (standing + (sneak - standing) * 0.5D)) < 0.001D, "First sneak tick applies 0.5 EMA step");
        check(midFrac < atStartSneak && midFrac > settledSneak, "Fractional tick interpolates smoothly between tick EMAs");
        check(Math.abs(settledSneak - sneak) < 0.01D, "After >8 ticks eye height converges to sneak target");
    }


    private static void testHeadBoneResolution()
    {
        Set<String> exact = Set.of("body", "head", "right_arm");
        Set<String> suffix = Set.of("root", "torso/Head", "arm");
        Set<String> dotSuffix = Set.of("root", "rig.head", "leg");
        Set<String> trailing = Set.of("root", "player_head");

        check("head".equals(PovHeadLookEvaluator.findHeadBone(exact)), "Exact head bone resolves");
        check("torso/Head".equals(PovHeadLookEvaluator.findHeadBone(suffix)), "Slash-suffixed head bone resolves");
        check("rig.head".equals(PovHeadLookEvaluator.findHeadBone(dotSuffix)), "Dot-suffixed head bone resolves");
        check("player_head".equals(PovHeadLookEvaluator.findHeadBone(trailing)), "Trailing head bone resolves");
    }


    private static void testWorldSpaceHandKeyframeEyeAndAngleSync()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("pov_sync");
        keyframes.x.insert(0F, 10D);
        keyframes.x.insert(10F, 30D);
        keyframes.y.insert(0F, 64D);
        keyframes.y.insert(10F, 66D);
        keyframes.z.insert(0F, -4D);
        keyframes.z.insert(10F, 6D);
        keyframes.headYaw.insert(0F, 10D);
        keyframes.headYaw.insert(10F, 50D);
        keyframes.pitch.insert(0F, -5D);
        keyframes.pitch.insert(10F, 15D);
        LookTrack.getOrCreateLookYaw(keyframes).insert(0F, 4D);
        LookTrack.getOrCreateLookPitch(keyframes).insert(0F, -2D);

        /* Deliberately phase-shift entity prev/curr away from keyframe curve at tick 5.5 */
        StubEntity entity = new StubEntity(null);
        entity.setPrevX(0D);
        entity.setPrevY(60D);
        entity.setPrevZ(0D);
        entity.setPosition(2D, 60D, 0D);
        entity.setPrevHeadYaw(-90F);
        entity.setHeadYaw(-80F);
        entity.setPrevPitch(40F);
        entity.setPitch(45F);

        float exactTick = 5.5F;
        float transition = 0.5F;
        double eyeHeight = PovSmoothSneak.DEFAULT_STANDING_EYE_HEIGHT;
        Vector3d camEye = PovHeadLookEvaluator.interpolateKeyframeEye(keyframes, exactTick, entity, eyeHeight, transition);
        Angle camAngles = PovHeadLookEvaluator.interpolateKeyframeAngle(keyframes, exactTick, entity, 70F, transition);

        check(Math.abs(camEye.x - 21D) < 0.0001D, "Keyframe eye X matches replay keyframe interpolation");
        check(Math.abs(camEye.y - (65.1D + eyeHeight)) < 0.0001D, "Keyframe eye Y matches replay keyframe + eyeHeight");
        check(Math.abs(camEye.z - 1.5D) < 0.0001D, "Keyframe eye Z matches replay keyframe interpolation");
        check(Math.abs((camAngles.yaw - 180F) - 36F) < 0.0001F, "Keyframe headYaw includes TRACK_LOOK_YAW offset");
        check(Math.abs(camAngles.pitch - 4F) < 0.0001F, "Keyframe pitch includes TRACK_LOOK_PITCH offset");

        Vec3d camPos = new Vec3d(camEye.x, camEye.y, camEye.z);
        Matrix4f eyeToCam = PovHandRenderer.createEyeToCameraMatrix(keyframes, entity, exactTick, eyeHeight, transition, camPos);
        Vector3f delta = eyeToCam.getTranslation(new Vector3f());

        check(delta.length() < 0.0001F, "World-space hand eye-to-camera offset is zero when camera uses keyframe eye");

        Matrix4f expectedRot = PovHandRenderer.createEyeRotation(36F, 4F);
        Matrix4f actualRot = PovHandRenderer.createEyeRotation(keyframes, entity, exactTick, transition);

        check(actualRot.equals(expectedRot, 0.0001F), "World-space hand eye rotation matches keyframe headYaw/pitch");

        /* LookTrack.TRACK_LOOK_AT must fall back to entity lerp */
        LookTrack.getOrCreateLookAt(keyframes).insert(0F, new LookAtTarget());
        Angle lookAtAngles = PovHeadLookEvaluator.interpolateKeyframeAngle(keyframes, exactTick, entity, 70F, transition);

        check(Math.abs((lookAtAngles.yaw - 180F) - (-85F)) < 0.0001F, "TRACK_LOOK_AT falls back to entity headYaw lerp");
        check(Math.abs(lookAtAngles.pitch - 42.5F) < 0.0001F, "TRACK_LOOK_AT falls back to entity pitch lerp");

        /* Empty position channels must fall back to entity lerp */
        CharacterKeyframes emptyKeyframes = new CharacterKeyframes("empty_sync");
        Vector3d fallbackEye = PovHeadLookEvaluator.interpolateKeyframeEye(emptyKeyframes, exactTick, entity, eyeHeight, transition);

        check(Math.abs(fallbackEye.x - 1D) < 0.0001D, "Empty X channel falls back to entity lerp");
        check(Math.abs(fallbackEye.y - (60D + eyeHeight)) < 0.0001D, "Empty Y channel falls back to entity lerp");
    }


    private static void testPovCameraModeAndF4ClockAndProtection()
    {
        check(UIProjectController.CAMERA_MODE_POV == 6, "CAMERA_MODE_POV is 6");
        check(UIProjectController.MODE_COUNT == 7, "MODE_COUNT is 7");

        float cursorAtStart = PovPlaybackContext.computeExportCursor(10F, 5, 5, 60);
        float cursorAt60Frames = PovPlaybackContext.computeExportCursor(10F, 5, 65, 60);
        float cursorAt20Fps = PovPlaybackContext.computeExportCursor(0F, 0, 10, 20);

        check(Math.abs(cursorAtStart - 10F) < 0.0001F, "F4 export cursor starts at baseCursor");
        check(Math.abs(cursorAt60Frames - 30F) < 0.0001F, "60 frames at 60fps advances 20 ticks");
        check(Math.abs(cursorAt20Fps - 10F) < 0.0001F, "10 frames at 20fps advances 10 ticks");

        UUID playerId = UUID.randomUUID();

        check(!PovPlayerProtection.isProtected(playerId), "Player unprotected initially");
        PovPlayerProtection.acquire(playerId);
        PovPlayerProtection.acquire(playerId);
        check(PovPlayerProtection.isProtected(playerId), "Player protected after acquire");
        PovPlayerProtection.release(playerId);
        check(PovPlayerProtection.isProtected(playerId), "Ref-counted protection stays active after 1 of 2 releases");
        PovPlayerProtection.release(playerId);
        check(!PovPlayerProtection.isProtected(playerId), "Protection clears after matching release");
    }


    private static void testHandSamplingMathAndInheritance()
    {
        check(Math.abs(HandSampler.unwrapCyclic(0.9F, 0.1F, 0.5F) - 0.0F) < 0.0001F, "Cyclic swing unwrap 0.9 -> 0.1 @ 0.5 == 0.0");
        check(Math.abs(HandSampler.unwrapCyclic(0.8F, 0.2F, 0.5F) - 0.0F) < 0.0001F, "Cyclic swing unwrap 0.8 -> 0.2 @ 0.5 == 0.0");
        check(Math.abs(HandSampler.unwrapCyclic(0.2F, 0.8F, 0.5F) - 0.5F) < 0.0001F, "Normal swing lerp 0.2 -> 0.8 @ 0.5 == 0.5");

        CharacterKeyframes keyframes = new CharacterKeyframes("hand_math");

        keyframes.hand.rightSwingProgress.insert(0F, 0.9F);
        keyframes.hand.rightSwingProgress.insert(1F, 0.1F);
        keyframes.hand.mainEquip.insert(0F, 0.75F);
        keyframes.hand.activeHand.insert(0F, 0);

        PoseTransform rightPose = new PoseTransform();

        rightPose.fix = 0.25F;
        keyframes.hand.rightPose.insert(0F, rightPose);

        Pose pose = new Pose();
        PoseTransform finger = new PoseTransform();

        finger.fix = 0.6F;
        pose.transforms.put("finger", finger);
        keyframes.hand.pose.insert(0F, pose);

        HandState atHalf = HandSampler.sample(keyframes, 0.5F);

        check(Math.abs(atHalf.rightSwingProgress - 0.0F) < 0.0001F, "Channel swing unwrap at 0.5F == 0.0F");
        check(Math.abs(atHalf.mainEquip - 0.25F) < 0.0001F, "Equip inverts 1F - 0.75F == 0.25F");
        check(Math.abs(HandSampler.invertEquip(0.75F, true) - 1.0F) < 0.0001F, "Spyglass forces equip == 1.0F");
        check(Math.abs(atHalf.lagInfluence - 0.4F) < 0.0001F, "Lag inertia influence = 1F - max(fix) == 0.4F");

        Form fallback = HandSampler.resolveBaseForm(null, null);

        check(fallback instanceof ModelForm modelFallback && "player/steve".equals(modelFallback.model.get()), "Unset forms fall back to player/steve");

        ModelForm replayModel = new ModelForm();

        replayModel.model.set("player/alex");
        replayModel.texture.set(Link.assets("textures/alex_skin.png"));

        Form fromReplay = HandSampler.resolveBaseForm(null, replayModel);

        check(fromReplay == replayModel, "Replay form inherits when pov_base_form is null");

        ModelForm povBase = new ModelForm();

        povBase.model.set("custom/arm");
        povBase.texture.set(Link.assets("textures/arm_skin.png"));

        Form fromBase = HandSampler.resolveBaseForm(povBase, replayModel);

        check(fromBase == povBase, "pov_base_form takes precedence over replay form");

        HandState matchingState = new HandState();

        matchingState.model = "";
        check(Link.assets("textures/arm_skin.png").equals(HandSampler.resolveEffectiveTexture(fromBase, matchingState)), "Texture inherits when model matches base model");

        HandState overriddenState = new HandState();

        overriddenState.model = "other/arm";
        check(HandSampler.resolveEffectiveTexture(fromBase, overriddenState) == null, "Texture does not inherit when model differs from base model");
    }


    private static void testHandStateApplierAndPlaybackSession()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("applier");
        ModelForm base = new ModelForm();

        base.model.set("player/steve");
        keyframes.hand.baseForm.set(base);

        KeyframeChannel boneChannel = keyframes.hand.handPoseTracks.getOrCreate(base, TrackId.bone("", "sleeve"));
        PoseTransform boneTransform = new PoseTransform();

        boneTransform.translate.set(0F, 2F, 0F);
        boneChannel.insert(0F, boneTransform);

        Pose overlay = new Pose();
        PoseTransform armOverlay = new PoseTransform();

        armOverlay.translate.set(1F, 0F, 0F);
        overlay.transforms.put("right_arm", armOverlay);
        keyframes.hand.pose.insert(0F, overlay);

        HandState state = HandSampler.sample(keyframes, 0F);

        HandStateApplier.apply(base, keyframes.hand, state, 0F);
        check(base.pose.get().get("sleeve") != null && Math.abs(base.pose.get().get("sleeve").translate.y - 2F) < 0.001F, "HandStateApplier applies descendant bone tracks");
        check(base.poseOverlay.get().get("right_arm") != null && Math.abs(base.poseOverlay.get().get("right_arm").translate.x - 1F) < 0.001F, "HandStateApplier applies pose overlay");

        HandStateApplier.reset(base, keyframes.hand);
        check(base.pose.get().get("sleeve") == null, "HandStateApplier reset clears runtime bone track pose");
        check(base.poseOverlay.get().get("right_arm") == null, "HandStateApplier reset clears runtime pose overlay");

        /* HandPlaybackSession checks */
        HandState inactiveState = new HandState();

        inactiveState.activeHand = 0;
        inactiveState.activeItem = null;
        inactiveState.rightSwingProgress = 0.6F;

        HandPlaybackSession.begin(inactiveState, 10.25F);
        check(!HandPlaybackSession.isUsingItem(), "activeHand == 0 disables isUsingItem");
        check(HandPlaybackSession.getActiveItemOrNull() == null, "activeHand == 0 yields empty activeItem");
        check(HandPlaybackSession.getItemUseTimeLeft() == 0, "activeHand == 0 yields 0 itemUseTimeLeft");
        check(Math.abs(HandPlaybackSession.getItemRenderTickDelta() - 0.25F) < 0.0001F, "itemRenderTickDelta uses fractional tick");
        check(Math.abs(HandPlaybackSession.getEffectiveSwingProgress(inactiveState, Hand.MAIN_HAND) - 0.6F) < 0.0001F, "Normal swing preserved when not consuming");
        check(HandPlaybackSession.shouldSuppressConsumeSwing(0, UseAction.EAT), "Consume EAT swing suppressed when activeHand == 0");
        check(HandPlaybackSession.shouldSuppressConsumeSwing(0, UseAction.DRINK), "Consume DRINK swing suppressed when activeHand == 0");
        check(!HandPlaybackSession.shouldSuppressConsumeSwing(1, UseAction.EAT), "Active EAT swing preserved when activeHand == 1");
        check(HandPlaybackSession.computeTimeLeft(72000, 10) == 72000 - 11, "computeTimeLeft computes maxUseTime - useTime - 1");
        HandPlaybackSession.end();
    }


    private static void testHandProjectionItemPoseMatricesAndDepthModes()
    {
        Matrix4f proj = PovHandRenderer.createHandProjection(16F / 9F);
        float expectedM11 = 1F / (float) Math.tan(Math.toRadians(70D) * 0.5D);

        check(Math.abs(proj.m11() - expectedM11) < 0.001F, "Hand projection uses 70 degree vertical FOV");
        check(Math.abs(proj.m00() - expectedM11 / (16F / 9F)) < 0.001F, "Hand projection uses 16:9 aspect ratio");

        HandState state = new HandState();
        PoseTransform mainItemPose = state.itemPose.getOrCreate(HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM);

        mainItemPose.translate.set(16F, 32F, -16F);
        mainItemPose.scale.set(2F, 2F, 2F);

        MatrixStack itemStack = new MatrixStack();

        PovItemPose.apply(itemStack, state, Hand.MAIN_HAND);
        Vector3f itemTranslation = itemStack.peek().getPositionMatrix().getTranslation(new Vector3f());

        check(Math.abs(itemTranslation.x - (-1F)) < 0.001F && Math.abs(itemTranslation.y - 2F) < 0.001F && Math.abs(itemTranslation.z - (-1F)) < 0.001F, "PovItemPose translates (-x/16, y/16, z/16)");
        check("Main Hand Item".equals(PovItemPose.getVirtualBone(Hand.MAIN_HAND)), "Main hand virtual bone matches Main Hand Item");
        check("Off Hand Item".equals(PovItemPose.getVirtualBone(Hand.OFF_HAND)), "Off hand virtual bone matches Off Hand Item");

        /* PovHandMatrices + fallback */
        PovHandMatrices.clear();
        PovHandMatrices.putFull("right_arm", new Matrix4f().translate(1F, 2F, 3F));

        Matrix4f resolved = PovHandMatrices.getFull("right_arm");
        Vector3f resolvedPos = resolved.getTranslation(new Vector3f());

        check(Math.abs(resolvedPos.x - 1F) < 0.001F && Math.abs(resolvedPos.y - 2F) < 0.001F && Math.abs(resolvedPos.z - 3F) < 0.001F, "PovHandMatrices resolves captured bone");

        Matrix4f fallback = PovBodyPartPlayback.resolveAttachmentMatrix(null);
        Vector3f fallbackPos = fallback.getTranslation(new Vector3f());

        check(Math.abs(fallbackPos.x) < 0.001F && Math.abs(fallbackPos.y - (-0.75F)) < 0.001F && Math.abs(fallbackPos.z - (-1.2F)) < 0.001F, "Unattached bodypart uses camera-space fallback translate(0, -0.75, -1.2)");

        /* Lag & bobbing math */
        state.lagInfluence = 0.5F;
        state.bobPhase = 0.5F;
        state.bobStrength = 1F;

        MatrixStack bobStack = new MatrixStack();

        PovHandRenderer.applyBobbing(bobStack, state);
        Vector3f bobPos = bobStack.peek().getPositionMatrix().getTranslation(new Vector3f());

        check(Math.abs(bobPos.x - (-0.25F)) < 0.001F, "Bobbing translates sin(-0.5*PI) * 0.5 * 0.5 = -0.25");

        /* All 4 (worldInteraction, replayInteraction) depth modes in Standard GL and Iris [0.4375, 0.5625] */
        float dWorld = 0.8F;
        float dReplay = 0.6F;

        check(Math.abs(PovHandDepthManager.computePreparedDepth(dWorld, dReplay, false, false, false) - 1F) < 0.0001F, "Depth (false, false) standard == 1.0");
        check(Math.abs(PovHandDepthManager.computePreparedDepth(dWorld, dReplay, true, false, false) - dWorld) < 0.0001F, "Depth (true, false) standard == dWorld");
        check(Math.abs(PovHandDepthManager.computePreparedDepth(dWorld, dReplay, false, true, false) - dReplay) < 0.0001F, "Depth (false, true) standard == dReplay when replay closer");
        check(Math.abs(PovHandDepthManager.computePreparedDepth(0.5F, 0.7F, false, true, false) - 1F) < 0.0001F, "Depth (false, true) standard == 1.0 when world closer");
        check(Math.abs(PovHandDepthManager.computePreparedDepth(dWorld, dReplay, true, true, false) - dReplay) < 0.0001F, "Depth (true, true) standard == dReplay");

        float irisWorld = PovHandDepthManager.computePreparedDepth(0.8F, 0.6F, true, false, true);
        float irisReplay = PovHandDepthManager.computePreparedDepth(0.8F, 0.6F, false, true, true);
        float irisBoth = PovHandDepthManager.computePreparedDepth(0.8F, 0.6F, true, true, true);

        check(Math.abs(irisWorld - (0.4375F + 0.8F * 0.125F)) < 0.0001F, "Depth (true, false) Iris compressed into [0.4375, 0.5625]");
        check(Math.abs(irisReplay - (0.4375F + 0.6F * 0.125F)) < 0.0001F, "Depth (false, true) Iris compressed into [0.4375, 0.5625]");
        check(Math.abs(irisBoth - (0.4375F + 0.6F * 0.125F)) < 0.0001F, "Depth (true, true) Iris compressed into [0.4375, 0.5625]");
        check(Math.abs(PovHandDepthManager.mergeDepth(0.9F, irisBoth, irisBoth) - 0.9F) < 0.0001F, "mergeDepth preserves dSaved when hand did not draw");
        check(Math.abs(PovHandDepthManager.mergeDepth(0.9F, irisBoth, 0.45F) - 0.45F) < 0.0001F, "mergeDepth takes min(dSaved, dHand) when hand drew");
        check(Math.abs(PovHandDepthManager.mergeDepth(0.42F, irisBoth, 0.45F) - 0.42F) < 0.0001F, "mergeDepth preserves closer dSaved");

        PovHandMatrices.clear();
        check(MathUtils.PI > 3F, "Sanity check");
    }


    private static void testHandEditorFovHierarchySuppressionAndModelFactory()
    {
        /* 16:9 letterbox & outer FOV checks */
        Area exact16x9 = UIPovHandEditor.computeCentered16x9(new Area(0, 0, 1920, 1080));

        check(exact16x9.x == 0 && exact16x9.y == 0 && exact16x9.w == 1920 && exact16x9.h == 1080, "1920x1080 centered frame fills viewport");
        check(Math.abs(UIPovHandEditor.computeOuterVerticalFov(1920, 1080) - 70F) < 0.001F, "16:9 outer vertical FOV is 70 degrees");

        Area fourByThree = UIPovHandEditor.computeCentered16x9(new Area(0, 0, 800, 600));

        check(fourByThree.x == 0 && fourByThree.y == 75 && fourByThree.w == 800 && fourByThree.h == 450, "800x600 centered 16:9 frame has 75px top/bottom bars");

        float outer43 = UIPovHandEditor.computeOuterVerticalFov(800, 600);
        double expectedOuter43 = Math.toDegrees(2D * Math.atan(Math.tan(Math.toRadians(35D)) * (600D / 450D)));

        check(Math.abs(outer43 - expectedOuter43) < 0.01F, "4:3 outer vertical FOV scales across top/bottom letterbox gap");

        Area ultrawide = UIPovHandEditor.computeCentered16x9(new Area(0, 0, 2560, 1080));

        check(ultrawide.x == 320 && ultrawide.y == 0 && ultrawide.w == 1920 && ultrawide.h == 1080, "2560x1080 centered 16:9 frame has 320px left/right bars");
        check(Math.abs(UIPovHandEditor.computeOuterVerticalFov(2560, 1080) - 70F) < 0.001F, "Ultrawide vertical FOV stays 70 degrees");

        /* HandBoneHierarchy filtering */
        IBoneHierarchy full = new IBoneHierarchy()
        {
            @Override
            public Collection<String> getRootGroupKeys()
            {
                return List.of("root");
            }


            @Override
            public Collection<String> getDirectChildrenKeys(String key)
            {
                if ("root".equals(key))
                {
                    return List.of("torso", "right_arm", "left_arm");
                }

                if ("torso".equals(key))
                {
                    return List.of("head");
                }

                if ("right_arm".equals(key))
                {
                    return List.of("right_sleeve");
                }

                if ("left_arm".equals(key))
                {
                    return List.of("left_sleeve");
                }

                return Collections.emptyList();
            }


            @Override
            public String getParentGroupKey(String key)
            {
                return switch (key)
                {
                    case "torso", "right_arm", "left_arm" -> "root";
                    case "head" -> "torso";
                    case "right_sleeve" -> "right_arm";
                    case "left_sleeve" -> "left_arm";
                    default -> null;
                };
            }
        };

        ModelForm form = new ModelForm();
        IBoneHierarchy handOnly = HandBoneHierarchy.wrap(full, form);
        List<String> handOrder = handOnly.getGroupKeysInHierarchyOrder();

        check(handOrder.equals(List.of("right_arm", "right_sleeve", "left_arm", "left_sleeve")), "HandBoneHierarchy filters strictly to main + offhand arm subtrees");
        check(handOnly.getParentGroupKey("right_arm") == null && handOnly.getParentGroupKey("left_arm") == null, "Arm roots promote to top-level in HandBoneHierarchy");
        check("right_arm".equals(handOnly.getParentGroupKey("right_sleeve")), "HandBoneHierarchy preserves child parent links");

        /* UIReplaysEditor conflicting hotbar/pov suppression */
        check(UICharactersEditor.isSuppressedPovSheet("item_slot_0"), "item_slot_0 suppressed in UIReplaysEditor");
        check(UICharactersEditor.isSuppressedPovSheet("selected_slot"), "selected_slot suppressed in UIReplaysEditor");
        check(UICharactersEditor.isSuppressedPovSheet("item_off_hand"), "item_off_hand suppressed in UIReplaysEditor");
        check(UICharactersEditor.isSuppressedPovSheet("hotbar_health"), "hotbar_health suppressed in UIReplaysEditor");
        check(UICharactersEditor.isSuppressedPovSheet("pov_hand_visible"), "pov_hand_visible suppressed in UIReplaysEditor");
        check(!UICharactersEditor.isSuppressedPovSheet("x"), "x kept in UIReplaysEditor");
        check(!UICharactersEditor.isSuppressedPovSheet("item_head"), "item_head armor kept in UIReplaysEditor");

        /* UIModelKeyframeFactory, UIPovEditor sections, PovBodyPartGizmoDrag camera */
        UIModelKeyframeFactory.register();
        check("pov_hand_model".equals(UIModelKeyframeFactory.MODEL_PROPERTY), "UIModelKeyframeFactory targets pov_hand_model");
        check(UIPovEditor.Section.values().length == 5, "UIPovEditor has 5 section tabs (Hotbar, Hand, BodyPart, Actions, Clip)");
        check(UIPovEditor.Section.CLIP != null, "UIPovEditor includes CLIP tab");

        float[] inset = PovHudRenderer.insetAtlasUv(0.1F, 0.2F);

        check(inset[0] > 0.1F && (inset[0] - 0.1F) < 5.0E-6F && inset[1] < 0.2F && (0.2F - inset[1]) < 5.0E-6F, "PovHudRenderer.insetAtlasUv applies tight sub-texel inset");

        Camera povCam = PovBodyPartGizmoDrag.createPovCamera();

        check(Math.abs(povCam.projection.m11() - (1F / (float) Math.tan(Math.toRadians(70D) * 0.5D))) < 0.001F, "PovBodyPartGizmoDrag camera uses 70 degree projection");
    }


    private static void testHotbarLayoutTooltipCrosshairAttackAndBlockOutline()
    {
        /* HotbarLayoutTransform math */
        check(Math.abs(HotbarLayoutTransform.PIXELS_PER_UNIT - 2F) < 0.0001F, "PIXELS_PER_UNIT is 2F");
        check(Math.abs(HotbarLayoutTransform.safeScale(0F) - 0.05F) < 0.0001F, "safeScale(0F) clamps to 0.05F");
        check(Math.abs(HotbarLayoutTransform.safeScale(0.01F) - 0.05F) < 0.0001F, "safeScale(0.01F) clamps to 0.05F");
        check(Math.abs(HotbarLayoutTransform.safeScale(-0.01F) - (-0.05F)) < 0.0001F, "safeScale(-0.01F) preserves sign at -0.05F");
        check(Math.abs(HotbarLayoutTransform.safeScale(2F) - 2F) < 0.0001F, "safeScale(2F) stays 2F");
        check(Math.abs(HotbarLayoutTransform.safeScale(Float.NaN) - 1F) < 0.0001F, "safeScale(NaN) falls back to 1F");

        check(Math.abs(HotbarLayoutTransform.MASTER_PIVOT_X - 91F) < 0.0001F && Math.abs(HotbarLayoutTransform.MASTER_PIVOT_Y - 0.5F) < 0.0001F, "Master pivot is (91, 0.5)");
        check(Math.abs(HotbarLayoutTransform.SLOTS_PIVOT_X - 91F) < 0.0001F && Math.abs(HotbarLayoutTransform.SLOTS_PIVOT_Y - 11F) < 0.0001F, "Slots pivot is (91, 11)");
        check(Math.abs(HotbarLayoutTransform.HEARTS_PIVOT_X - 40.5F) < 0.0001F && Math.abs(HotbarLayoutTransform.HEARTS_PIVOT_Y - (-12.5F)) < 0.0001F, "Hearts pivot is (40.5, -12.5)");
        check(Math.abs(HotbarLayoutTransform.FOOD_PIVOT_X - 141.5F) < 0.0001F && Math.abs(HotbarLayoutTransform.FOOD_PIVOT_Y - (-12.5F)) < 0.0001F, "Food pivot is (141.5, -12.5)");
        check(Math.abs(HotbarLayoutTransform.EXP_PIVOT_X - 91F) < 0.0001F && Math.abs(HotbarLayoutTransform.EXP_PIVOT_Y - (-4.5F)) < 0.0001F, "Exp pivot is (91, -4.5)");

        Transform master = new Transform();
        Vector2f defaultOrigin = HotbarLayoutTransform.computeMasterOrigin(100F, 50F, 800F, 450F, master);

        check(Math.abs(defaultOrigin.x - 409F) < 0.001F && Math.abs(defaultOrigin.y - 478F) < 0.001F, "Default master origin places 182x22 bar at bottom center");

        master.translate.set(5F, 3F, 0F);
        master.scale.set(2F, 2F, 1F);
        Vector2f scaledOrigin = HotbarLayoutTransform.computeMasterOrigin(100F, 50F, 800F, 450F, master);

        check(Math.abs(scaledOrigin.x - 419F) < 0.001F && Math.abs(scaledOrigin.y - 450.5F) < 0.001F, "Scaled master origin applies 2 px/unit translate and 21.5*safeScale(sy)");

        /* HeldItemTooltipRenderer math */
        check(Math.abs(HeldItemTooltipRenderer.computeMaxFadeTicks(1F) - 40F) < 0.001F, "Tooltip max fade is 40 * notificationDisplayTime");
        check(Math.abs(HeldItemTooltipRenderer.computeMaxFadeTicks(0.5F) - 20F) < 0.001F, "Tooltip max fade scales with notificationDisplayTime");
        check(HeldItemTooltipRenderer.computeAlpha(10F) == 255, "Tooltip alpha clamps to 255 at >=10 ticks remaining");
        check(HeldItemTooltipRenderer.computeAlpha(5F) == 128, "Tooltip alpha fades linearly over last 10 ticks");
        check(HeldItemTooltipRenderer.computeAlpha(0F) == 0, "Tooltip alpha is 0 when expired");
        check(HeldItemTooltipRenderer.computeTooltipY(450, true) == 391, "Tooltip Y with status bars is height - 59");
        check(HeldItemTooltipRenderer.computeTooltipY(450, false) == 405, "Tooltip shifts +14 downward when !statusBarsVisible");
        check(!HeldItemTooltipRenderer.shouldRender(false, 255, true), "Tooltip suppressed while GUI open");
        check(HeldItemTooltipRenderer.shouldRender(false, 255, false), "Tooltip renders when item non-empty, alpha > 0, GUI closed");

        /* PovCrosshairRenderer suppression */
        check(PovCrosshairRenderer.shouldRender(true, true, true, false, false), "Crosshair renders in 1P when visible and unblocked");
        check(!PovCrosshairRenderer.shouldRender(false, true, true, false, false), "Crosshair hidden when !hudVisible");
        check(!PovCrosshairRenderer.shouldRender(true, false, true, false, false), "Crosshair hidden when !crosshairVisible");
        check(!PovCrosshairRenderer.shouldRender(true, true, false, false, false), "Crosshair hidden in 3P");
        check(!PovCrosshairRenderer.shouldRender(true, true, true, true, false), "Crosshair hidden when GUI active");
        check(!PovCrosshairRenderer.shouldRender(true, true, true, false, true), "Crosshair hidden when menu blocks crosshair");

        /* AttackIndicatorRenderer formula & fallback */
        check(Math.abs(AttackIndicatorRenderer.computeAttackSpeed(0D) - 4D) < 0.0001D, "Base attack speed is 4.0");
        check(Math.abs(AttackIndicatorRenderer.computeAttackSpeed(-2.4D) - 1.6D) < 0.0001D, "Sword -2.4 mod gives 1.6 attack speed");
        check(Math.abs(AttackIndicatorRenderer.computeCooldownTicks(-2.4D) - 12.5D) < 0.0001D, "20.0 / (4.0 - 2.4) = 12.5 cooldown ticks");
        check(Math.abs(AttackIndicatorRenderer.computeCooldownTicks(-3D) - 20D) < 0.0001D, "20.0 / (4.0 - 3.0) = 20.0 cooldown ticks");
        check(Math.abs(AttackIndicatorRenderer.computeCooldownProgress(6.25D, -2.4D) - 0.5F) < 0.001F, "Half cooldown progress equals 0.5F");
        check(AttackIndicatorRenderer.shouldRenderBar(0F) && AttackIndicatorRenderer.shouldRenderBar(0.5F) && !AttackIndicatorRenderer.shouldRenderBar(1F), "Attack indicator renders for 0 <= p < 1");

        CharacterKeyframes attackKeyframes = new CharacterKeyframes("attack_test");

        attackKeyframes.hand.rightSwingProgress.insert(10F, 0.1F);
        check(Math.abs(AttackIndicatorRenderer.resolveCooldownProgress(attackKeyframes, 12F) - 0.4F) < 0.001F, "Fallback attack cooldown reconstructs from swing start and 20/(4+mod)");

        attackKeyframes.hud.attackCooldown.insert(0F, 0.35F);
        check(Math.abs(AttackIndicatorRenderer.resolveCooldownProgress(attackKeyframes, 0F) - 0.35F) < 0.001F, "Keyframed hotbar_attack_cooldown takes priority");

        /* PovBlockOutlineRenderer conditions */
        PovClip outlineClip = new PovClip();

        check(Math.abs(PovBlockOutlineRenderer.REACH_DISTANCE - 5D) < 0.0001D, "Block outline raycast reach is 5.0D");
        check(Math.abs(PovBlockOutlineRenderer.OUTLINE_ALPHA - 0.4F) < 0.0001F, "Block outline alpha is 0.4F");
        check(PovBlockOutlineRenderer.shouldRenderForClip(outlineClip), "Block outline renders when headLook && blockOutline");
        outlineClip.blockOutline.set(false);
        check(!PovBlockOutlineRenderer.shouldRenderForClip(outlineClip), "Block outline suppressed when !blockOutline");
        outlineClip.blockOutline.set(true);
        outlineClip.headLook.set(false);
        check(!PovBlockOutlineRenderer.shouldRenderForClip(outlineClip), "Block outline suppressed when !headLook");
    }


    private static void testVitalsAndPovHudLogic()
    {
        /* 60-row health capacity and row spacing */
        check(VitalsRenderer.MAX_CONTAINER_HP == 1200, "Max health container is 1200 HP");
        check(VitalsRenderer.MAX_HEART_ROWS == 60, "Max heart rows is 60");
        check(VitalsRenderer.computeHealthSlots(1200) == 600, "1200 HP produces 600 heart slots");
        check(VitalsRenderer.computeHealthRows(600, 0) == 60, "600 heart slots produce 60 rows");
        check(VitalsRenderer.computeRowStep(1) == 10 && VitalsRenderer.computeRowStep(2) == 10, "1-2 heart rows use 10px step");
        check(VitalsRenderer.computeRowStep(3) == 9, "3 heart rows use 9px step");
        check(VitalsRenderer.computeRowStep(60) == 3, "60 heart rows clamp to 3px step");

        /* Pale blinking damage fill strictly requires showBlinkingPhase && currentHealth < previousHealth */
        check(VitalsRenderer.shouldDrawPaleDamageFill(true, 12, 20), "Pale damage fill draws when blinking and current < previous");
        check(!VitalsRenderer.shouldDrawPaleDamageFill(false, 12, 20), "Pale damage fill suppressed when !showBlinkingPhase");
        check(!VitalsRenderer.shouldDrawPaleDamageFill(true, 20, 20), "Pale damage fill suppressed when current == previous");
        check(!VitalsRenderer.shouldDrawPaleDamageFill(true, 20, 14), "Pale damage fill suppressed when current > previous (healing)");

        /* 3-tick blink phase */
        check(!VitalsRenderer.isBlinkPhaseActive(false, 0), "Blink inactive when heartFlash false");
        check(VitalsRenderer.isBlinkPhaseActive(true, 0) && VitalsRenderer.isBlinkPhaseActive(true, 2), "Blink active for ticks 0..2");
        check(!VitalsRenderer.isBlinkPhaseActive(true, 3) && !VitalsRenderer.isBlinkPhaseActive(true, 5), "Blink off for ticks 3..5");
        check(VitalsRenderer.isBlinkPhaseActive(true, 6), "Blink resumes at tick 6");

        RecordedHudData hud = new RecordedHudData();

        hud.heartFlash.insert(0F, false);
        hud.heartFlash.insert(10F, true);
        hud.heartFlash.insert(30F, false);
        check(VitalsRenderer.resolveHeartFlashPhase(hud.heartFlash, 10), "Flash starts on at tick 10");
        check(VitalsRenderer.resolveHeartFlashPhase(hud.heartFlash, 12), "Flash still on at tick 12");
        check(!VitalsRenderer.resolveHeartFlashPhase(hud.heartFlash, 13), "Flash off at tick 13 (3-tick phase)");
        check(VitalsRenderer.resolveHeartFlashPhase(hud.heartFlash, 16), "Flash on again at tick 16");
        check(!VitalsRenderer.resolveHeartFlashPhase(hud.heartFlash, 30), "Flash ends at tick 30");

        /* previousHealth fallback scans [tick-20, tick-1] max of health */
        hud.health.insert(0F, 20);
        hud.health.insert(15F, 12);
        check(VitalsRenderer.resolvePreviousHealth(hud, 20F, 12, 20) == 20, "previousHealth fallback scans [tick-20, tick-1] max of health");

        /* Regen wave & low-HP jitter */
        check(VitalsRenderer.computeRegenIndex(false, 20, 20, 5) == -1, "Regen disabled returns -1");
        check(VitalsRenderer.computeRegenIndex(true, 20, 20, 27) == 2, "Regen index wraps modulo ceil(maxHealth + 5)");
        check(VitalsRenderer.isLowHealthJitter(4, 0) && !VitalsRenderer.isLowHealthJitter(5, 0), "Low HP jitter triggers at <= 4");

        /* Absorption rise-trend blinking */
        hud.absorption.insert(0F, 0);
        hud.absorption.insert(40F, 4);
        check(VitalsRenderer.isAbsorptionBlinking(hud, 41, false), "Absorption blinks during 10-tick rise window");
        check(!VitalsRenderer.isAbsorptionBlinking(hud, 43, false), "Absorption blink toggles off at age 3");
        check(!VitalsRenderer.isAbsorptionBlinking(hud, 51, false), "Absorption rise blink stops after 10 ticks");
        hud.absorptionFlash.insert(55F, true);
        check(VitalsRenderer.isAbsorptionBlinking(hud, 55, false), "absorptionFlash flag forces absorption blink");

        /* Mount hearts, food shake, air, XP */
        check(VitalsRenderer.computeMountSlots(60) == 30 && VitalsRenderer.computeMountSlots(100) == 30, "Mount slots cap at 30 (60 HP)");
        check(VitalsRenderer.resolveEffectiveMountHealth(16, 0) == 0, "Mount health forced 0 when container <= 0");
        check(VitalsRenderer.shouldShakeFood(6, 0) && !VitalsRenderer.shouldShakeFood(7, 0), "Hunger shake triggers at <= 6");
        check(!VitalsRenderer.shouldRenderAir(300) && VitalsRenderer.shouldRenderAir(299), "Air renders only when < 300");
        check(VitalsRenderer.HUD_GREEN == 8453920, "HUD_GREEN equals 8453920 (0x80FF20)");
        check(VitalsRenderer.computeExpFillWidth(1D) == 182 && VitalsRenderer.computeExpFillWidth(0.5D) == 91, "XP fill bar scales across 182px");
        check(!VitalsRenderer.shouldRenderExpLevel(0) && VitalsRenderer.shouldRenderExpLevel(1), "XP level renders when > 0");

        /* PovHudRenderer offhand & defaults */
        RecordedHudData defaults = new RecordedHudData();

        check(PovHudRenderer.resolveHudVisible(defaults, 0F), "hotbar_visible defaults to true");
        check(PovHudRenderer.resolveStatusBarsVisible(defaults, 0F), "hotbar_status_bars_visible defaults to true");
        check(PovHudRenderer.resolveCrosshairVisible(defaults, 0F), "hotbar_crosshair defaults to true");
        check(!PovHudRenderer.shouldShowOffhandSlot(true) && PovHudRenderer.shouldShowOffhandSlot(false), "Offhand slot renders only when non-empty");
        check(PovHudRenderer.computeSelectionX(0) == -1 && PovHudRenderer.computeSelectionX(8) == 159, "Selection highlight x = slot * 20 - 1");
    }


    private static void testHudEditorFactoriesAndEffectSuppression()
    {
        /* HudEditorSection structure */
        check(HudEditorSection.isHiddenChannel("hotbar_attack_cooldown"), "HudEditorSection hides hotbar_attack_cooldown");
        check(!HudEditorSection.isHiddenChannel("hotbar_health"), "HudEditorSection keeps hotbar_health");

        CharacterKeyframes hudKeyframes = new CharacterKeyframes("hud_editor_test");
        List<UIKeyframeSheet> hudSheets = HudEditorSection.buildHudSheets(hudKeyframes);
        UIKeyframeSheet layoutSheet = null;
        boolean hasAttackCooldown = false;
        boolean hasHealth = false;

        for (UIKeyframeSheet sheet : hudSheets)
        {
            if ("hotbar_layout".equals(sheet.id))
            {
                layoutSheet = sheet;
            }

            if ("hotbar_attack_cooldown".equals(sheet.id))
            {
                hasAttackCooldown = true;
            }

            if ("hotbar_health".equals(sheet.id))
            {
                hasHealth = true;
            }
        }

        check(layoutSheet != null && layoutSheet.children.size() == 4, "Layout sheet parents slots/hearts/food/exp");
        check(!hasAttackCooldown, "hotbar_attack_cooldown excluded from HudEditorSection sheets");
        check(hasHealth, "hotbar_health included in HudEditorSection sheets");

        /* Item, integer, and constrained numeric factories */
        check(UIHotbarItemKeyframeFactory.MIN_COUNT == 1 && UIHotbarItemKeyframeFactory.MAX_COUNT == 64, "Item factory count range is 1..64");
        check(UIHotbarItemKeyframeFactory.shouldHideCount("suffocation_block"), "suffocation_block hides count trackpad");
        check(UIHotbarItemKeyframeFactory.shouldHideCount("portal_block"), "*_block hides count trackpad");
        check(!UIHotbarItemKeyframeFactory.shouldHideCount("item_slot_0"), "item_slot_0 keeps count trackpad");

        int[] slotBounds = UIHotbarIntegerKeyframeFactory.getBounds("selected_slot");
        int[] healthBounds = UIHotbarIntegerKeyframeFactory.getBounds("hotbar_health");
        int[] heartTypeBounds = UIHotbarIntegerKeyframeFactory.getBounds("hotbar_heart_type");
        int[] mountBounds = UIHotbarIntegerKeyframeFactory.getBounds("hotbar_mount_health_container");
        int[] airBounds = UIHotbarIntegerKeyframeFactory.getBounds("hotbar_air");
        int[] expLevelBounds = UIHotbarIntegerKeyframeFactory.getBounds("hotbar_experience_level");

        check(slotBounds != null && slotBounds[0] == 0 && slotBounds[1] == 8, "selected_slot constrained [0, 8]");
        check(healthBounds != null && healthBounds[0] == 0 && healthBounds[1] == 1200, "hotbar_health constrained [0, 1200]");
        check(heartTypeBounds != null && heartTypeBounds[0] == 0 && heartTypeBounds[1] == 4, "hotbar_heart_type constrained [0, 4]");
        check(mountBounds != null && mountBounds[0] == 0 && mountBounds[1] == 60, "hotbar_mount_health_container constrained [0, 60]");
        check(airBounds != null && airBounds[0] == 0 && airBounds[1] == 300, "hotbar_air constrained [0, 300]");
        check(expLevelBounds != null && expLevelBounds[0] == 0 && expLevelBounds[1] == 9999, "hotbar_experience_level constrained [0, 9999]");

        double[] expBounds = UIConstrainedNumericKeyframeFactory.getBounds("hotbar_experience");
        double[] equipBounds = UIConstrainedNumericKeyframeFactory.getBounds("pov_hand_main_equip");

        check(expBounds != null && expBounds[0] == 0D && expBounds[1] == 1D, "hotbar_experience constrained [0, 1]");
        check(equipBounds != null && equipBounds[0] == 0D && equipBounds[1] == 1D, "pov_hand_main_equip constrained [0, 1]");

        /* PovEffectSuppression */
        check(PovEffectSuppression.shouldSuppressEffects(false, true, false, false), "Suppresses vanilla effects during POV playback");
        check(!PovEffectSuppression.shouldSuppressEffects(true, true, false, false), "Does NOT suppress vanilla effects while recording");
        check(PovEffectSuppression.shouldSuppressEffects(false, false, true, false), "Suppresses vanilla effects during PlayCameraController");
        check(PovEffectSuppression.shouldSuppressEffects(false, false, false, true), "Suppresses vanilla effects in POV editor mode");
        check(PovEffectSuppression.shouldSuppressHud(false, true, false), "Suppresses vanilla HUD during POV playback");
        check(!PovEffectSuppression.shouldSuppressHud(true, true, false), "Does NOT suppress vanilla HUD while recording");
    }


    private static void testPovActionClipsSerializationAndRangeTrimming()
    {
        PovActionTimelineFactory.setup();

        RecordedPovActions actions = new RecordedPovActions();

        check(RecordedPovActions.LAYER_COUNT == 21, "RecordedPovActions seeds layers 0..20");
        check(RecordedPovActions.LAYER_GUI == 0 && RecordedPovActions.LAYER_MENU == 1 && RecordedPovActions.LAYER_CAMERA_SHAKE == 2, "Layers 0..2 match gui/menu/camera_shake");
        check(RecordedPovActions.LAYER_CHAT == 3 && RecordedPovActions.LAYER_STATUS_EFFECTS == 4 && RecordedPovActions.LAYER_SCREEN_EFFECT == 5, "Layers 3..5 match chat/status_effects/screen_effect");
        check(RecordedPovActions.LAYER_PARTICLE_EFFECT == 6 && RecordedPovActions.LAYER_TOAST_MIN == 7 && RecordedPovActions.LAYER_TOAST_MAX == 11, "Layers 6..11 match particle/toasts");
        check(RecordedPovActions.LAYER_BOSS_BAR_MIN == 12 && RecordedPovActions.LAYER_BOSS_BAR_MAX == 20, "Layers 12..20 match boss_bars");

        /* ToastPresets: 43 presets */
        check(ToastPresets.getAll().size() == 43, "ToastPresets contains 43 presets");

        /* ScreenEffect: all 13 effects and layer ordering 10..100 */
        check(ScreenEffectPovActionClip.ALL_EFFECTS.size() == 13, "ScreenEffect supports 13 effects");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_SUFFOCATION) == 10, "suffocation layer is 10");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_UNDERWATER) == 15, "underwater layer is 15");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_PUMPKIN) == 20, "pumpkin layer is 20");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_SPYGLASS) == 25, "spyglass layer is 25");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_FROST) == 30, "frost layer is 30");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_PORTAL) == 40, "portal layer is 40");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_FIRE) == 50, "fire layer is 50");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_VIGNETTE) == 60, "vignette layer is 60");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_TOTEM) == 80, "totem layer is 80");
        check(ScreenEffectPovActionClip.getEffectLayer(ScreenEffectPovActionClip.EFFECT_NAUSEA) == 100, "nausea layer is 100");

        for (String effectId : ScreenEffectPovActionClip.ALL_EFFECTS)
        {
            int effectLayer = ScreenEffectPovActionClip.getEffectLayer(effectId);

            check(effectLayer >= 10 && effectLayer <= 100, "ScreenEffect layer in 10..100 for " + effectId);
        }

        /* Build and serialize all 9 non-GUI PovActionClips */
        ChatPovActionClip chat = new ChatPovActionClip();

        chat.tick.set(0);
        chat.duration.set(40);
        PovActionClip.constant(chat.chatBarVisible, 0F, true);
        PovActionClip.constant(chat.chatText, 5F, "/say hi");
        PovActionClip.constant(chat.executedText, 10F, ChatPovActionClip.withHideHudPrefix("Hello", true));
        PovActionClip.constant(chat.showRecommendations, 0F, true);

        BossBarPovActionClip bossBar = new BossBarPovActionClip();

        bossBar.tick.set(10);
        bossBar.duration.set(80);
        bossBar.applyStatePreset("wither");
        PovActionClip.linear(bossBar.percent, 0F, 1F);
        PovActionClip.linear(bossBar.percent, 40F, 0.25F);

        ToastPovActionClip toast = new ToastPovActionClip();

        toast.tick.set(5);
        toast.duration.set(60);
        ToastPresets.apply(toast, ToastPresets.getAll().get(0).id());

        StatusEffectsPovActionClip statusEffects = new StatusEffectsPovActionClip();

        statusEffects.tick.set(0);
        statusEffects.duration.set(100);
        statusEffects.setEffectsAt(0F, List.of(new StatusEffectEntry("minecraft:speed", 1, 240, false, true, true)));

        ScreenEffectPovActionClip screenEffect = new ScreenEffectPovActionClip();

        screenEffect.tick.set(15);
        screenEffect.duration.set(50);
        screenEffect.effectType.set(ScreenEffectPovActionClip.EFFECT_DARKNESS);
        PovActionClip.linear(screenEffect.intensity, 0F, 0.8F);
        PovActionClip.linear(screenEffect.pulse, 0F, 0.5F);

        ViewParticlePovActionClip viewParticle = new ViewParticlePovActionClip();

        viewParticle.tick.set(20);
        viewParticle.duration.set(20);
        viewParticle.particleType.set("minecraft:heart");
        PovActionClip.constant(viewParticle.count, 0F, 4);

        ParticleEffectPovActionClip particleEffect = new ParticleEffectPovActionClip();

        particleEffect.tick.set(25);
        particleEffect.duration.set(30);
        particleEffect.particleType.set("minecraft:crit");
        PovActionClip.constant(particleEffect.active, 0F, true);

        MenuPovActionClip menu = new MenuPovActionClip();

        menu.tick.set(30);
        menu.duration.set(40);
        menu.menuType.set(MenuPovActionClip.MENU_SLEEP);
        PovActionClip.constant(menu.leaveBed, 0F, false);
        PovActionClip.linear(menu.sleepProgress, 0F, 0.75F);

        CameraShakePovActionClip shake = new CameraShakePovActionClip();

        shake.tick.set(40);
        shake.duration.set(12);
        PovActionClip.constant(shake.active, 0F, true);
        PovActionClip.constant(shake.hurtTime, 0F, 10);
        PovActionClip.constant(shake.maxHurtTime, 0F, 10);
        PovActionClip.constant(shake.damageTiltYaw, 0F, 45F);

        actions.addClip(chat);
        actions.addClip(bossBar);
        actions.addClip(toast);
        actions.addClip(statusEffects);
        actions.addClip(screenEffect);
        actions.addClip(viewParticle);
        actions.addClip(particleEffect);
        actions.addClip(menu);
        actions.addClip(shake);

        BaseType serialized = actions.toData();
        RecordedPovActions restored = new RecordedPovActions();

        restored.fromData(serialized);
        check(restored.get().size() == 9, "All 9 non-GUI PovActionClips round-trip through RecordedPovActions");
        check(restored.get(0) instanceof ChatPovActionClip, "Restored clip 0 is ChatPovActionClip");
        check(restored.get(1) instanceof BossBarPovActionClip, "Restored clip 1 is BossBarPovActionClip");
        check(restored.get(2) instanceof ToastPovActionClip, "Restored clip 2 is ToastPovActionClip");
        check(restored.get(3) instanceof StatusEffectsPovActionClip, "Restored clip 3 is StatusEffectsPovActionClip");
        check(restored.get(4) instanceof ScreenEffectPovActionClip, "Restored clip 4 is ScreenEffectPovActionClip");
        check(restored.get(5) instanceof ViewParticlePovActionClip, "Restored clip 5 is ViewParticlePovActionClip");
        check(restored.get(6) instanceof ParticleEffectPovActionClip, "Restored clip 6 is ParticleEffectPovActionClip");
        check(restored.get(7) instanceof MenuPovActionClip, "Restored clip 7 is MenuPovActionClip");
        check(restored.get(8) instanceof CameraShakePovActionClip, "Restored clip 8 is CameraShakePovActionClip");

        StatusEffectsPovActionClip restoredEffects = (StatusEffectsPovActionClip) restored.get(3);

        check(restoredEffects.getEffectsAt(0F).size() == 1 && "minecraft:speed".equals(restoredEffects.getEffectsAt(0F).get(0).effectId), "StatusEffectEntry round-trips");

        /* trimForRecordingRange splitting straddling clips cleanly */
        RecordedPovActions rangeActions = new RecordedPovActions();
        BossBarPovActionClip straddleBoth = new BossBarPovActionClip();

        straddleBoth.tick.set(10);
        straddleBoth.duration.set(90); /* [10, 100) */
        PovActionClip.linear(straddleBoth.percent, 0F, 0F);
        PovActionClip.linear(straddleBoth.percent, 90F, 0.9F);
        rangeActions.addClip(straddleBoth);

        BossBarPovActionClip insideOnly = new BossBarPovActionClip();

        insideOnly.layer.set(13);
        insideOnly.tick.set(40);
        insideOnly.duration.set(20); /* [40, 60) */
        rangeActions.addClip(insideOnly);

        BossBarPovActionClip beforeOnly = new BossBarPovActionClip();

        beforeOnly.layer.set(14);
        beforeOnly.tick.set(0);
        beforeOnly.duration.set(20); /* [0, 20) */
        rangeActions.addClip(beforeOnly);

        rangeActions.trimForRecordingRange(30, 70);

        check(rangeActions.get().size() == 3, "Straddling clip splits into left/right while inside clip is removed and outside clip remains");
        check(rangeActions.get(0).tick.get() == 10 && rangeActions.get(0).duration.get() == 20, "Left straddle trimmed to [10, 30)");
        check(rangeActions.get(1).tick.get() == 0 && rangeActions.get(1).duration.get() == 20, "Clip outside recording range remains untouched");
        check(rangeActions.get(2).tick.get() == 70 && rangeActions.get(2).duration.get() == 30, "Right straddle starts at 70 with duration 30 [70, 100)");
        check(Math.abs(((BossBarPovActionClip) rangeActions.get(2)).percent.interpolate(0F) - 0.6F) < 0.01F, "Right straddle preserves interpolated keyframe value at split tick");

        /* UIFormattedTextarea luminance-weighted snapColorCode & Chat HIDE_HUD prefix */
        check(UIFormattedTextarea.snapColorCode(0xFF5555) == 'c', "Light red snaps to §c");
        check(UIFormattedTextarea.snapColorCode(0xAA0000) == '4', "Dark red snaps to §4");
        check(UIFormattedTextarea.snapColorCode(0x55FF55) == 'a', "Bright green snaps to §a");
        check(UIFormattedTextarea.snapColorCode(0x0000AA) == '1', "Dark blue snaps to §1");
        check(UIFormattedTextarea.snapColorCode(0xFFFFFF) == 'f', "White snaps to §f");
        check(UIFormattedTextarea.snapColorCode(0x000000) == '0', "Black snaps to §0");
        check(ChatPovActionClip.isHiddenFromHud(ChatPovActionClip.withHideHudPrefix("secret", true)), "HIDE_HUD prefix applied");
        check("secret".equals(ChatPovActionClip.stripHideHudPrefix(ChatPovActionClip.withHideHudPrefix("secret", true))), "HIDE_HUD prefix stripped cleanly");

        /* MenuPovActionClip blocksCrosshair */
        MenuPovActionClip sleepUnblocked = new MenuPovActionClip();

        sleepUnblocked.menuType.set(MenuPovActionClip.MENU_SLEEP);
        PovActionClip.constant(sleepUnblocked.leaveBed, 0F, false);
        check(!sleepUnblocked.blocksCrosshair(0F), "Sleep menu with leave_bed == false unblocks crosshair");
        check(!sleepUnblocked.isCursorVisible(0F), "Sleep menu with leave_bed == false hides cursor");
    }


    private static void testOverlayRenderersCursorAndShakeMath()
    {
        /* PovCursorRenderer pixel crop */
        float[] cropRegion = PovCursorRenderer.computeCropRegion(32, 32, new Vector4f(2F, 4F, 6F, 1F));

        check(cropRegion[0] == 2F && cropRegion[1] == 4F && cropRegion[2] == 26F && cropRegion[3] == 32F, "Cursor crop normalizes bottom sentinel 1F to 0F and computes pixel bounds");

        /* ChatHistoryRenderer cross-replay aggregation, HIDE_HUD filter, 200t display + 20t fade */
        check(Math.abs(ChatHistoryRenderer.computeHudAlpha(0F, false) - 1F) < 0.001F, "Chat alpha is 1F at emit tick");
        check(Math.abs(ChatHistoryRenderer.computeHudAlpha(199F, false) - 1F) < 0.001F, "Chat alpha stays 1F through 200t");
        check(Math.abs(ChatHistoryRenderer.computeHudAlpha(210F, false) - 0.5F) < 0.001F, "Chat alpha fades to 0.5F halfway through 20t tail");
        check(Math.abs(ChatHistoryRenderer.computeHudAlpha(220F, false) - 0F) < 0.001F, "Chat alpha reaches 0F after 220t");
        check(Math.abs(ChatHistoryRenderer.computeHudAlpha(500F, true) - 1F) < 0.001F, "Chat alpha stays 1F whenever chat bar is open");

        RecordedPovActions actionsA = new RecordedPovActions();
        RecordedPovActions actionsB = new RecordedPovActions();
        ChatPovActionClip chatA = new ChatPovActionClip();
        ChatPovActionClip chatB = new ChatPovActionClip();

        PovActionClip.constant(chatA.executedText, 10F, "Hello from A");
        PovActionClip.constant(chatB.executedText, 5F, "Hello from B");
        PovActionClip.constant(chatB.executedText, 15F, ChatPovActionClip.withHideHudPrefix("Hidden from HUD", true));

        actionsA.addClip(chatA);
        actionsB.addClip(chatB);

        List<ChatHistoryRenderer.ChatEntry> chatEntries = ChatHistoryRenderer.collectEntriesFromTimelines(List.of(actionsA, actionsB), 20F);

        check(chatEntries.size() == 2, "Cross-replay chat aggregates visible messages and filters HIDE_HUD");
        check("Hello from B".equals(chatEntries.get(0).text()) && "Hello from A".equals(chatEntries.get(1).text()), "Cross-replay chat sorts by emit tick");
        check("Hi Alice".equals(ChatMorphHelper.substituteSelfTarget("Hi @s", "Alice")), "ChatMorphHelper substitutes @s");

        /* BossBar stacking y = 12 + slot * 19 */
        check(BossBarActionRenderer.computeSlotY(0, 0) == 12 && BossBarActionRenderer.computeSlotY(0, 8) == 164, "BossBar slots stack at y = 12 + slot * 19");

        /* Toast quadratic slide duration & offset */
        check(ToastActionRenderer.computeSlideDuration(20) == 4, "Toast slide clamps minimum to 4 ticks");
        check(ToastActionRenderer.computeSlideDuration(60) == 9, "Toast slide uses round(dur * 0.15F) inside [4, 15]");
        check(ToastActionRenderer.computeSlideDuration(200) == 15, "Toast slide clamps maximum to 15 ticks");
        check(Math.abs(ToastActionRenderer.computeSlideOffsetX(0F, 60) - 160F) < 0.01F, "Toast starts off-screen at 160px");
        check(Math.abs(ToastActionRenderer.computeSlideOffsetX(9F, 60) - 0F) < 0.01F, "Toast finishes slide-in at 0px");

        /* StatusEffects blinking */
        check(Math.abs(StatusEffectsActionRenderer.computeIconAlpha(300) - 1F) < 0.001F, "StatusEffect stays opaque above 200t");
        check(StatusEffectsActionRenderer.computeIconAlpha(40) < 1F, "StatusEffect blinks in final 200t");

        /* Particle 4.5-block suppression */
        check(ParticleActionRenderer.isWithinSuppressionRadius(4D, 0D, 0D, 0D, 0D, 0D), "Particle at 4.0 blocks suppressed");
        check(!ParticleActionRenderer.isWithinSuppressionRadius(4.6D, 0D, 0D, 0D, 0D, 0D), "Particle at 4.6 blocks not suppressed");

        /* CameraShakeApplier symmetric tilt & frozenDelta */
        MatrixStack shakePausedA = new MatrixStack();
        MatrixStack shakePausedB = new MatrixStack();

        CameraShakeApplier.applyHurtTilt(shakePausedA, 5, 10, 30F, 0, 1F, 0F, 1F);
        CameraShakeApplier.applyHurtTilt(shakePausedB, 5, 10, 30F, 0, 1F, 0F, 1F);
        check(shakePausedA.peek().getPositionMatrix().equals(shakePausedB.peek().getPositionMatrix()), "CameraShakeApplier is deterministic for frozenDelta = 0F");

        MatrixStack shakeZero = new MatrixStack();

        CameraShakeApplier.applyHurtTilt(shakeZero, 5, 10, 30F, 0, 0F, 0F, 1F);
        check(!shakePausedA.peek().getPositionMatrix().equals(shakeZero.peek().getPositionMatrix()), "CameraShakeApplier mutates matrix when active");

        /* Spyglass zoom & Nausea projection wobble */
        PovSpyglassZoomHelper.update(1F, 0F);
        check(Math.abs(PovSpyglassZoomHelper.applyFovZoom(70D) - 7D) < 0.001D, "Full spyglass zoom scales FOV to 0.1x");
        PovSpyglassZoomHelper.reset();

        Matrix4f proj = new Matrix4f().identity();

        PovNauseaApplier.update(1F, 10F);
        PovNauseaApplier.applyProjectionWobble(proj);
        check(!proj.equals(new Matrix4f().identity()), "PovNauseaApplier applies wobble transform to projection matrix");
        PovNauseaApplier.reset();
    }


    private static void testGuiSchemasChannelsNormalizerAndClip()
    {
        PovActionTimelineFactory.setup();

        /* All 29 GUI IDs resolve schemas cleanly */
        List<String> expectedIds = List.of(
            "inventory", "creative_inventory", "crafting_table", "anvil", "smithing_table",
            "grindstone", "stonecutter", "cartography_table", "loom", "furnace",
            "blast_furnace", "smoker", "brewing_stand", "chest", "barrel",
            "ender_chest", "shulker_box", "large_chest", "hopper", "dispenser",
            "dropper", "crafter", "enchanting_table", "villager", "horse",
            "donkey", "beacon", "book", "gamemode_switcher"
        );

        check(GuiSlotSchema.ALL_GUI_IDS.size() == 30, "GuiSlotSchema defines all 30 GUI IDs");

        for (String id : expectedIds)
        {
            GuiSlotSchema schema = GuiSlotSchema.get(id);

            check(schema != null && id.equals(schema.guiId()), "GuiSlotSchema resolves " + id);
        }

        /* Crafter 3x3 crafting grid + output */
        GuiSlotSchema crafter = GuiSlotSchema.get(GuiSlotSchema.GUI_CRAFTER);

        check(crafter.craftingGridSize() == 3, "Crafter has 3x3 crafting grid");
        check(crafter.craftingSlots().size() == 10, "Crafter has 9 grid slots + 1 output slot");

        /* Donkey covers Donkey & Mule (saddle + armor + 15 chest slots) */
        GuiSlotSchema donkey = GuiSlotSchema.get(GuiSlotSchema.GUI_DONKEY);

        check(donkey.containerSlots().size() == 17, "Donkey schema has saddle, armor, and 15 chest slots");

        /* Exact player inventory offsets */
        GuiSlotSchema inv = GuiSlotSchema.get(GuiSlotSchema.GUI_INVENTORY);
        GuiSlotSchema villager = GuiSlotSchema.get(GuiSlotSchema.GUI_VILLAGER);
        GuiSlotSchema beacon = GuiSlotSchema.get(GuiSlotSchema.GUI_BEACON);
        GuiSlotSchema largeChest = GuiSlotSchema.get(GuiSlotSchema.GUI_LARGE_CHEST);
        GuiSlotSchema chest = GuiSlotSchema.get(GuiSlotSchema.GUI_CHEST);
        GuiSlotSchema barrel = GuiSlotSchema.get(GuiSlotSchema.GUI_BARREL);
        GuiSlotSchema enderChest = GuiSlotSchema.get(GuiSlotSchema.GUI_ENDER_CHEST);
        GuiSlotSchema hopper = GuiSlotSchema.get(GuiSlotSchema.GUI_HOPPER);
        GuiSlotSchema creative = GuiSlotSchema.get(GuiSlotSchema.GUI_CREATIVE_INVENTORY);
        GuiSlotSchema book = GuiSlotSchema.get(GuiSlotSchema.GUI_BOOK);
        GuiSlotSchema sign = GuiSlotSchema.get(GuiSlotSchema.GUI_SIGN);
        GuiSlotSchema switcher = GuiSlotSchema.get(GuiSlotSchema.GUI_GAMEMODE_SWITCHER);

        check(inv.playerInvX() == 8 && inv.playerInvY() == 84 && inv.hotbarY() == 142, "Default player inventory offset is (8, 84)");
        check(villager.playerInvX() == 108 && villager.playerInvY() == 84, "Villager player inventory offset is (108, 84)");
        check(beacon.playerInvX() == 36 && beacon.playerInvY() == 137, "Beacon player inventory offset is (36, 137)");
        check(largeChest.playerInvX() == 8 && largeChest.playerInvY() == 139, "Large chest player inventory offset is (8, 139)");
        check(chest.playerInvX() == 8 && chest.playerInvY() == 85, "Chest player inventory offset is (8, 85)");
        check(barrel.playerInvX() == 8 && barrel.playerInvY() == 85, "Barrel player inventory offset is (8, 85)");
        check(enderChest.playerInvX() == 8 && enderChest.playerInvY() == 85, "Ender chest player inventory offset is (8, 85)");
        check(hopper.playerInvX() == 8 && hopper.playerInvY() == 51, "Hopper player inventory offset is (8, 51)");
        check(creative.playerInvX() == 9 && creative.playerInvY() == 54 && creative.hotbarY() == 112, "Creative inventory offset is (9, 54) + hotbarY 112");
        check(!book.hasPlayerInventory() && !sign.hasPlayerInventory() && !switcher.hasPlayerInventory(), "Book, sign, and gamemode_switcher have no player inventory");

        /* Namespaced per-guiId channel isolation & round-trip */
        GuiPovActionClip clip = new GuiPovActionClip();

        clip.tick.set(0);
        clip.duration.set(80);
        clip.guiId.set(GuiSlotSchema.GUI_CHEST);
        PovActionClip.linear(clip.slotChannels.getStringChannel(GuiSlotSchema.GUI_CHEST, GuiSlotChannels.GUI_SLOTS), 0F, "{0:{id:\"minecraft:diamond\",count:3}}");
        PovActionClip.linear(clip.slotChannels.getStringChannel(GuiSlotSchema.GUI_FURNACE, GuiSlotChannels.GUI_SLOTS), 0F, "{0:{id:\"minecraft:coal\",count:8}}");
        PovActionClip.linear(clip.slotChannels.getStringChannel(GuiSlotSchema.GUI_ANVIL, GuiSlotChannels.ANVIL_NAME), 0F, "Excalibur");
        PovActionClip.linear(clip.slotChannels.getFloatChannel(GuiSlotSchema.GUI_FURNACE, GuiSlotChannels.BURN_PROGRESS), 0F, 1.5F);
        PovActionClip.linear(clip.guiOpacity, 0F, 2F);
        PovActionClip.linear(clip.bgOpacity, 0F, -0.5F);
        PovActionClip.linear(clip.cursorVisible, 0F, true);
        PovActionClip.linear(clip.mouseButtons, 0F, 1);
        PovActionClip.linear(clip.guiDragSlots, 0F, "0|64|minecraft:stone|0,1");

        GuiClipNormalizer.normalize(clip);

        check(Math.abs(clip.guiOpacity.get(0).getValue() - 1F) < 0.0001F, "GuiClipNormalizer clamps gui_opacity upper bound to 1F");
        check(Math.abs(clip.bgOpacity.get(0).getValue() - 0F) < 0.0001F, "GuiClipNormalizer clamps bg_opacity lower bound to 0F");
        check(Math.abs(clip.slotChannels.getFloatChannel(GuiSlotSchema.GUI_FURNACE, GuiSlotChannels.BURN_PROGRESS).get(0).getValue() - 1F) < 0.0001F, "GuiClipNormalizer clamps burn_progress to [0, 1]");
        check(clip.cursorVisible.get(0).getInterpolation().getInterp() == Interpolations.CONST, "GuiClipNormalizer sets boolean channel to CONST");
        check(clip.mouseButtons.get(0).getInterpolation().getInterp() == Interpolations.CONST, "GuiClipNormalizer sets integer channel to CONST");
        check(clip.guiDragSlots.get(0).getInterpolation().getInterp() == Interpolations.CONST, "GuiClipNormalizer sets string channel to CONST");
        check(GuiClipNormalizer.isDiscreteChannel(clip.cursorItem), "GuiClipNormalizer treats cursor_item as discrete CONST channel");
        check(clip.slotChannels.getStringChannel(GuiSlotSchema.GUI_CHEST, GuiSlotChannels.GUI_SLOTS).get(0).getInterpolation().getInterp() == Interpolations.CONST, "GuiClipNormalizer sets namespaced string channel to CONST");

        RecordedPovActions actions = new RecordedPovActions();

        actions.addClip(clip);

        BaseType saved = actions.toData();
        RecordedPovActions restoredActions = new RecordedPovActions();

        restoredActions.fromData(saved);
        check(restoredActions.get().size() == 1 && restoredActions.get(0) instanceof GuiPovActionClip, "GuiPovActionClip registered under bbs:gui and round-trips");

        GuiPovActionClip restored = (GuiPovActionClip) restoredActions.get(0);

        check(restored.getDefaultLayer() == RecordedPovActions.LAYER_GUI, "GuiPovActionClip default layer is LAYER_GUI (0)");
        check("{0:{id:\"minecraft:diamond\",count:3}}".equals(restored.slotChannels.getStringChannel(GuiSlotSchema.GUI_CHEST, GuiSlotChannels.GUI_SLOTS).interpolate(0F)), "Chest slots round-trip and stay isolated");
        check("{0:{id:\"minecraft:coal\",count:8}}".equals(restored.slotChannels.getStringChannel(GuiSlotSchema.GUI_FURNACE, GuiSlotChannels.GUI_SLOTS).interpolate(0F)), "Furnace slots round-trip and stay isolated");
        check("Excalibur".equals(restored.slotChannels.getStringChannel(GuiSlotSchema.GUI_ANVIL, GuiSlotChannels.ANVIL_NAME).interpolate(0F)), "Anvil name round-trips and stays isolated");
        check(restored.slotChannels.getExisting(GuiSlotSchema.GUI_BARREL, GuiSlotChannels.GUI_SLOTS) == null, "Unwritten barrel namespace remains empty");

        GuiPovActionClip switcherClip = new GuiPovActionClip();

        switcherClip.guiId.set(GuiSlotSchema.GUI_GAMEMODE_SWITCHER);
        check(Math.abs(switcherClip.resolveBgOpacity(0F) - 0F) < 0.0001F, "gamemode_switcher defaults bg_opacity to 0F");

        /* Task 3: GuiTypeEntry, Recipe Book shift, Drag Preview, Book PAGE_SEP, GuiActionRenderer */
        check(GuiTypeEntry.all().size() == 29, "GuiTypeEntry registers all 29 GUI entries");
        check(GuiTypeEntry.INVENTORY_TEXTURE.equals(GuiTypeEntry.get(GuiSlotSchema.GUI_CRAFTER).texture()), "Crafter falls back to inventory texture");
        check(GuiRecipeBook.RECIPE_OPEN_SHIFT == 77, "Recipe book shift is 77px");

        int[] invClosed = GuiStandardLayoutRenderer.computeGuiOrigin(inv, 0, 0, 800, 450, false);
        int[] invOpen = GuiStandardLayoutRenderer.computeGuiOrigin(inv, 0, 0, 800, 450, true);
        int[] chestOpen = GuiStandardLayoutRenderer.computeGuiOrigin(chest, 0, 0, 800, 450, true);

        check(invOpen[0] - invClosed[0] == 77, "Open recipe book shifts inventory +77px");
        check(chestOpen[0] == GuiStandardLayoutRenderer.computeGuiOrigin(chest, 0, 0, 800, 450, false)[0], "Chest ignores recipe book shift");

        GuiSlotDragPreview.DragState drag = GuiSlotDragPreview.parse("0|64|minecraft:stone|slot_0,slot_1,slot_2,slot_3");

        check(drag != null && drag.button() == 0 && drag.originalCount() == 64 && drag.slotKeys().size() == 4, "GuiSlotDragPreview parses drag state");
        check(GuiSlotDragPreview.computePerSlotCount(0, 64, 4, 64) == 16, "Left drag distributes evenly (64 / 4 = 16)");
        check(GuiSlotDragPreview.computePerSlotCount(1, 64, 4, 64) == 1, "Right drag places 1 per slot");
        check("\u001e".equals(BookScreenRenderer.PAGE_SEP), "BookScreenRenderer uses \\u001e PAGE_SEP");

        RecordedPovActions guiActions = new RecordedPovActions();
        GuiPovActionClip lowGui = new GuiPovActionClip();
        GuiPovActionClip topGui = new GuiPovActionClip();

        lowGui.tick.set(0);
        lowGui.duration.set(50);
        lowGui.layer.set(0);
        lowGui.guiId.set(GuiSlotSchema.GUI_CHEST);
        topGui.tick.set(10);
        topGui.duration.set(20);
        topGui.layer.set(2);
        topGui.guiId.set(GuiSlotSchema.GUI_INVENTORY);
        guiActions.addClip(lowGui);
        guiActions.addClip(topGui);

        GuiPovActionClip activeAt15 = GuiActionRenderer.findActiveGui(guiActions, 15F);

        check(activeAt15 == topGui && GuiActionRenderer.isInventoryGui(activeAt15), "GuiActionRenderer picks highest-layer GUI and detects inventory sidebar mode");
        check(!GuiActionRenderer.isInventoryGui(lowGui), "Chest GUI does not trigger inventory sidebar mode");
    }


    private static void testRecordingRangeBoundariesAndSubRecorders()
    {
        /* ActiveRecordingRange slicing in KeyframeChannel.copyOver */
        KeyframeChannel<Double> existing = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
        KeyframeChannel<Double> recorded = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);

        existing.insert(0F, 1D);
        existing.insert(10F, 2D);
        existing.insert(20F, 3D);
        existing.insert(30F, 4D);
        existing.insert(40F, 5D);
        existing.insert(50F, 6D);
        existing.insert(60F, 7D);

        recorded.insert(10F, 99D);
        recorded.insert(20F, 200D);
        recorded.insert(35F, 350D);
        recorded.insert(40F, 400D);
        recorded.insert(50F, 999D);

        ActiveRecordingRange.set(20, 40);

        try
        {
            int[] range = ActiveRecordingRange.get();

            check(range != null && range[0] == 20 && range[1] == 40, "ActiveRecordingRange returns active [start, end]");
            existing.copyOver(recorded, 0);
        }
        finally
        {
            ActiveRecordingRange.clear();
        }

        check(ActiveRecordingRange.get() == null, "ActiveRecordingRange.clear() resets active range");
        check(Math.abs(existing.interpolate(0F) - 1D) < 0.001D, "Key before range (0) stays untouched");
        check(Math.abs(existing.interpolate(10F) - 2D) < 0.001D, "Key before range (10) stays untouched");
        check(Math.abs(existing.interpolate(20F) - 200D) < 0.001D, "Key at range start (20) replaced");
        check(Math.abs(existing.interpolate(35F) - 350D) < 0.001D, "Key inside range (35) inserted");
        check(Math.abs(existing.interpolate(40F) - 400D) < 0.001D, "Key at range end (40) replaced");
        check(Math.abs(existing.interpolate(50F) - 6D) < 0.001D, "Key after range (50) stays untouched");
        check(Math.abs(existing.interpolate(60F) - 7D) < 0.001D, "Key after range (60) stays untouched");

        /* Authored channel whitelist preservation on full non-outside re-record */
        CharacterKeyframes target = new CharacterKeyframes("target");
        CharacterKeyframes fresh = new CharacterKeyframes("fresh");
        Transform authoredTransform = new Transform();

        authoredTransform.translate.set(12F, 34F, 0F);
        target.hud.layout.insert(0F, authoredTransform);
        target.hud.visible.insert(0F, false);
        target.hand.visible.insert(0F, false);
        target.hud.health.insert(0F, 12);

        fresh.hud.layout.insert(0F, new Transform());
        fresh.hud.visible.insert(0F, true);
        fresh.hand.visible.insert(0F, true);
        fresh.hud.health.insert(10F, 18);

        for (KeyframeChannel<?> channel : target.getChannels())
        {
            if (RecordedHandData.isAuthoredChannel(channel.getId()))
            {
                continue;
            }

            if (fresh.get(channel.getId()) instanceof KeyframeChannel<?> src)
            {
                channel.copyOver(src, 0);
            }
        }

        check(Math.abs(target.hud.layout.interpolate(0F).translate.x - 12F) < 0.001F, "Authored hotbar_layout preserved");
        check(!target.hud.visible.interpolate(0F), "Authored hotbar_visible preserved");
        check(!target.hand.visible.interpolate(0F), "Authored pov_hand_visible preserved");
        check(target.hud.health.interpolate(10F) == 18, "Non-authored hotbar_health updated");

        /* HudRecorder deduplication + pre/post compressItemChannels boundary keyframes */
        CharacterKeyframes recFrames = new CharacterKeyframes("hud_bounds");
        HudRecorder hudRecorder = new HudRecorder();

        hudRecorder.recordVitalsAndExp(
            recFrames.hud, 20, 20, 20, 0, 0, 0,
            false, false, 0, 20, false, 0, 0, 300,
            0.25D, 5, 1.0F
        );
        hudRecorder.recordVitalsAndExp(
            recFrames.hud, 21, 14, 20, 0, 0, 0,
            false, false, 0, 20, false, 0, 0, 300,
            0.25001D, 5, 0.5F
        );
        hudRecorder.recordVitalsAndExp(
            recFrames.hud, 22, 14, 20, 0, 0, 0,
            false, false, 0, 20, false, 0, 0, 300,
            0.25001D, 5, 0.6F
        );

        check(recFrames.hud.experience.getKeyframes().size() == 1, "Experience delta <= 0.0001 is deduplicated");
        check(recFrames.hud.heartFlash.interpolate(21F), "Damage starts 20-tick heart flash");
        check(recFrames.hud.previousHealth.interpolate(21F) == 20, "recordedRenderHealth preserves pre-damage 20 HP");
        check(Math.abs(recFrames.hud.attackCooldown.interpolate(20F) - 1.0F) < 0.001F, "Attack cooldown holds 1.0F at tick 20 before drop at 21");

        /* Hotbar & inventory start/end boundary preservation across compressItemChannels() */
        recFrames.hud.inventorySlots.insert(20F, true);
        recFrames.selectedSlot.insert(20F, 3);
        recFrames.selectedSlot.insert(25F, 3);
        recFrames.hud.layout.insert(0F, authoredTransform);

        HudRecorder.addRecordingEndKeyframes(recFrames, 20, 40);
        int healthCount = recFrames.hud.health.getKeyframes().size();

        check(healthCount > 0 && Math.abs(recFrames.hud.health.get(healthCount - 1).getTick() - 40F) < 0.001F, "Pre-compression end hold added on HUD health");
        check(Math.abs(recFrames.hud.attackCooldown.interpolate(40F) - 1.0F) < 0.001F, "Pre-compression end hold resets attackCooldown to 1.0F");
        check(recFrames.hud.layout.getKeyframes().size() == 1 && recFrames.hud.layout.getKeyframes().get(0).getTick() == 0F, "Pre-compression end holds exclude authored layout/visible");

        recFrames.compressItemChannels();
        recFrames.selectedSlot.dropRepeats();
        HudRecorder.addNativeItemBoundaryKeyframes(recFrames, 20, 40);

        check(recFrames.selectedSlot.getKeyframes().size() >= 2, "Post-compression selectedSlot retains start & end boundary keys");
        check(Math.abs(recFrames.hud.inventorySlots.getKeyframes().get(recFrames.hud.inventorySlots.getKeyframes().size() - 1).getTick() - 40F) < 0.001F, "Post-compression inventorySlots holds until end tick 40");
        check(Math.abs(recFrames.selectedSlot.getKeyframes().get(recFrames.selectedSlot.getKeyframes().size() - 1).getTick() - 40F) < 0.001F, "Post-compression selectedSlot holds until end tick 40");

        /* HandRecorder swing split, consume swing suppression, spyglass 4-tick clamp */
        check(HandRecorder.isSwingRightArm(Arm.RIGHT, Hand.MAIN_HAND), "Right main arm + MAIN_HAND swings right arm");
        check(!HandRecorder.isSwingRightArm(Arm.RIGHT, Hand.OFF_HAND), "Right main arm + OFF_HAND swings left arm");
        check(!HandRecorder.isSwingRightArm(Arm.LEFT, Hand.MAIN_HAND), "Left main arm + MAIN_HAND swings left arm");
        check(HandRecorder.isSwingRightArm(Arm.LEFT, Hand.OFF_HAND), "Left main arm + OFF_HAND swings right arm");

        HandRecorder handRecorder = new HandRecorder();
        CharacterKeyframes handFrames = new CharacterKeyframes("hand_rec");

        handRecorder.recordValues(handFrames.hand, 10, false, 0F, 0F, 0.5F, 0.5F, 1, null, true, true, 3, 0F, 0F, 0F, 0F);
        handRecorder.recordValues(handFrames.hand, 11, false, 0F, 0F, 0.4F, 0.4F, 0, null, false, false, 0, 0F, 0F, 0F, 0F);
        check(Math.abs(handFrames.hand.mainEquip.interpolate(11F) - 0F) < 0.001F, "Spyglass cooldown forces mainEquip to 0F");

        /* MenuRecorder 100..110 sleep fadeout */
        check(Math.abs(MenuRecorder.computeSleepProgress(50) - 0.5F) < 0.001F, "Sleep timer 50 -> 0.5F progress");
        check(Math.abs(MenuRecorder.computeSleepProgress(100) - 1.0F) < 0.001F, "Sleep timer 100 -> 1.0F progress");
        check(Math.abs(MenuRecorder.computeSleepProgress(105) - 0.5F) < 0.001F, "Sleep timer 105 -> 0.5F fadeout");
        check(Math.abs(MenuRecorder.computeSleepProgress(110) - 0.0F) < 0.001F, "Sleep timer 110 -> 0.0F fadeout");

        /* CameraShakeRecorder tick - 1 hold & ensureBakingBounds */
        CameraShakeRecorder shakeRecorder = new CameraShakeRecorder();
        RecordedPovActions shakeActions = new RecordedPovActions();

        shakeRecorder.recordState(shakeActions, 10, 10, 10, 30F, 0);
        shakeRecorder.recordState(shakeActions, 11, 9, 10, 30F, 0);
        shakeRecorder.ensureBakingBounds(shakeActions, 20);
        check(shakeActions.get().size() == 1 && shakeActions.get(0) instanceof CameraShakePovActionClip, "CameraShakeRecorder emits CameraShakePovActionClip");
        check(shakeActions.get(0).duration.get() == 10, "CameraShakeRecorder ensureBakingBounds clamps duration cleanly");
    }


    private static void testActionRecordersDeduplicationAndThresholds()
    {
        /* GuiRecorder sub-tick cursor (> 0.05t & > 0.005 + 0.05F hold) & drag formatting */
        RecordedHudData guiHud = new RecordedHudData();
        GuiRecorder guiRecorder = new GuiRecorder();

        check(guiRecorder.tryRecordCursor(guiHud, 10.00F, 5.0F, -2.0F), "GuiRecorder writes initial cursor sample");
        check(!guiRecorder.tryRecordCursor(guiHud, 10.03F, 20.0F, 20.0F), "GuiRecorder ignores <= 0.05t sub-tick cursor delta");
        check(!guiRecorder.tryRecordCursor(guiHud, 10.10F, 5.002F, -2.002F), "GuiRecorder ignores <= 0.005 position delta");
        check(guiRecorder.tryRecordCursor(guiHud, 10.10F, 6.0F, -2.0F), "GuiRecorder accepts > 0.05t and > 0.005 delta");
        check(guiHud.cursorLayout.getKeyframes().size() >= 3, "GuiRecorder inserts 0.05F hold before initial jump");
        check("0|64|minecraft:stone|slot_0,slot_1".equals(GuiRecorder.formatDragSlots(0, 64, "minecraft:stone", List.of("slot_0", "slot_1"))), "GuiRecorder formats drag-split string");

        /* ChatRecorder (> 0.35t & > 0.03 + 0.1F hold) & replayingExternalMessage guard */
        RecordedHudData chatHud = new RecordedHudData();
        RecordedPovActions chatActions = new RecordedPovActions();
        ChatRecorder chatRecorder = new ChatRecorder();

        check(chatRecorder.tryRecordCursor(chatHud, 10.0F, 1.0F, 1.0F), "ChatRecorder writes initial cursor sample");
        check(!chatRecorder.tryRecordCursor(chatHud, 10.20F, 10.0F, 10.0F), "ChatRecorder ignores <= 0.35t delta");
        check(!chatRecorder.tryRecordCursor(chatHud, 10.40F, 1.01F, 1.01F), "ChatRecorder ignores <= 0.03 position delta");
        check(chatRecorder.tryRecordCursor(chatHud, 10.40F, 2.0F, 1.0F), "ChatRecorder accepts > 0.35t and > 0.03 delta");

        ChatRecorder.setReplayingExternalMessage(true);
        chatRecorder.recordExecutedMessage(chatActions, 15, "CoStar: hello");
        ChatRecorder.setReplayingExternalMessage(false);
        check(chatActions.get().isEmpty(), "replayingExternalMessage guard prevents recording co-star echo");

        chatRecorder.recordExecutedMessage(chatActions, 16, "Player: hi");
        chatRecorder.finish(chatHud, 20);
        check(chatActions.get().size() == 1 && chatActions.get(0) instanceof ChatPovActionClip, "ChatRecorder emits ChatPovActionClip for non-external message");
        check("Player: hi".equals(((ChatPovActionClip) chatActions.get(0)).executedText.interpolate(0F)), "ChatRecorder records executedText");

        /* BossBarRecorder layers 12..20 */
        BossBarRecorder bossBarRecorder = new BossBarRecorder();
        RecordedPovActions bossActions = new RecordedPovActions();
        UUID bossA = UUID.randomUUID();
        UUID bossB = UUID.randomUUID();

        bossBarRecorder.recordBar(bossActions, 10, bossA, "Wither", 1.0F, "purple", "progress");
        bossBarRecorder.recordBar(bossActions, 10, bossB, "Dragon", 0.8F, "pink", "progress");
        bossBarRecorder.recordBar(bossActions, 11, bossA, "Wither", 0.5F, "purple", "progress");
        bossBarRecorder.finish(bossActions, 20);
        check(bossActions.get().size() == 2, "BossBarRecorder tracks two simultaneous boss bars");
        check(bossActions.get(0).layer.get() == 12 && bossActions.get(1).layer.get() == 13, "BossBarRecorder allocates layers 12..20 without overlap");

        /* ToastRecorder layers 7..11 */
        ToastRecorder toastRecorder = new ToastRecorder();
        RecordedPovActions toastActions = new RecordedPovActions();

        toastRecorder.emitToast(toastActions, 5, ToastPovActionClip.FRAME_TASK, "Advancement Made!", "Getting Wood", "", 100);
        toastRecorder.emitToast(toastActions, 10, ToastPovActionClip.FRAME_RECIPE, "New Recipes Unlocked!", "Check recipe book", "", 100);
        toastRecorder.finish(toastActions, 80);
        check(toastActions.get().size() == 2, "ToastRecorder creates two toast clips");
        check(toastActions.get(0).layer.get() == 7 && toastActions.get(1).layer.get() == 8, "ToastRecorder allocates layers 7..11 without overlap");
        check(toastActions.get(0).duration.get() == 75, "ToastRecorder clamps duration at finish tick");

        /* StatusEffectRecorder deduplication */
        StatusEffectRecorder statusRecorder = new StatusEffectRecorder();
        RecordedPovActions statusActions = new RecordedPovActions();
        List<StatusEffectEntry> speedA = List.of(new StatusEffectEntry("minecraft:speed", 0, 200, false, true, true));
        List<StatusEffectEntry> speedTickDown = List.of(new StatusEffectEntry("minecraft:speed", 0, 199, false, true, true));

        statusRecorder.recordEntries(statusActions, 10, speedA);
        statusRecorder.recordEntries(statusActions, 11, speedTickDown);
        statusRecorder.finish(statusActions, 20);
        check(statusActions.get().size() == 1, "StatusEffectRecorder emits one clip");
        check(((StatusEffectsPovActionClip) statusActions.get(0)).effectsData.getKeyframes().size() == 1, "StatusEffectRecorder deduplicates normal -1/tick countdown");

        /* ScreenEffectRecorder math: spyglass 4t sin(p*PI/2), night-vision 200t flash, border vignette, totem 40t */
        check(Math.abs(ScreenEffectRecorder.computeSpyglassIntensity(0) - 0F) < 0.001F, "Spyglass tick 0 intensity == 0");
        check(Math.abs(ScreenEffectRecorder.computeSpyglassIntensity(2) - (float) Math.sin(Math.PI * 0.25D)) < 0.001F, "Spyglass tick 2 uses sin(p*PI/2)");
        check(Math.abs(ScreenEffectRecorder.computeSpyglassIntensity(4) - 1F) < 0.001F, "Spyglass tick 4 reaches 1F");
        check(Math.abs(ScreenEffectRecorder.computeNightVisionIntensity(300) - 1F) < 0.001F, "Night vision > 200t stays 1F");
        check(ScreenEffectRecorder.computeNightVisionIntensity(100) < 1F, "Night vision <= 200t flashes below 1F");
        check(ScreenEffectRecorder.computeBorderVignetteIntensity(2.5D, 5) > 0.4F, "World border warning computes positive vignette intensity");

        ScreenEffectRecorder screenEffectRecorder = new ScreenEffectRecorder();
        RecordedPovActions effectActions = new RecordedPovActions();

        screenEffectRecorder.triggerTotemPop(effectActions, 30);
        screenEffectRecorder.finish(effectActions, 100);
        check(effectActions.get().size() == 1 && ScreenEffectPovActionClip.EFFECT_TOTEM.equals(((ScreenEffectPovActionClip) effectActions.get(0)).effectType.get()), "ScreenEffectRecorder emits totem clip");
        check(effectActions.get(0).duration.get() == 40, "Totem pop clip has 40-tick duration");

        /* ParticleRecorder 22 burst types + BURST_GRACE = 2 -> sprint -> potion priority */
        check(ParticleRecorder.BURST_PARTICLE_TYPES.size() == 22, "ParticleRecorder defines exactly 22 burst particle types");
        check(ParticleRecorder.BURST_GRACE == 2, "ParticleRecorder BURST_GRACE is 2");

        ParticleRecorder particleRecorder = new ParticleRecorder();
        RecordedPovActions particleActions = new RecordedPovActions();

        particleRecorder.onBurstParticle("minecraft:crit", 10, 0F, 0F, 0F, 0F, 0F, 0F, 1);
        particleRecorder.tickResolved(particleActions, 10, "minecraft:stone", "0x3366FF");
        particleRecorder.tickResolved(particleActions, 11, "minecraft:stone", "0x3366FF");
        particleRecorder.tickResolved(particleActions, 12, "minecraft:stone", "0x3366FF");
        particleRecorder.tickResolved(particleActions, 13, "minecraft:stone", "0x3366FF");
        particleRecorder.tickResolved(particleActions, 14, null, "0x3366FF");
        particleRecorder.finish(particleActions, 15);
        check(particleActions.get().size() == 3, "ParticleRecorder emits burst -> sprint -> potion priority clips");
        check("minecraft:crit".equals(((ParticleEffectPovActionClip) particleActions.get(0)).particleType.get()), "Burst particle has highest priority");
        check(particleActions.get(0).duration.get() == 3, "Burst grace holds 2 ticks after tick 10 (ticks 10..12)");
        check("minecraft:block".equals(((ParticleEffectPovActionClip) particleActions.get(1)).particleType.get()), "Sprint block particle follows after burst grace");
        check("minecraft:entity_effect".equals(((ParticleEffectPovActionClip) particleActions.get(2)).particleType.get()), "Potion particle emits when neither burst nor sprint active");
    }


    private static void testRecordingSessionMergeAndActionSuppression()
    {
        /* ActionRecorder suppresses native ChatActionClip / CommandActionClip while POV recording active */
        ChatActionClip nativeChat = new ChatActionClip();
        CommandActionClip nativeCmd = new CommandActionClip();
        SwipeActionClip nativeSwipe = new SwipeActionClip();

        ActionRecorder.setSuppressNativeChatAndCommands(true);

        try
        {
            check(ActionRecorder.shouldSuppressClip(nativeChat), "ActionRecorder suppresses ChatActionClip during POV recording");
            check(ActionRecorder.shouldSuppressClip(nativeCmd), "ActionRecorder suppresses CommandActionClip during POV recording");
            check(!ActionRecorder.shouldSuppressClip(nativeSwipe), "ActionRecorder keeps SwipeActionClip during POV recording");
        }
        finally
        {
            ActionRecorder.setSuppressNativeChatAndCommands(false);
        }

        check(!ActionRecorder.shouldSuppressClip(nativeChat), "ActionRecorder restores ChatActionClip when POV recording stops");

        /* PovRecordingSession.applyRecorded: onMark = true (Outside) range slice */
        CharacterKeyframes outsideTargetKeyframes = new CharacterKeyframes("outside_target");
        RecordedPovActions outsideTargetActions = new RecordedPovActions();
        Transform outsideAuthoredLayout = new Transform();

        outsideAuthoredLayout.translate.set(8F, 9F, 0F);
        outsideTargetKeyframes.hud.layout.insert(0F, outsideAuthoredLayout);
        outsideTargetKeyframes.x.insert(0F, 1D);
        outsideTargetKeyframes.x.insert(20F, 2D);
        outsideTargetKeyframes.x.insert(50F, 99D);
        outsideTargetKeyframes.selectedSlot.insert(0F, 1);
        outsideTargetKeyframes.selectedSlot.insert(50F, 7);

        BossBarPovActionClip beforeBar = new BossBarPovActionClip();

        beforeBar.tick.set(0);
        beforeBar.duration.set(10);
        beforeBar.layer.set(14);
        outsideTargetActions.addClip(beforeBar);

        BossBarPovActionClip straddleBar = new BossBarPovActionClip();

        straddleBar.tick.set(10);
        straddleBar.duration.set(50); /* [10, 60) */
        straddleBar.layer.set(15);
        outsideTargetActions.addClip(straddleBar);

        CharacterKeyframes outsideRec = new CharacterKeyframes("outside_rec");
        RecordedPovActions outsideActions = new RecordedPovActions();

        outsideRec.x.insert(20F, 200D);
        outsideRec.x.insert(40F, 400D);
        outsideRec.selectedSlot.insert(20F, 4);
        outsideRec.selectedSlot.insert(25F, 4);

        ToastPovActionClip recToast = new ToastPovActionClip();

        recToast.tick.set(22);
        recToast.duration.set(15);
        recToast.layer.set(RecordedPovActions.LAYER_TOAST_MIN);
        outsideActions.addClip(recToast);

        PovRecordingSession.applyRecorded(outsideTargetKeyframes, outsideTargetActions, outsideRec, outsideActions, 20, 40, 41, true);

        check(ActiveRecordingRange.get() == null, "ActiveRecordingRange cleared after applyRecorded");
        check(Math.abs(outsideTargetKeyframes.x.interpolate(0F) - 1D) < 0.001D, "Outside keyframe before start (0) preserved");
        check(Math.abs(outsideTargetKeyframes.x.interpolate(20F) - 200D) < 0.001D, "Outside keyframe at start (20) replaced");
        check(Math.abs(outsideTargetKeyframes.x.interpolate(50F) - 99D) < 0.001D, "Outside keyframe after end (50) preserved");
        check(outsideTargetKeyframes.selectedSlot.interpolate(40F) == 4, "Post-compression boundary keeps selectedSlot=4 at end tick 40");
        check(outsideTargetKeyframes.selectedSlot.interpolate(50F) == 7, "selectedSlot=7 at 50 preserved outside slice");
        check(outsideTargetActions.get().size() == 4, "Straddling clip splits into left & right plus pre-clip and recorded toast");
        check(outsideTargetActions.get(3).layer.get() == RecordedPovActions.LAYER_TOAST_MIN, "Seeded toast layer preserved after Outside merge");

        /* PovRecordingSession.applyRecorded: onMark = false (Full Right Alt) preserves authored channels */
        CharacterKeyframes fullTargetKeyframes = new CharacterKeyframes("full_target");
        RecordedPovActions fullTargetActions = new RecordedPovActions();

        fullTargetKeyframes.hud.layout.insert(0F, outsideAuthoredLayout);
        fullTargetKeyframes.hud.visible.insert(0F, false);
        fullTargetKeyframes.hand.visible.insert(0F, false);
        fullTargetKeyframes.hud.health.insert(0F, 5);
        fullTargetKeyframes.hud.armor.insert(0F, 12);

        CharacterKeyframes fullRec = new CharacterKeyframes("full_rec");
        RecordedPovActions fullActions = new RecordedPovActions();

        fullRec.hud.health.insert(0F, 20);
        fullRec.hud.layout.insert(0F, new Transform());
        fullRec.hud.visible.insert(0F, true);

        BossBarPovActionClip fullBar = new BossBarPovActionClip();

        fullBar.tick.set(0);
        fullBar.duration.set(20);
        fullBar.layer.set(RecordedPovActions.LAYER_BOSS_BAR_MIN);
        fullActions.addClip(fullBar);

        PovRecordingSession.applyRecorded(fullTargetKeyframes, fullTargetActions, fullRec, fullActions, 0, 20, 21, false);

        check(Math.abs(fullTargetKeyframes.hud.layout.interpolate(0F).translate.x - 8F) < 0.001F, "Full record preserves authored hotbar_layout");
        check(!fullTargetKeyframes.hud.visible.interpolate(0F), "Full record preserves authored hotbar_visible");
        check(!fullTargetKeyframes.hand.visible.interpolate(0F), "Full record preserves authored pov_hand_visible");
        check(fullTargetKeyframes.hud.health.interpolate(0F) == 20, "Full record replaces non-authored hotbar_health");
        check(fullTargetKeyframes.hud.armor.isEmpty(), "Full record clears stale non-authored hotbar_armor");
        check(fullTargetActions.get().size() == 1 && fullTargetActions.get(0).layer.get() == RecordedPovActions.LAYER_BOSS_BAR_MIN, "Full record preserves BossBar seeded layer 12");
    }


    private static void testPovClipExplicitSelectorKeyframesAndOverlayGizmoMath()
    {
        PovClip clip = new PovClip();

        check(PovCameraClips.resolveReplayIndex(clip.selector.get(), 3) == -1, "Unset PovClip selector (-1) never auto-selects a replay");
        check(PovCameraClips.resolveReplayIndex(5, 3) == -1, "Out-of-bounds PovClip selector never auto-selects a replay");
        check(PovCameraClips.resolveReplayIndex(1, 3) == 1, "Explicit PovClip selector resolves selected replay index");
        check(PovCameraClips.resolveReplay(null, clip) == null, "Null film returns null replay safely");

        check(clip.isHeadLookActive(0F) && clip.isHandsActive(0F), "Empty PovClip keyframe channels fall back to base toggles");

        clip.perspectiveKeyframes.insert(0F, 0);
        clip.perspectiveKeyframes.insert(10F, 2);
        clip.headLookKeyframes.insert(0F, true);
        clip.headLookKeyframes.insert(10F, false);
        clip.blockOutlineKeyframes.insert(0F, true);
        clip.blockOutlineKeyframes.insert(10F, false);
        clip.handsKeyframes.insert(0F, true);
        clip.handsKeyframes.insert(10F, false);
        clip.hudKeyframes.insert(0F, true);
        clip.hudKeyframes.insert(10F, false);
        clip.guiKeyframes.insert(0F, true);
        clip.guiKeyframes.insert(10F, false);
        clip.crosshairKeyframes.insert(0F, true);
        clip.crosshairKeyframes.insert(10F, false);
        clip.actionsKeyframes.insert(0F, true);
        clip.actionsKeyframes.insert(10F, false);
        clip.screenEffectsKeyframes.insert(0F, true);
        clip.screenEffectsKeyframes.insert(10F, false);
        clip.cursorKeyframes.insert(0F, true);
        clip.cursorKeyframes.insert(10F, false);
        clip.hudScaleKeyframes.insert(0F, 1F);
        clip.hudScaleKeyframes.insert(10F, 2F);
        clip.hudXKeyframes.insert(0F, 0F);
        clip.hudXKeyframes.insert(10F, 20F);
        clip.hudYKeyframes.insert(0F, 0F);
        clip.hudYKeyframes.insert(10F, -10F);
        clip.guiScaleKeyframes.insert(0F, 1F);
        clip.guiScaleKeyframes.insert(10F, 0.5F);
        clip.guiXKeyframes.insert(0F, 0F);
        clip.guiXKeyframes.insert(10F, -30F);
        clip.guiYKeyframes.insert(0F, 0F);
        clip.guiYKeyframes.insert(10F, 40F);
        clip.cursorScale.set(1.5F);
        clip.cursorScaleKeyframes.insert(0F, 1F);
        clip.cursorScaleKeyframes.insert(10F, 2.5F);

        PovClip restored = new PovClip();
        restored.fromData(clip.toData());

        check(restored.getEffectivePerspective(0F) == 0 && restored.getEffectivePerspective(12F) == 2, "PovClip perspective keyframes evaluate per-tick across serialization");
        check(restored.isHeadLookActive(0F) && !restored.isHeadLookActive(12F), "PovClip headLook keyframes evaluate per-tick");
        check(restored.isBlockOutlineActive(0F) && !restored.isBlockOutlineActive(12F), "PovClip blockOutline keyframes evaluate per-tick");
        check(restored.isHandsActive(0F) && !restored.isHandsActive(12F), "PovClip hands keyframes evaluate per-tick");
        check(restored.isHudActive(0F) && !restored.isHudActive(12F), "PovClip hud keyframes evaluate per-tick");
        check(restored.isGuiActive(0F) && !restored.isGuiActive(12F), "PovClip gui keyframes evaluate per-tick");
        check(restored.isCrosshairActive(0F) && !restored.isCrosshairActive(12F), "PovClip crosshair keyframes evaluate per-tick");
        check(restored.isActionsActive(0F) && !restored.isActionsActive(12F), "PovClip actions keyframes evaluate per-tick");
        check(restored.isScreenEffectsActive(0F) && !restored.isScreenEffectsActive(12F), "PovClip screenEffects keyframes evaluate per-tick");
        check(restored.isCursorActive(0F) && !restored.isCursorActive(12F), "PovClip cursor keyframes evaluate per-tick");

        Transform hudBase = Transform.DEFAULT.copy();

        hudBase.translate.set(5F, 2F, 0F);
        hudBase.scale.set(2F, 2F, 1F);

        Transform hudApplied = restored.applyHudTransform(hudBase, 10F);
        Transform guiApplied = restored.applyGuiTransform(Transform.DEFAULT, 10F);

        check(Math.abs(hudApplied.translate.x - 25F) < 0.001F
            && Math.abs(hudApplied.translate.y - (-8F)) < 0.001F
            && Math.abs(hudApplied.scale.x - 4F) < 0.001F
            && Math.abs(hudApplied.scale.y - 4F) < 0.001F,
            "PovClip applyHudTransform combines base transform with clip HUD scale & offset keyframes");
        check(Math.abs(guiApplied.translate.x - (-30F)) < 0.001F
            && Math.abs(guiApplied.translate.y - 40F) < 0.001F
            && Math.abs(guiApplied.scale.x - 0.5F) < 0.001F
            && Math.abs(guiApplied.scale.y - 0.5F) < 0.001F,
            "PovClip applyGuiTransform applies clip GUI scale & offset keyframes");
        check(Math.abs(restored.cursorScale.get() - 1.5F) < 0.001F
            && Math.abs(restored.getEffectiveCursorScale(0F) - 1F) < 0.001F
            && Math.abs(restored.getEffectiveCursorScale(10F) - 2.5F) < 0.001F,
            "PovClip cursorScale & cursorScaleKeyframes round-trip and evaluate per-tick");

        GuiSlotSchema schema = GuiSlotSchema.getOrDefault(GuiSlotSchema.GUI_INVENTORY);
        Transform guiEdited = PovOverlayGizmo.applyGuiRect(schema, Transform.DEFAULT, 120F, 50F, 384F, 299F, 480, 270, false);
        PovOverlayGizmo.Rect guiRect = PovOverlayGizmo.computeGuiRect(schema, guiEdited, 480, 270, false);

        check(Math.abs(guiRect.x1 - 120F) < 0.01F && Math.abs(guiRect.y1 - 50F) < 0.01F
            && Math.abs(guiRect.x2 - 384F) < 0.01F && Math.abs(guiRect.y2 - 299F) < 0.01F,
            "Fake GUI gizmo rect round-trips through applyGuiRect/computeGuiRect");

        Transform hotbarEdited = PovOverlayGizmo.applyHotbarRect(Transform.DEFAULT, 140F, 220F, 413F, 253F, 480F, 270F);
        PovOverlayGizmo.Rect hotbarRect = PovOverlayGizmo.computeHotbarRect(hotbarEdited, 480F, 270F);

        check(Math.abs(hotbarRect.x1 - 140F) < 0.01F && Math.abs(hotbarRect.y1 - 220F) < 0.01F
            && Math.abs(hotbarRect.x2 - 413F) < 0.01F && Math.abs(hotbarRect.y2 - 253F) < 0.01F,
            "Hotbar gizmo rect round-trips through applyHotbarRect/computeHotbarRect");

        Transform heartsEdited = PovOverlayGizmo.applySubLayoutRect(
            hotbarEdited, Transform.DEFAULT,
            HotbarLayoutTransform.HEARTS_PIVOT_X, HotbarLayoutTransform.HEARTS_PIVOT_Y,
            81F, 9F, 150F, 200F, 271.5F, 213.5F, 480F, 270F
        );
        PovOverlayGizmo.Rect heartsRect = PovOverlayGizmo.computeSubLayoutRect(
            hotbarEdited, heartsEdited,
            HotbarLayoutTransform.HEARTS_PIVOT_X, HotbarLayoutTransform.HEARTS_PIVOT_Y,
            81F, 9F, 480F, 270F
        );

        check(Math.abs(heartsRect.x1 - 150F) < 0.01F && Math.abs(heartsRect.y1 - 200F) < 0.01F
            && Math.abs(heartsRect.x2 - 271.5F) < 0.01F && Math.abs(heartsRect.y2 - 213.5F) < 0.01F,
            "HUD sub-layout gizmo rect round-trips under scaled master layout");

        Transform cursorEdited = PovOverlayGizmo.applyCursorRect(Transform.DEFAULT, 300F, 100F, 332F, 132F, 1F, 480F, 270F);
        PovOverlayGizmo.Rect cursorRect = PovOverlayGizmo.computeCursorRect(cursorEdited, 1F, 480F, 270F);

        check(Math.abs(cursorRect.x1 - 300F) < 0.01F && Math.abs(cursorRect.y1 - 100F) < 0.01F
            && Math.abs(cursorRect.x2 - 332F) < 0.01F && Math.abs(cursorRect.y2 - 132F) < 0.01F,
            "Cursor gizmo rect round-trips through applyCursorRect/computeCursorRect");

        HandRecorder denseRecorder = new HandRecorder();
        CharacterKeyframes denseFrames = new CharacterKeyframes("dense_hand");

        denseRecorder.recordValues(denseFrames.hand, 0, false, 0F, 0F, 0F, 0F, 0, null, false, false, 0, 0F, 0F, 90F, 10F);
        denseRecorder.recordValues(denseFrames.hand, 1, false, 0F, 0F, 0F, 0F, 0, null, false, false, 0, 0F, 0F, 90F, 10F);
        denseRecorder.recordValues(denseFrames.hand, 2, false, 0F, 0F, 0F, 0F, 0, null, false, false, 0, 0F, 0F, 90F, 10F);
        denseRecorder.recordValues(denseFrames.hand, 3, false, 0.25F, 0F, 0F, 0F, 0, null, false, false, 0, 0F, 0F, 90F, 10F);
        denseFrames.yaw.insert(2F, 110D);
        denseFrames.pitch.insert(2F, -15D);

        HandState denseAtHalf = HandSampler.sample(denseFrames, 1.5F);

        check(Math.abs(denseAtHalf.rightSwingProgress - 0F) < 0.0001F, "Dense HandRecorder holds idle plateau without slow pre-swing creep");
        check(Math.abs(denseAtHalf.viewYaw - 110F) < 0.0001F && Math.abs(denseAtHalf.viewPitch - (-15F)) < 0.0001F, "HandSampler samples viewYaw/viewPitch from replay rotation");
    }


    private static void testPotionFixesAndHudAnchoredScaling()
    {
        check(PotionItem.class.isAssignableFrom(ThrowablePotionItem.class)
            && ThrowablePotionItem.class.isAssignableFrom(SplashPotionItem.class)
            && ThrowablePotionItem.class.isAssignableFrom(LingeringPotionItem.class),
            "SplashPotionItem and LingeringPotionItem extend ThrowablePotionItem -> PotionItem");
        check(ItemUsePose.useActionOf(null) == UseAction.NONE, "Null ItemStack yields UseAction.NONE");
        check(CharacterItemUse.compute(null, 12F, true, null) == null, "ReplayItemUse returns null when replay is null");

        RecordedHudData hudData = new RecordedHudData();
        PovClip hudClip = new PovClip();

        hudClip.hudScale.set(2F);
        hudClip.hudX.set(10F);
        hudClip.hudY.set(-5F);

        Transform master = PovHudRenderer.resolveMasterLayout(hudData, 0F, hudClip, 0F);

        check(Math.abs(master.scale.x - 2F) < 0.001F && Math.abs(master.translate.x - 10F) < 0.001F && Math.abs(master.translate.y - (-5F)) < 0.001F,
            "PovHudRenderer.resolveMasterLayout combines PovClip HUD scale & offset");

        MatrixStack matrices = new MatrixStack();

        HotbarLayoutTransform.pushAnchored(matrices, 240F, 135F, master);
        Vector3f centerMapped = matrices.peek().getPositionMatrix().transformPosition(240F, 135F, 50F, new Vector3f());

        check(Math.abs(centerMapped.x - 260F) < 0.01F && Math.abs(centerMapped.y - 145F) < 0.01F && Math.abs(centerMapped.z - 50F) < 0.01F,
            "HotbarLayoutTransform.pushAnchored transforms around anchor while keeping Z-scale 1F");
        matrices.pop();

        check(Math.abs(PovSpyglassZoomHelper.computeStatusFovMultiplier(0, -1) - 1.1F) < 0.0001F, "Speed I increases FOV multiplier to 1.1");
        check(Math.abs(PovSpyglassZoomHelper.computeStatusFovMultiplier(-1, 0) - 0.925F) < 0.0001F, "Slowness I reduces FOV multiplier to 0.925");

        RecordedPovActions effectActions = new RecordedPovActions();
        StatusEffectsPovActionClip statusClip = new StatusEffectsPovActionClip();

        statusClip.tick.set(0);
        statusClip.duration.set(40);
        statusClip.effectsData.insert(0F, StatusEffectsPovActionClip.serializeEntries(List.of(
            new StatusEffectEntry("minecraft:speed", 0, 100, false, true, true),
            new StatusEffectEntry("minecraft:nausea", 0, 60, false, true, true),
            new StatusEffectEntry("minecraft:night_vision", 0, 300, false, true, true),
            new StatusEffectEntry("minecraft:blindness", 0, 60, false, true, true),
            new StatusEffectEntry("minecraft:darkness", 0, 60, false, true, true)
        )));
        effectActions.addClip(statusClip);

        ScreenEffectActionRenderer.syncWorldEffects(effectActions, 10F, true, true);

        check(Math.abs(PovSpyglassZoomHelper.getTargetStatusFovMultiplier() - 1.1F) < 0.001F, "syncWorldEffects syncs target Speed FOV multiplier");
        check(PovSpyglassZoomHelper.getStatusFovMultiplier() < 1.05F, "Status FOV starts smooth instead of snapping immediately");
        PovSpyglassZoomHelper.stepStatusFov(0.05F);
        check(PovSpyglassZoomHelper.getStatusFovMultiplier() > 1.04F && PovSpyglassZoomHelper.getStatusFovMultiplier() < 1.09F, "stepStatusFov eases smoothly toward target FOV multiplier");
        PovSpyglassZoomHelper.stepStatusFov(0.25F);
        PovSpyglassZoomHelper.stepStatusFov(0.25F);
        check(Math.abs(PovSpyglassZoomHelper.getStatusFovMultiplier() - 1.1F) < 0.002F, "stepStatusFov converges smoothly to target FOV multiplier");
        check(Math.abs(PovNauseaApplier.getIntensity() - 1F) < 0.001F, "syncWorldEffects syncs Nausea wobble");
        check(Math.abs(PovDarknessHelper.getNightVisionStrength() - 1F) < 0.001F, "syncWorldEffects syncs Night Vision");
        check(Math.abs(PovDarknessHelper.getBlindnessIntensity() - 1F) < 0.001F, "syncWorldEffects syncs Blindness");
        check(Math.abs(PovDarknessHelper.getDarknessIntensity() - 1F) < 0.001F, "syncWorldEffects syncs Darkness");

        PovSpyglassZoomHelper.reset();
        PovNauseaApplier.reset();
        PovDarknessHelper.reset();
    }


    private static void testAtlasInsetStatusPlaybackSpatialAudioAndPovTrackBounds()
    {
        float[] inset = PovHudRenderer.insetAtlasUv(0.1F, 0.2F);
        float[] flippedInset = PovHudRenderer.insetAtlasUv(0.2F, 0.1F);

        check(inset[0] > 0.1F && inset[1] < 0.2F, "insetAtlasUv shrinks positive atlas U/V span slightly inward");
        check(flippedInset[0] < 0.2F && flippedInset[1] > 0.1F, "insetAtlasUv preserves flipped orientation while insetting");

        Vector2f oddOrigin = HotbarLayoutTransform.computeMasterOrigin(0F, 0F, 855F, 480F, Transform.DEFAULT);

        check(Math.abs(oddOrigin.x - Math.round(oddOrigin.x)) < 0.0001F, "computeMasterOrigin snaps odd viewport width horizontally to integer pixel");

        RecordedPovActions actions = new RecordedPovActions();
        StatusEffectsPovActionClip clip = new StatusEffectsPovActionClip();

        clip.tick.set(0);
        clip.duration.set(50);
        clip.visible.insert(0F, false);
        clip.effectsData.insert(0F, StatusEffectsPovActionClip.serializeEntries(List.of(
            new StatusEffectEntry("minecraft:speed", 1, 80, false, true, false)
        )));
        actions.addClip(clip);

        check(StatusEffectsPovActionClip.collectActiveEffects(actions, 10F, false).isEmpty(), "collectActiveEffects excludes hidden effects when includeHidden=false");
        check(StatusEffectsPovActionClip.collectActiveEffects(actions, 10F, true).size() == 1, "collectActiveEffects includes hidden effects for server ActionPlayer playback");

        check(!ActionPlayer.shouldRefreshStatusEffect(1, 70, 1, 65), "ActionPlayer skips redundant status effect packets inside drift tolerance");
        check(ActionPlayer.shouldRefreshStatusEffect(1, 70, 2, 70), "ActionPlayer refreshes status effect on amplifier change");
        check(ActionPlayer.shouldRefreshStatusEffect(1, 70, 1, 20), "ActionPlayer refreshes status effect on large timeline seek/duration jump");

        check(ItemUseEffects.shouldCenterForListener(false, 10.2D, 65.6D, -4.1D, 10.5D, 65.0D, -4.3D), "Moving listener within head/body range centers player action sound");
        check(!ItemUseEffects.shouldCenterForListener(false, 10D, 65D, -4D, 14D, 65D, -4D), "Distant 3rd-person observer retains directional spatial sound");

        double[] hudScaleBounds = UIConstrainedNumericKeyframeFactory.getBounds("hud_scale_keyframes");
        double[] guiXBounds = UIConstrainedNumericKeyframeFactory.getBounds("gui_x_keyframes");
        double[] cursorScaleBounds = UIConstrainedNumericKeyframeFactory.getBounds("cursor_scale_keyframes");
        int[] perspectiveBounds = UIHotbarIntegerKeyframeFactory.getBounds("perspective_keyframes");

        check(hudScaleBounds != null && hudScaleBounds[0] == 0.05D && hudScaleBounds[1] == 10D, "hud_scale_keyframes bounds registered");
        check(guiXBounds != null && guiXBounds[0] == -1000D && guiXBounds[1] == 1000D, "gui_x_keyframes bounds registered");
        check(cursorScaleBounds != null && cursorScaleBounds[0] == 0.05D && cursorScaleBounds[1] == 10D, "cursor_scale_keyframes bounds registered");
        check(perspectiveBounds != null && perspectiveBounds[0] == 0 && perspectiveBounds[1] == 2, "perspective_keyframes bounds registered [0, 2]");

        int[] hudModeBounds = UIHotbarIntegerKeyframeFactory.getBounds("hud_game_mode_keyframes");

        check(hudModeBounds != null && hudModeBounds[0] == 0 && hudModeBounds[1] == 4, "hud_game_mode_keyframes bounds registered [0, 4]");

        PovClip customClip = new PovClip();

        check(customClip.getEffectiveHudGameMode(0F) == PovClip.HUD_MODE_AUTO, "PovClip defaults HUD mode to Auto");
        check(!customClip.isFirstPersonModelActive(0F), "PovClip defaults firstPersonModel to false");
        check(customClip.isHudHeartsActive(0F) && customClip.isHudFoodActive(0F) && customClip.isHudArmorActive(0F)
            && customClip.isHudAirActive(0F) && customClip.isHudExperienceActive(0F), "PovClip defaults all vitals bars enabled");

        customClip.hudGameMode.set(PovClip.HUD_MODE_HARDCORE);
        customClip.firstPersonModel.set(true);
        customClip.hudHearts.set(false);
        customClip.hudExperience.set(false);

        BaseType customData = customClip.toData();
        PovClip restoredClip = new PovClip();

        restoredClip.fromData(customData);
        check(restoredClip.getEffectiveHudGameMode(0F) == PovClip.HUD_MODE_HARDCORE, "PovClip round-trips hud_game_mode=Hardcore");
        check(restoredClip.isFirstPersonModelActive(0F), "PovClip round-trips first_person_model");
        check(!restoredClip.isHudHeartsActive(0F) && !restoredClip.isHudExperienceActive(0F) && restoredClip.isHudFoodActive(0F),
            "PovClip round-trips individual vitals bar toggles");
        check(PovFirstPersonModel.isFirstPersonModelActive(restoredClip, 0F), "PovFirstPersonModel active in 1P with headLook");

        restoredClip.perspective.set(1);
        check(!PovFirstPersonModel.isFirstPersonModelActive(restoredClip, 0F), "PovFirstPersonModel inactive in 3rd-person");

        Vector3d standingOffset = PovFirstPersonModel.computeBodyOffset(180F, false);
        Vector3d sneakOffset = PovFirstPersonModel.computeBodyOffset(90F, true);

        check(Math.abs(standingOffset.x) < 0.001D && Math.abs(standingOffset.z - PovFirstPersonModel.STANDING_BODY_OFFSET) < 0.001D,
            "PovFirstPersonModel shifts standing body backward along yaw=180 (+Z)");
        check(Math.abs(sneakOffset.x - PovFirstPersonModel.SNEAK_BODY_OFFSET) < 0.001D && Math.abs(sneakOffset.z) < 0.001D,
            "PovFirstPersonModel shifts sneaking body backward along yaw=90 (+X)");

        ModelForm primaryForm = new ModelForm();
        ModelForm siblingForm = new ModelForm();

        try (PovFirstPersonModel.Scope ignored = PovFirstPersonModel.suppressHead(primaryForm))
        {
            check(PovFirstPersonModel.isHeadSuppressed(primaryForm), "PovFirstPersonModel suppresses root actor form inside scope");
            check(!PovFirstPersonModel.isHeadSuppressed(siblingForm), "PovFirstPersonModel does not suppress sibling forms");
        }

        check(!PovFirstPersonModel.isHeadSuppressed(primaryForm), "PovFirstPersonModel scope clears head suppression on close");

        MatrixStack handIdle = new MatrixStack();
        MatrixStack handSwing = new MatrixStack();

        PovHandRenderer.applyHandObjectTransform(handIdle, Arm.RIGHT, 0F, 0F);
        PovHandRenderer.applyHandObjectTransform(handSwing, Arm.RIGHT, 0F, 0.5F);

        Vector3f idlePos = handIdle.peek().getPositionMatrix().getTranslation(new Vector3f());
        Vector3f swingPos = handSwing.peek().getPositionMatrix().getTranslation(new Vector3f());

        check(Math.abs(idlePos.x - 0.56F) < 0.001F && Math.abs(idlePos.z + 0.72F) < 0.001F, "applyHandObjectTransform places non-arm model at right hand anchor");
        check(idlePos.distance(swingPos) > 0.05F, "applyHandObjectTransform animates non-arm model during swing");

        check(CreativeInventoryTabs.matchesSearchQuery("Diamond Sword", "minecraft:diamond_sword", "diamond"), "CreativeInventoryTabs matches item display/id substring");
        check(CreativeInventoryTabs.matchesSearchQuery("Diamond Sword", "minecraft:diamond_sword", "diamond_sword"), "CreativeInventoryTabs matches registry id path");
        check(!CreativeInventoryTabs.matchesSearchQuery("Diamond Sword", "minecraft:diamond_sword", "emerald"), "CreativeInventoryTabs excludes non-matching search query");

        check(HudRecorder.resolveRecordedHudMode(GameMode.SURVIVAL, false) == PovClip.HUD_MODE_SURVIVAL, "resolveRecordedHudMode maps Survival");
        check(HudRecorder.resolveRecordedHudMode(GameMode.SURVIVAL, true) == PovClip.HUD_MODE_HARDCORE, "resolveRecordedHudMode maps Hardcore Survival");
        check(HudRecorder.resolveRecordedHudMode(GameMode.CREATIVE, false) == PovClip.HUD_MODE_CREATIVE, "resolveRecordedHudMode maps Creative");
        check(HudRecorder.resolveRecordedHudMode(GameMode.SPECTATOR, false) == PovClip.HUD_MODE_SPECTATOR, "resolveRecordedHudMode maps Spectator");

        RecordedHudData modeHud = new RecordedHudData();

        modeHud.statusBarsVisible.insert(0F, false);
        check(PovHudRenderer.resolveAutoGameMode(modeHud, 0F) == PovClip.HUD_MODE_CREATIVE, "resolveAutoGameMode falls back to statusBarsVisible=false as Creative");

        modeHud.gameMode.insert(0F, PovClip.HUD_MODE_SPECTATOR);
        check(PovHudRenderer.resolveAutoGameMode(modeHud, 0F) == PovClip.HUD_MODE_SPECTATOR, "resolveAutoGameMode reads recorded gameMode channel");

        PovClip autoClip = new PovClip();

        check(!autoClip.autoTrack.get(), "PovClip autoTrack defaults to false");
        autoClip.autoTrack.set(true);

        PovClip loadedAutoClip = new PovClip();

        loadedAutoClip.fromData(autoClip.toData());
        check(loadedAutoClip.autoTrack.get(), "PovClip autoTrack round-trips through serialization");

        /* Centered menu pivot boxes keep 2x scaled Pause, Death, and Sleep UIs on screen */
        int[] gameBox = MenuActionRenderer.computeMenuBox(MenuPovActionClip.MENU_GAME_MENU, 0, 0, 640, 360);
        int gameCy = gameBox[1] + gameBox[3] / 2;
        int gameScaledTop = gameCy - gameBox[3];
        int gameScaledBottom = gameCy + gameBox[3];

        check(gameBox[2] == MenuActionRenderer.GAME_MENU_WIDTH && gameBox[3] == MenuActionRenderer.GAME_MENU_HEIGHT,
            "computeMenuBox uses exact Game Menu widget bounds");
        check(gameScaledTop >= 0 && gameScaledBottom <= 360,
            "2x scaled Game Menu remains within 640x360 viewport around its centered pivot");

        int[] deathBox = MenuActionRenderer.computeMenuBox(MenuPovActionClip.MENU_DEATH, 0, 0, 640, 360);
        int deathCy = deathBox[1] + deathBox[3] / 2;

        check(deathBox[2] == MenuActionRenderer.DEATH_MENU_WIDTH && deathBox[3] == MenuActionRenderer.DEATH_MENU_HEIGHT,
            "computeMenuBox uses exact Death Screen widget bounds");
        check(deathCy - deathBox[3] >= 0 && deathCy + deathBox[3] <= 360,
            "2x scaled Death Screen remains within 640x360 viewport around its centered pivot");

        int[] sleepBox = MenuActionRenderer.computeMenuBox(MenuPovActionClip.MENU_SLEEP, 0, 0, 640, 360);
        int sleepCy = sleepBox[1] + sleepBox[3] / 2;

        check(sleepBox[2] == MenuActionRenderer.SLEEP_BUTTON_WIDTH && sleepBox[3] == MenuActionRenderer.SLEEP_BUTTON_HEIGHT,
            "computeMenuBox uses Leave Bed button bounds");
        check(sleepCy - sleepBox[3] >= 0 && sleepCy + sleepBox[3] <= 360,
            "2x scaled Leave Bed button remains within 640x360 viewport");

        /* UIClip.collectClipKeyframeChannels gathers clip tracks across all auto-keyframe types without touching envelope */
        PovClip resetPovClip = new PovClip();

        resetPovClip.envelope.channel.insert(0F, 1D);
        List<KeyframeChannel<?>> povResetChannels = UIClip.collectClipKeyframeChannels(resetPovClip);

        check(containsIdentity(povResetChannels, resetPovClip.fovKeyframes) && containsIdentity(povResetChannels, resetPovClip.hudScaleKeyframes),
            "collectClipKeyframeChannels includes PovClip channels");
        check(!containsIdentity(povResetChannels, resetPovClip.envelope.channel),
            "collectClipKeyframeChannels preserves clip envelope channel");

        KeyframeClip resetKeyframeClip = new KeyframeClip();
        List<KeyframeChannel<?>> kfResetChannels = UIClip.collectClipKeyframeChannels(resetKeyframeClip);

        check(containsIdentity(kfResetChannels, resetKeyframeClip.x) && !containsIdentity(kfResetChannels, resetKeyframeClip.envelope.channel),
            "collectClipKeyframeChannels collects KeyframeClip tracks excluding envelope");

        RemapperClip resetRemapper = new RemapperClip();
        List<KeyframeChannel<?>> remapperChannels = UIClip.collectClipKeyframeChannels(resetRemapper);

        check(containsIdentity(remapperChannels, resetRemapper.channel) && !containsIdentity(remapperChannels, resetRemapper.envelope.channel),
            "collectClipKeyframeChannels collects RemapperClip channel excluding envelope");

        CurveClip resetCurve = new CurveClip();
        List<KeyframeChannel<?>> curveChannels = UIClip.collectClipKeyframeChannels(resetCurve);

        check(!curveChannels.isEmpty() && !containsIdentity(curveChannels, resetCurve.envelope.channel),
            "collectClipKeyframeChannels collects CurveClip nested channels excluding envelope");

        CinematicClip resetCinematic = new CinematicClip();
        ColorClip resetColor = new ColorClip();
        List<KeyframeChannel<?>> colorChannels = UIClip.collectClipKeyframeChannels(resetColor);

        check(containsIdentity(UIClip.collectClipKeyframeChannels(resetCinematic), resetCinematic.vintage),
            "collectClipKeyframeChannels collects CinematicClip channels");
        check(containsIdentity(colorChannels, resetColor.saturation) && containsIdentity(colorChannels, resetColor.temperatureChannel) && !containsIdentity(colorChannels, resetColor.envelope.channel),
            "collectClipKeyframeChannels collects screen clip channels excluding envelope");

        /* Scale.viewOffset ignores inverted min > max range so zoom never becomes negative */
        Scale xScale = new Scale(new Area(0, 0, 800, 200), ScrollDirection.HORIZONTAL);

        xScale.viewOffset(0D, 178D, 800D, 30D);
        double validZoom = xScale.getZoom();

        check(validZoom > 0D, "Scale.viewOffset computes positive zoom for valid range");
        xScale.viewOffset(50D, -50D, 800D, 0D);
        check(xScale.getZoom() > 0D && Math.abs(xScale.getZoom() - validZoom) < 1.0E-6D,
            "Scale.viewOffset rejects inverted min > max range without producing negative zoom");

        /* PovOverlayRenderer projection size preserves preview UI scale during resize/warm-up/export */
        float[] previewProj = PovOverlayRenderer.resolveProjectionSize(800, 450, 2.0D, false, 0F, false);

        check(Math.abs(previewProj[1] - 225F) < 0.001F && Math.abs(previewProj[2] - 225F) < 0.001F,
            "resolveProjectionSize caches preview scaled height when not exporting");

        float[] exportProj = PovOverlayRenderer.resolveProjectionSize(1920, 1080, 2.0D, true, previewProj[2], false);

        check(Math.abs(exportProj[1] - 225F) < 0.001F && Math.abs(exportProj[0] - 400F) < 0.001F && Math.abs(exportProj[2] - 225F) < 0.001F,
            "resolveProjectionSize preserves preview scaled height without overwriting cache during export");

        float[] coldExportProj = PovOverlayRenderer.resolveProjectionSize(1920, 1080, 2.0D, true, 0F, false);

        check(PovOverlayRenderer.computeAutoGuiScale(1920, 1080, false) == 4,
            "computeAutoGuiScale picks vanilla factor 4 for 1920x1080");
        check(Math.abs(coldExportProj[0] - 480F) < 0.001F && Math.abs(coldExportProj[1] - 270F) < 0.001F,
            "resolveProjectionSize uses export FBO dimensions when no preview cache exists");

        /* Item #1: Vanilla Minecraft chat input/suggestor default opacity (0.5 -> 0x80000000) */
        check(ChatInputBarRenderer.resolveBackgroundColor(null) == 0x80000000,
            "ChatInputBarRenderer default background opacity matches vanilla 0.5 (0x80000000)");

        /* Item #9: Friendly track labels without underscores while preserving filterKey */
        check("Left Arm".equals(TrackStyle.formatIdentifier("left_arm")),
            "TrackStyle.formatIdentifier formats left_arm to Left Arm");
        check("Right Arm End".equals(TrackStyle.formatIdentifier("right_arm_end")),
            "TrackStyle.formatIdentifier formats right_arm_end to Right Arm End");
        check("Pose Overlay 2".equals(TrackStyle.formatIdentifier("pose_overlay_2")),
            "TrackStyle.formatIdentifier formats pose_overlay_2 to Pose Overlay 2");
        check("Head Yaw".equals(TrackStyle.formatIdentifier("headYaw")),
            "TrackStyle.formatIdentifier splits camelCase headYaw to Head Yaw");
        check("Mob NBT".equals(TrackStyle.formatIdentifier("mobNbt")),
            "TrackStyle.formatIdentifier formats mobNbt to Mob NBT");
        check("Left Arm".equals(TrackStyle.boneLabel("left_arm").get()),
            "TrackStyle.boneLabel removes underscore for left_arm");
        check("Color Overlay".equals(TrackStyle.label("color_overlay").get()),
            "TrackStyle.label removes underscore for color_overlay");

        TrackDescriptor leftArmDescriptor = new TrackDescriptor(
            TrackId.bone("", "left_arm"),
            new KeyframeChannel<>("pose.bones.left_arm", KeyframeFactories.POSE_TRANSFORM),
            null,
            TrackStyle.boneLabel("left_arm"),
            Icons.LIMB,
            0xFFFFFF,
            null
        );
        UIKeyframeSheet leftArmSheet = new UIKeyframeSheet(leftArmDescriptor);

        check("left_arm".equals(leftArmDescriptor.filterKey()) && "left_arm".equals(leftArmSheet.getFilterKey()),
            "Bone TrackDescriptor and UIKeyframeSheet preserve raw left_arm filterKey");

        /* Item #7: ValueChangeUndo undo/redo invalidates Clips.cachedDuration cleanly */
        ValueGroup undoRoot = new ValueGroup("test_film");
        Clips undoCamera = new Clips("camera", null);
        IdleClip undoClip = new IdleClip();

        undoClip.tick.set(0);
        undoClip.duration.set(12);
        undoCamera.addClip(undoClip);
        undoRoot.add(undoCamera);
        check(undoCamera.calculateDuration() == 12,
            "Initial camera duration calculates as 12");

        ValueChangeUndo durationUndo = new ValueChangeUndo(
            new DataPath("test_film/camera/0/duration"),
            new IntType(12),
            new IntType(80)
        );

        durationUndo.redo(undoRoot);
        check(undoCamera.calculateDuration() == 80,
            "Redo of ValueChangeUndo updates camera calculateDuration to 80");
        durationUndo.undo(undoRoot);
        check(undoCamera.calculateDuration() == 12,
            "Undo of ValueChangeUndo invalidates camera calculateDuration back to 12");
        durationUndo.redo(undoRoot);
        check(undoCamera.calculateDuration() == 80,
            "Second redo of ValueChangeUndo invalidates camera calculateDuration back to 80");

        /* Item #8: POV arm gizmo display anchor + PovHandMatrices origin cache */
        Matrix4f proj70 = PovHandRenderer.createHandProjection(16F / 9F);
        MatrixStack armStack = new MatrixStack();

        PovHandRenderer.applyBareArmTransform(armStack, Arm.RIGHT, 0F, 0F);
        armStack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));

        Transform fpMain = new Transform();

        fpMain.translate.set(0.13875F, 1.525F, 0F);
        fpMain.rotate.set(MathUtils.toRad(180F), 0F, MathUtils.toRad(-5.729F));
        MatrixStackUtils.applyTransform(armStack, fpMain);
        armStack.translate(6F / 16F, 22F / 16F, 0F);

        Matrix4f rightShoulder = new Matrix4f(armStack.peek().getPositionMatrix());
        Vector3f armOffset = PovBodyPartGizmoDrag.resolveDisplayOffset(rightShoulder, proj70, true);
        Matrix4f shiftedRightArm = PovBodyPartGizmoDrag.applyDisplayOffset(rightShoulder, armOffset);

        check(!PovBodyPartGizmoDrag.isProjectedVisible(rightShoulder, proj70, 0F, 0F, 0F),
            "Bare right_arm shoulder pivot starts below the 70-deg viewport frustum");
        check(armOffset.y < 0F && PovBodyPartGizmoDrag.isProjectedVisible(shiftedRightArm, proj70, 0F, 0F, 0F),
            "Bare right_arm display offset shifts gizmo onto visible forearm/hand segment");

        Matrix4f visibleDummy = new Matrix4f().translate(0F, 0F, -1.5F);
        Vector3f noOffset = PovBodyPartGizmoDrag.resolveDisplayOffset(visibleDummy, proj70, false);

        check(noOffset.lengthSquared() == 0F,
            "Already-visible bone keeps zero display offset");

        PovHandMatrices.clear();
        PovHandMatrices.putFull("right_arm", rightShoulder);
        PovHandMatrices.putOrigin("right_arm", visibleDummy);
        check(PovHandMatrices.getFull("right_arm") != null && PovHandMatrices.getOrigin("right_arm") != null,
            "PovHandMatrices stores both full and parent/origin matrices");
        PovHandMatrices.clear();
        check(PovHandMatrices.getOrigin("right_arm") == null,
            "PovHandMatrices.clear() clears parent/origin matrices");

        /* Item #2: DamageActionClip fatal flag + /kill detection */
        DamageActionClip dmg = new DamageActionClip();

        check(!dmg.fatal.getDefaultValue() && !dmg.fatal.get(),
            "DamageActionClip.fatal defaults to false for backward compatibility");
        dmg.damage.set(20F);
        dmg.fatal.set(true);

        DamageActionClip dmgRoundtrip = new DamageActionClip();

        dmgRoundtrip.fromData(dmg.toData());
        check(dmgRoundtrip.fatal.get() && Math.abs(dmgRoundtrip.damage.get() - 20F) < 0.001F,
            "DamageActionClip fatal + damage serialize cleanly");
        check(DamageActionClip.isFatalDamage(10F, 20F, 0F, true),
            "BYPASSES_INVULNERABILITY (/kill) marks DamageActionClip fatal");
        check(DamageActionClip.isFatalDamage(25F, 20F, 4F, false),
            "Damage >= health + absorption marks DamageActionClip fatal");
        check(!DamageActionClip.isFatalDamage(10F, 20F, 0F, false),
            "Non-lethal damage does not mark DamageActionClip fatal");

        /* Item #5: AttackActionClip critical hit detection + serialization */
        AttackActionClip atk = new AttackActionClip();

        check(!atk.critical.getDefaultValue() && !atk.critical.get(),
            "AttackActionClip.critical defaults to false for backward compatibility");
        atk.damage.set(9F);
        atk.critical.set(true);

        AttackActionClip atkRoundtrip = new AttackActionClip();

        atkRoundtrip.fromData(atk.toData());
        check(atkRoundtrip.critical.get() && Math.abs(atkRoundtrip.damage.get() - 9F) < 0.001F,
            "AttackActionClip critical + damage serialize cleanly");
        check(AttackActionClip.evaluateVanillaCrit(1.0F, 0.5F, false, false, false, false, false, true, false),
            "Full cooldown falling non-sprinting living target qualifies as vanilla crit");
        check(!AttackActionClip.evaluateVanillaCrit(0.85F, 0.5F, false, false, false, false, false, true, false),
            "Partial cooldown <= 0.9F does not qualify as vanilla crit");
        check(!AttackActionClip.evaluateVanillaCrit(1.0F, 0.5F, false, false, false, false, false, true, true),
            "Sprinting attack does not qualify as vanilla crit");

        AttackActionClip.setRecordingCrit(true);
        check(AttackActionClip.isRecordingCrit(), "AttackActionClip ThreadLocal crit flag tracks active attack");
        AttackActionClip.clearRecordingCrit();
        check(!AttackActionClip.isRecordingCrit(), "AttackActionClip ThreadLocal crit flag clears cleanly");

        /* Item #6: High-HP resolution across Form.hp and HUD channels clamped to 1024F */
        ModelForm highHpForm = new ModelForm();
        RecordedHudData emptyHud = new RecordedHudData();

        check(Math.abs(ActionPlayer.resolveEffectiveMaxHealth((Form) null, null) - 20F) < 0.001F,
            "Null form and HUD resolve to default 20 HP");
        highHpForm.hp.set(250F);
        check(Math.abs(ActionPlayer.resolveEffectiveMaxHealth(highHpForm, emptyHud) - 250F) < 0.001F,
            "High Form.hp raises actor max health to 250");

        RecordedHudData highHud = new RecordedHudData();

        highHud.healthContainer.insert(0F, 300);
        highHud.health.insert(0F, 300);
        check(Math.abs(ActionPlayer.resolveEffectiveMaxHealth(highHpForm, highHud) - 300F) < 0.001F,
            "Higher HUD health container (300) raises actor max health above Form.hp");

        highHpForm.hp.set(5000F);
        check(Math.abs(ActionPlayer.resolveEffectiveMaxHealth(highHpForm, highHud) - ActionPlayer.MAX_ACTOR_HEALTH) < 0.001F,
            "Excessive max HP clamps cleanly to vanilla 1024 cap");

        /* Item #3: Custom PovClip deathMessage + keyframes + DeathScreen precedence */
        PovClip deathPov = new PovClip();

        check("".equals(deathPov.getEffectiveDeathMessage(0F)),
            "PovClip.deathMessage defaults to empty string");
        deathPov.deathMessage.set("Fell for the trap");
        check("Fell for the trap".equals(deathPov.getEffectiveDeathMessage(5F)),
            "PovClip.getEffectiveDeathMessage returns static custom message");
        deathPov.deathMessageKeyframes.insert(10F, "Keyframed demise");
        check("Keyframed demise".equals(deathPov.getEffectiveDeathMessage(12F)),
            "PovClip.getEffectiveDeathMessage evaluates keyframes when populated");

        PovClip deathPovRoundtrip = new PovClip();

        deathPovRoundtrip.fromData(deathPov.toData());
        check("Fell for the trap".equals(deathPovRoundtrip.deathMessage.get())
            && "Keyframed demise".equals(deathPovRoundtrip.getEffectiveDeathMessage(12F)),
            "PovClip deathMessage and keyframes serialize roundtrip");

        check("Custom".equals(MenuActionRenderer.resolveDeathScreenMessage("Custom", "Menu", "Live")),
            "Death Screen message prefers PovClip custom override");
        check("Menu".equals(MenuActionRenderer.resolveDeathScreenMessage("", "Menu", "Live")),
            "Death Screen message falls back to MenuPovActionClip message");
        check("Live".equals(MenuActionRenderer.resolveDeathScreenMessage("", "", "Live")),
            "Death Screen message falls back to live ActorEntity death message");
        check("".equals(MenuActionRenderer.resolveDeathScreenMessage("", "", "")),
            "Death Screen message resolves empty when no source provides text");

        /* Item #4: LiveActorState combat, death persistence, scrub rewind, and respawn */
        LiveActorState liveState = new LiveActorState();

        liveState.updateFromActor(42, 10, 20F, 20F, 0F, 0, 10, 0F, 0, false, "");
        check(liveState.hasActor && !liveState.isDeadAt(10F) && !liveState.isHeartFlashing(10),
            "Fresh alive LiveActorState is alive and not flashing");

        liveState.updateFromActor(42, 15, 14F, 20F, 0F, 9, 10, 45F, 0, false, "");
        check(liveState.previousHealth == 20 && liveState.isHeartFlashing(15) && !liveState.isHeartFlashing(40),
            "Damage lowers health, preserves previousHealth, and triggers 20-tick heart flash");

        liveState.updateFromActor(42, 30, 0F, 20F, 0F, 10, 10, 0F, 1, true, "Replay 2 was slain by Replay 1");
        check(liveState.isDeadAt(30F) && liveState.deathTick == 30
            && "Replay 2 was slain by Replay 1".equals(liveState.deathMessage),
            "Fatal update latches dead flag, deathTick, and deathMessage");
        check(MenuActionRenderer.isLiveDeathActive(liveState, 30F)
            && !MenuActionRenderer.isLiveDeathActive(liveState, 25F),
            "Live Death Screen is active from deathTick onward only");

        liveState.tickAfterRemoval(45);
        check(liveState.isDeadAt(45F) && liveState.deathTime == 15 && liveState.getDeathAge(50F) >= 20,
            "Killed actor stays dead after entity removal and activates respawn buttons after 20 ticks");

        liveState.tickAfterRemoval(20);
        check(!liveState.isDeadAt(20F) && liveState.deathTick == -1,
            "Scrubbing backward before deathTick clears latched death state");

        liveState.updateFromActor(42, 30, 0F, 20F, 0F, 10, 10, 0F, 1, true, "Died");
        liveState.updateFromActor(99, 0, 20F, 20F, 0F, 0, 10, 0F, 0, false, "");
        check(!liveState.isDeadAt(5F) && liveState.actorEntityId == 99 && "".equals(liveState.deathMessage),
            "Respawned actor entityId resets LiveActorState cleanly");
    }


    private static void testDamageFlashCriticalAndSpectatorHudMode()
    {
        /* DamageActionClip critical round-trip + hasHurtAt window + PovHandRenderer hurt overlay */
        DamageActionClip dmg = new DamageActionClip();

        dmg.tick.set(40);
        dmg.damage.set(6F);
        dmg.critical.set(true);
        dmg.fatal.set(false);

        BaseType serializedDmg = dmg.toData();
        DamageActionClip restoredDmg = new DamageActionClip();

        restoredDmg.fromData(serializedDmg);
        check(restoredDmg.critical.get() && Math.abs(restoredDmg.damage.get() - 6F) < 0.001F,
            "DamageActionClip critical flag and damage round-trip");

        Character replay = null;
        Clips actions = new Clips("actions", new ClipFactory());

        actions.addClip(restoredDmg);

        DamageActionClip disabledDmg = new DamageActionClip();

        disabledDmg.tick.set(80);
        disabledDmg.damage.set(4F);
        disabledDmg.enabled.set(false);
        actions.addClip(disabledDmg);

        check(!DamageActionClip.hasHurtAt(actions, 0, 39F), "hasHurtAt is false before DamageActionClip tick");
        check(DamageActionClip.hasHurtAt(actions, 0, 40F) && DamageActionClip.hasHurtAt(actions, 0, 49.5F),
            "hasHurtAt is true across 10-tick hurt flash window [40, 50)");
        check(!DamageActionClip.hasHurtAt(actions, 0, 50F), "hasHurtAt ends at tick + 10");
        check(!DamageActionClip.hasHurtAt(actions, 0, 82F), "Disabled DamageActionClip does not trigger hurt flash");
        check(DamageActionClip.hasHurtAt(actions, 100, 145F), "hasHurtAt wraps across looping replay tick");

        int hurtUv = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(true));

        check(PovHandRenderer.resolveHurtOverlay(null, null, 60F) == OverlayTexture.DEFAULT_UV,
            "PovHandRenderer returns default UV when replay and entity are null");
        check(PovHandRenderer.packHurtOverlay(false) == OverlayTexture.DEFAULT_UV,
            "PovHandRenderer packs default UV when not hurt");
        check(PovHandRenderer.packHurtOverlay(true) == hurtUv,
            "PovHandRenderer packs red damage overlay when hurt is active");

        /* Spectator HUD mode hides FirstPersonModel & triggers isSpectatorMode for explicit and Auto modes */
        PovClip clip = new PovClip();
        RecordedHudData hud = new RecordedHudData();

        clip.headLook.set(true);
        clip.perspective.set(0);
        clip.firstPersonModel.set(true);
        clip.hudGameMode.set(PovClip.HUD_MODE_SPECTATOR);

        check(PovHudRenderer.isSpectatorMode(clip, 5F, hud, 5F),
            "Explicit HUD_MODE_SPECTATOR evaluates isSpectatorMode == true");
        check(!PovFirstPersonModel.isFirstPersonModelActive(clip, 5F, hud, 5F),
            "Spectator mode suppresses FirstPersonModel even when firstPersonModel is true");

        clip.hudGameMode.set(PovClip.HUD_MODE_AUTO);
        hud.gameMode.insert(0F, PovClip.HUD_MODE_SPECTATOR);
        hud.gameMode.insert(20F, PovClip.HUD_MODE_SURVIVAL);

        check(PovHudRenderer.isSpectatorMode(clip, 10F, hud, 10F),
            "Auto HUD mode follows recorded Spectator game mode");
        check(!PovFirstPersonModel.isFirstPersonModelActive(clip, 10F, hud, 10F),
            "Auto Spectator hides FirstPersonModel");
        check(!PovHudRenderer.isSpectatorMode(clip, 25F, hud, 25F),
            "Auto HUD mode leaves Spectator when keyframe changes to Survival");
        check(PovFirstPersonModel.isFirstPersonModelActive(clip, 25F, hud, 25F),
            "FirstPersonModel becomes active once Auto mode returns to Survival");
    }


    private static void testMultiReplayDamageHpNameTagAndChatUnification()
    {
        /* Lowering Form.hp below 20 overrides recorded HUD max health; default 20 still allows boosted HUD max */
        ModelForm form = new ModelForm();
        RecordedHudData hud = new RecordedHudData();

        hud.health.insert(0F, 20);
        hud.healthContainer.insert(0F, 20);
        form.hp.set(10F);

        check(ActionPlayer.resolveEffectiveMaxHealth(form, hud) == 10F,
            "Lowering Form.hp to 10 overrides recorded 20 HUD health");

        form.hp.set(100F);
        check(ActionPlayer.resolveEffectiveMaxHealth(form, hud) == 100F,
            "Raising Form.hp to 100 increases max health above 20");

        form.hp.set(20F);
        hud.healthContainer.insert(10F, 40);
        check(ActionPlayer.resolveEffectiveMaxHealth(form, hud) == 40F,
            "Default Form.hp 20 still respects boosted recorded HUD max health");

        /* Actor name resolution prioritizes nameTag over label and form */
        check("Grox".equals(ActionPlayer.resolveActorName("Grox", "ActorLabel")),
            "ActionPlayer.resolveActorName prioritizes nameTag over fallback label");
        check("ActorLabel".equals(ActionPlayer.resolveActorName("", "ActorLabel")),
            "ActionPlayer.resolveActorName falls back to label when nameTag is empty");

        /* Player name substitution in death/chat messages */
        check("Grox fell out of the world".equals(ChatMorphHelper.replacePlayerName("Player678 fell out of the world", "Player678", "Grox")),
            "ChatMorphHelper.replacePlayerName replaces local player name with replay actor name");

        /* Single-replay action ownership & player DamageActionClip gating on re-record */
        check(ActionManager.shouldRecordPlayerDamage(false, false),
            "Non-actor replay records DamageActionClip for non-replay damage (/kill, fall, mob)");
        check(ActionManager.shouldRecordPlayerDamage(true, false),
            "Actor replay records DamageActionClip for non-replay damage (/kill, fall, mob)");
        check(ActionManager.shouldRecordPlayerDamage(false, true),
            "Non-actor replay records DamageActionClip when hit by another replay (no server ActorEntity on playback)");
        check(!ActionManager.shouldRecordPlayerDamage(true, true),
            "Actor replay skips duplicate DamageActionClip when hit by another replay so attacker AttackActionClip owns the hit");

        Clips existing = new Clips("existing", new ClipFactory());
        Clips reRecorded = new Clips("reRecorded", new ClipFactory());
        AttackActionClip earlyAttack = new AttackActionClip();
        AttackActionClip staleAttack = new AttackActionClip();
        DamageActionClip staleDamage = new DamageActionClip();

        earlyAttack.tick.set(10);
        earlyAttack.damage.set(4F);
        staleAttack.tick.set(35);
        staleAttack.damage.set(6F);
        staleDamage.tick.set(40);
        staleDamage.damage.set(2F);
        existing.addClip(earlyAttack);
        existing.addClip(staleAttack);
        existing.addClip(staleDamage);

        existing.copyOver(reRecorded, 20);

        check(existing.get().size() == 1 && existing.get().get(0) instanceof AttackActionClip && existing.get().get(0).tick.get() == 10,
            "Re-recording from startTick=20 with empty take removes all clips >= 20 while keeping clips < 20");

        Box actorBox = new Box(-0.3D, 0D, 2.7D, 0.3D, 1.8D, 3.3D);
        Vec3d rayOrigin = new Vec3d(0D, 1.27D, 0D);
        Vec3d slightFlickEnd = new Vec3d(0.9D, 1.27D, 6D);
        Vec3d dodgedEnd = new Vec3d(3D, 1.27D, 6D);

        check(actorBox.raycast(rayOrigin, slightFlickEnd).isEmpty(),
            "Strict 0-margin box misses slight sub-tick mouse flick ray");
        check(AttackActionClip.raycastExpandedBox(actorBox, rayOrigin, slightFlickEnd, 36D, AttackActionClip.ACTOR_HIT_MARGIN) > 0D,
            "Forgiving actor raycast hits within ACTOR_HIT_MARGIN on slight sub-tick flick");
        check(AttackActionClip.raycastExpandedBox(actorBox, rayOrigin, dodgedEnd, 36D, AttackActionClip.ACTOR_HIT_MARGIN) < 0D,
            "Forgiving actor raycast still misses when target replay dodges or moves away");

        /* Legacy ChatActionClip is unified into POV ChatHistoryRenderer */
        Clips legacyActions = new Clips("legacy", new ClipFactory());
        ChatActionClip legacyChat = new ChatActionClip();

        legacyChat.tick.set(15);
        legacyChat.message.set("Legacy hello");
        legacyActions.addClip(legacyChat);

        List<ChatHistoryRenderer.ChatEntry> entries = new ArrayList<>();

        ChatHistoryRenderer.collectFromLegacyClips(legacyActions, 20F, entries);

        check(entries.stream().anyMatch((e) -> "Legacy hello".equals(e.text()) && e.emitTick() == 15F),
            "ChatHistoryRenderer collects legacy ChatActionClip messages from replay.actions");

        /* DamageActionClip preserves attackerName across copy/serialization */
        DamageActionClip namedDamage = new DamageActionClip();

        namedDamage.damage.set(5F);
        namedDamage.attackerName.set("ReplayTwo");

        DamageActionClip copiedDamage = (DamageActionClip) namedDamage.copy();

        check("ReplayTwo".equals(copiedDamage.attackerName.get()),
            "DamageActionClip preserves attackerName across copy");

        /* PovClip cursorX / cursorY keyframes serialize and evaluate per-tick */
        PovClip cursorClip = new PovClip();

        cursorClip.cursorX.set(12F);
        cursorClip.cursorY.set(-8F);
        cursorClip.cursorXKeyframes.insert(0F, 10F);
        cursorClip.cursorXKeyframes.insert(10F, 50F);
        cursorClip.cursorYKeyframes.insert(0F, -5F);
        cursorClip.cursorYKeyframes.insert(10F, 25F);

        PovClip restoredCursorClip = new PovClip();

        restoredCursorClip.fromData(cursorClip.toData());

        check(Math.abs(restoredCursorClip.getEffectiveCursorX(0F) - 10F) < 0.001F
            && Math.abs(restoredCursorClip.getEffectiveCursorX(10F) - 50F) < 0.001F,
            "PovClip cursorXKeyframes round-trip and evaluate per-tick");
        check(Math.abs(restoredCursorClip.getEffectiveCursorY(0F) - (-5F)) < 0.001F
            && Math.abs(restoredCursorClip.getEffectiveCursorY(10F) - 25F) < 0.001F,
            "PovClip cursorYKeyframes round-trip and evaluate per-tick");

        /* Eat/drink right-click spam: 1-tick taps stay 1 tick, no chew sound before tick 8, no burp before tick 32 */
        check(CharacterItemUse.resolveClipWindow(1, 0, 32F) == 1F,
            "1-tick recorded UseItemActionClip tap stays 1 tick instead of expanding to 32-tick full eat");
        check(CharacterItemUse.resolveClipWindow(5, 0, 32F) == 5F,
            "5-tick cancelled UseItemActionClip keeps its 5-tick duration");
        check(CharacterItemUse.resolveClipWindow(32, 0, 32F) == 32F,
            "Full 32-tick UseItemActionClip keeps its 32-tick duration");
        check(CharacterItemUse.resolveClipWindow(100, 40, 32F) == 32F,
            "Frequency-repeating UseItemActionClip bounds each fire window by naturalWindow");

        for (int t = 0; t <= 7; t++)
        {
            check(!ItemUseEffects.shouldEmitConsumptionStep(t, 32),
                "No chew/drink sound emitted during initial 0..7 tick threshold at elapsed=" + t);
        }

        check(ItemUseEffects.shouldEmitConsumptionStep(8, 32)
            && ItemUseEffects.shouldEmitConsumptionStep(12, 32)
            && ItemUseEffects.shouldEmitConsumptionStep(28, 32)
            && !ItemUseEffects.shouldEmitConsumptionStep(9, 32),
            "Chew/drink sound emits every 4 ticks starting at elapsed=8 for 32-tick food/drink");

        check(!ItemUseEffects.shouldEmitEatFinish(UseAction.EAT, 0F, 32, false),
            "1-tick right-click tap does not emit eat finish burst or burp");
        check(!ItemUseEffects.shouldEmitEatFinish(UseAction.EAT, 4F, 32, false),
            "5-tick cancelled eat does not emit eat finish burst or burp");
        check(!ItemUseEffects.shouldEmitEatFinish(UseAction.EAT, 14F, 32, false),
            "15-tick cancelled eat does not emit eat finish burst or burp");
        check(!ItemUseEffects.shouldEmitEatFinish(UseAction.EAT, 31F, 32, true),
            "Continuing use does not emit premature eat finish burst or burp");
        check(ItemUseEffects.shouldEmitEatFinish(UseAction.EAT, 31F, 32, false),
            "Completed 32-tick eat (beforeElapsed=31) emits finish burst and burp");
        check(!ItemUseEffects.shouldEmitEatFinish(UseAction.DRINK, 31F, 32, false),
            "Drink completion does not emit food burp");

        check(ActionRecorder.isSameTickSameHandUse(10, true, 10, true),
            "ActionRecorder detects duplicate same-tick same-hand UseItemActionClip");
        check(!ActionRecorder.isSameTickSameHandUse(10, true, 11, true),
            "ActionRecorder allows UseItemActionClip on a subsequent tick");
        check(!ActionRecorder.isSameTickSameHandUse(10, true, 10, false),
            "ActionRecorder allows distinct off-hand UseItemActionClip on the same tick");

        /* ActorEntity death message formatting avoids self-kill when victim and attacker share default entity name */
        check("Buna Temdy was shot by Shooter".equals(
            ActionPlayer.formatActorDeathMessage("Actor was shot by Actor", "Actor", "Buna Temdy", "Actor", "Shooter")),
            "ActionPlayer.formatActorDeathMessage replaces victim first and attacker last without self-kill collision");
        check("Buna Temdy was shot by Shooter".equals(
            ActionPlayer.formatActorDeathMessage("Buna Temdy was shot by Player678", "Actor", "Buna Temdy", "Player678", "Shooter")),
            "ActionPlayer.formatActorDeathMessage replaces recording player attacker name with recording replay name");
        check("".equals(ActionPlayer.resolveActorName("", "player/steve")),
            "ActionPlayer.resolveActorName ignores raw model path fallback when nameTag and label are empty");
        /* Issue #100: POV block-breaking cracks + Separate/World layer toggle */
        BreakBlockActionClip breakClip = new BreakBlockActionClip();

        check(breakClip.isClient(), "BreakBlockActionClip runs on client for deterministic scrub/playback cracks");

        int breakerA = BreakBlockActionClip.computeBreakerId(0, 10, 64, -5);
        int breakerA2 = BreakBlockActionClip.computeBreakerId(0, 10, 64, -5);
        int breakerB = BreakBlockActionClip.computeBreakerId(1, 10, 64, -5);

        check(breakerA < 0 && breakerB < 0, "BreakBlockActionClip breaker IDs are negative and never collide with local player ID");
        check(breakerA == breakerA2, "BreakBlockActionClip breaker ID is deterministic");
        check(breakerA != breakerB, "Distinct replays produce distinct breaker IDs");
        check(BreakBlockActionClip.clampProgress(-5) == -1 && BreakBlockActionClip.clampProgress(0) == 0
            && BreakBlockActionClip.clampProgress(9) == 9 && BreakBlockActionClip.clampProgress(15) == 9,
            "BreakBlockActionClip clamps crack stages to -1..9");

        float sepStd = PovHandDepthManager.computePreparedDepth(0.5F, 0.3F, false, false, false);
        float sepIris = PovHandDepthManager.computePreparedDepth(0.5F, 0.3F, false, false, true);
        float worldStd = PovHandDepthManager.computePreparedDepth(0.5F, 0.3F, true, true, false);
        float worldIris = PovHandDepthManager.computePreparedDepth(0.5F, 0.3F, true, true, true);
        float expectedWorldIris = PovHandDepthManager.IRIS_DEPTH_MIN + 0.3F * PovHandDepthManager.IRIS_DEPTH_RANGE;

        check(Math.abs(sepStd - 1.0F) < 0.0001F, "Separate POV layer clears standard depth to 1.0F");
        check(Math.abs(sepIris - 1.0F) < 0.0001F, "Separate POV layer clears Iris depth to far plane (1.0F)");
        check(Math.abs(worldStd - 0.3F) < 0.0001F, "World integrated POV layer preserves post-replay depth in standard pass");
        check(Math.abs(worldIris - expectedWorldIris) < 0.0001F, "World integrated POV layer compresses post-replay depth in Iris pass");

        RecordedHandData layerHand = new RecordedHandData();

        check(UIPovClip.isWorldLayerEnabled(layerHand, 10F), "Default POV hand layer is World Layer (ON)");
        HandState defaultHandState = HandSampler.sample(new CharacterKeyframes("pov_default_layer"), 10F);
        check(defaultHandState.worldInteraction && defaultHandState.replayInteraction,
            "HandSampler defaults worldInteraction and replayInteraction to true when empty");
        UIPovClip.applyWorldLayer(layerHand, 10F, false, false);
        check(!UIPovClip.isWorldLayerEnabled(layerHand, 10F), "Disabling World Layer (non-auto) inserts (0F, false)");
        UIPovClip.applyWorldLayer(layerHand, 10F, true, false);
        check(UIPovClip.isWorldLayerEnabled(layerHand, 10F) && layerHand.worldInteraction.isEmpty() && layerHand.replayInteraction.isEmpty(),
            "Enabling World Layer (non-auto) clears channels to default ON");
        UIPovClip.applyWorldLayer(layerHand, 10F, false, true);
        check(!UIPovClip.isWorldLayerEnabled(layerHand, 10F), "Disabling World Layer keyframes Separate Layer at current tick");

        /* Issue #119: PovItemTooltipTracker deterministic dwell & 16x16 hit-testing */
        PovItemTooltipTracker tooltipTracker = new PovItemTooltipTracker();

        check(!tooltipTracker.update("chest", 0, "minecraft:diamond|1|Diamond", false, 0F), "Initial hover does not show tooltip");
        check(!tooltipTracker.update("chest", 0, "minecraft:diamond|1|Diamond", false, 10F), "10 ticks dwell (<20) does not show tooltip");
        check(!tooltipTracker.update("chest", 0, "minecraft:diamond|1|Diamond", false, 19.5F), "19.5 ticks dwell (<20) does not show tooltip");
        check(tooltipTracker.update("chest", 0, "minecraft:diamond|1|Diamond", false, 20F), "20 ticks dwell shows tooltip");
        check(tooltipTracker.update("chest", 0, "minecraft:diamond|1|Diamond", false, 20F), "Repeated render on same tick keeps tooltip visible");
        check(!tooltipTracker.update("chest", 1, "minecraft:diamond|1|Diamond", false, 21F), "Slot change resets dwell timer");
        check(!tooltipTracker.update("chest", 1, "", false, 22F), "Empty stack resets dwell timer");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 30F), "New slot starts dwell at 30F");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 40F), "10 ticks dwell on apple (<20)");
        check(tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 50F), "20 ticks dwell on apple shows tooltip");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", true, 51F), "Held cursor item suppresses tooltip and resets dwell");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 52F), "Restarting after held item clears dwell");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 62F), "10 ticks dwell after held item");
        check(tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 72F), "20 ticks dwell after held item shows tooltip");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 70F), "Backward scrub resets dwell timer");
        check(!tooltipTracker.update("chest", 2, "minecraft:apple|1|Apple", false, 100F), "Discontinuous forward jump resets dwell timer");

        check(PovItemTooltipTracker.isInsideSlot(10, 20, 10F, 20F), "Top-left corner is inside 16x16 slot");
        check(PovItemTooltipTracker.isInsideSlot(10, 20, 25.9F, 35.9F), "Bottom-right interior is inside 16x16 slot");
        check(!PovItemTooltipTracker.isInsideSlot(10, 20, 26F, 20F), "Right boundary is outside 16x16 slot");
        check(!PovItemTooltipTracker.isInsideSlot(10, 20, 10F, 36F), "Bottom boundary is outside 16x16 slot");
        /* Issue #108: POV Item Pose 3D Gizmo virtual bone resolution & matrix evaluation */
        check(PovBodyPartGizmoDrag.isItemPoseBone(HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM),
            "PovBodyPartGizmoDrag recognizes main_hand_item virtual bone");
        check(PovBodyPartGizmoDrag.isItemPoseBone(HandBoneUtils.VIRTUAL_OFF_HAND_ITEM),
            "PovBodyPartGizmoDrag recognizes off_hand_item virtual bone");
        check(!PovBodyPartGizmoDrag.isItemPoseBone("right_arm"),
            "PovBodyPartGizmoDrag does not classify arm bones as item pose bones");
        check(PovBodyPartGizmoDrag.resolveItemPoseHand(HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM) == Hand.MAIN_HAND,
            "resolveItemPoseHand maps main_hand_item to MAIN_HAND");
        check(PovBodyPartGizmoDrag.resolveItemPoseHand(HandBoneUtils.VIRTUAL_OFF_HAND_ITEM) == Hand.OFF_HAND,
            "resolveItemPoseHand maps off_hand_item to OFF_HAND");
        check(PovBodyPartGizmoDrag.resolveItemPoseHand("right_arm") == null,
            "resolveItemPoseHand returns null for non-item bones");

        HandState itemGizmoState = new HandState();
        PoseTransform itemTransform = new PoseTransform();

        itemTransform.translate.set(4F, -8F, 12F);
        itemGizmoState.itemPose.transforms.put(HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM, itemTransform);

        Matrix4f itemBase = new Matrix4f().translation(1F, 2F, 3F);
        Matrix4f itemOrigin = PovBodyPartGizmoDrag.computeItemPoseMatrix(itemBase, itemGizmoState, Hand.MAIN_HAND, false);
        Matrix4f itemFull = PovBodyPartGizmoDrag.computeItemPoseMatrix(itemBase, itemGizmoState, Hand.MAIN_HAND, true);
        Vector3f originPos = itemOrigin.getTranslation(new Vector3f());
        Vector3f fullPos = itemFull.getTranslation(new Vector3f());

        check(Math.abs(originPos.x - 1F) < 0.001F && Math.abs(originPos.y - 2F) < 0.001F && Math.abs(originPos.z - 3F) < 0.001F,
            "computeItemPoseMatrix(ownFrame=false) preserves base hand-object origin");
        check(Math.abs(fullPos.x - 0.75F) < 0.001F && Math.abs(fullPos.y - 1.5F) < 0.001F && Math.abs(fullPos.z - 3.75F) < 0.001F,
            "computeItemPoseMatrix(ownFrame=true) applies itemPose virtual bone transform");
        check(PovHandPicking.shouldAllowGizmo(true, false), "PovHandPicking allows gizmo when active and not recording");
        check(!PovHandPicking.shouldAllowGizmo(true, true), "PovHandPicking hides gizmo during video recording/export");

    }


    private static boolean containsIdentity(List<KeyframeChannel<?>> channels, KeyframeChannel<?> target)
    {
        for (KeyframeChannel<?> channel : channels)
        {
            if (channel == target)
            {
                return true;
            }
        }

        return false;
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + message);
        }
    }
}
