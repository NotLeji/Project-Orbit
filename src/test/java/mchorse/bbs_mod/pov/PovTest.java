package mchorse.bbs_mod.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.forms.ModelForm;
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
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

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
        testPovCameraModeAndF4ClockAndProtection();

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
        ReplayKeyframes keyframes = new ReplayKeyframes("test_pov_keyframes");

        keyframes.hud.health.insert(0F, 14);
        keyframes.hand.mainArm.insert(0F, true);

        MapType data = (MapType) keyframes.toData();
        ReplayKeyframes loaded = new ReplayKeyframes("loaded");

        loaded.fromData(data);

        check(keyframes.get("hotbar_health") == keyframes.hud.health, "hotbar_health registered directly on ReplayKeyframes");
        check(keyframes.get("pov_hand_main_arm") == keyframes.hand.mainArm, "pov_hand_main_arm registered directly on ReplayKeyframes");
        check(keyframes.get("pov_base_form") == keyframes.hand.baseForm, "pov_base_form registered directly on ReplayKeyframes");
        check(loaded.hud.health.interpolate(0F) == 14, "ReplayKeyframes round-trips HUD health");
        check(loaded.hand.mainArm.interpolate(0F), "ReplayKeyframes round-trips Hand mainArm");

        try
        {
            check(Replay.class.getField("povEnabled").getType() == ValueBoolean.class, "Replay has povEnabled");
            check(Replay.class.getField("povHardcoreLook").getType() == ValueBoolean.class, "Replay has povHardcoreLook");
            check(Replay.class.getField("povCameraShake").getType() == ValueBoolean.class, "Replay has povCameraShake");
            check(Replay.class.getField("povActions").getType() == RecordedPovActions.class, "Replay has povActions");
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
        clip.hardcoreLook.set(true);
        clip.blockOutline.set(false);
        clip.fov.set(95F);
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
        check(!loaded.headLook.get() && loaded.hardcoreLook.get(), "PovClip look flags round-trip");
        check(loaded.perspective.get() == 2, "PovClip perspective round-trips");
        check(Math.abs(loaded.fov.get() - 95F) < 0.001F, "PovClip fov round-trips");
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

        PovClip migrated = PovCameraClips.createLegacyClip(legacyClips, 0, true, 120);

        check(migrated != null, "createLegacyClip creates PovClip");
        check(migrated.layer.get() == 10, "createLegacyClip places clip at topLayer + 1");
        check(migrated.duration.get() == 120, "createLegacyClip spans full duration");
        check(migrated.hardcoreLook.get(), "createLegacyClip carries hardcore_look flag");
        check(PovCameraClips.createLegacyClip(legacyClips, 0, false, 120) == null, "createLegacyClip skips when PovClip already exists");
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


    private static void testPovCameraModeAndF4ClockAndProtection()
    {
        check(UIFilmController.CAMERA_MODE_POV == 6, "CAMERA_MODE_POV is 6");
        check(UIFilmController.MODE_COUNT == 7, "MODE_COUNT is 7");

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


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + message);
        }
    }
}
