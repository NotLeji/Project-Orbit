package mchorse.bbs_mod.pov.data;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;

import java.util.Set;

/**
 * Container of first-person hand appearance, pose, bodypart tracks, and playback channels.
 */
public class RecordedHandData extends ValueGroup
{
    private static final Set<String> AUTHORED_CHANNELS = Set.of(
        "hotbar_layout",
        "hotbar_visible",
        "hotbar_status_bars_visible",
        "hotbar_crosshair",
        "hotbar_absorption_flash",
        "pov_hand_visible",
        "pov_hand_model",
        "pov_hand_texture",
        "pov_hand_color",
        "pov_hand_camera_offset",
        "pov_hand_pose",
        "pov_hand_item_pose",
        "pov_hand_right_hand_visible",
        "pov_hand_left_hand_visible",
        "pov_hand_right_pose",
        "pov_hand_left_pose",
        "pov_hand_main_arm"
    );

    public final ValueForm baseForm = new ValueForm("pov_base_form");
    public final FormProperties handPoseTracks = new FormProperties("pov_hand_pose_tracks");
    public final FormProperties bodypartTracks = new FormProperties("pov_bodypart_tracks");
    public final ValueStringKeys disabledTracks;

    /* Authored channels */
    public final KeyframeChannel<Boolean> visible = new KeyframeChannel<>("pov_hand_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<String> model = new KeyframeChannel<>("pov_hand_model", KeyframeFactories.STRING);
    public final KeyframeChannel<Link> texture = new KeyframeChannel<>("pov_hand_texture", KeyframeFactories.LINK);
    public final KeyframeChannel<Color> color = new KeyframeChannel<>("pov_hand_color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Transform> cameraOffset = new KeyframeChannel<>("pov_hand_camera_offset", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Pose> pose = new KeyframeChannel<>("pov_hand_pose", KeyframeFactories.POSE);
    public final KeyframeChannel<Pose> itemPose = new KeyframeChannel<>("pov_hand_item_pose", KeyframeFactories.POSE);
    public final KeyframeChannel<Boolean> rightHandVisible = new KeyframeChannel<>("pov_hand_right_hand_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> leftHandVisible = new KeyframeChannel<>("pov_hand_left_hand_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<PoseTransform> rightPose = new KeyframeChannel<>("pov_hand_right_pose", KeyframeFactories.POSE_TRANSFORM);
    public final KeyframeChannel<PoseTransform> leftPose = new KeyframeChannel<>("pov_hand_left_pose", KeyframeFactories.POSE_TRANSFORM);
    public final KeyframeChannel<Boolean> mainArm = new KeyframeChannel<>("pov_hand_main_arm", KeyframeFactories.BOOLEAN);

    /* Non-authored config channels */
    public final KeyframeChannel<Color> colorOverlay = new KeyframeChannel<>("pov_hand_color_overlay", KeyframeFactories.COLOR);
    public final KeyframeChannel<Boolean> worldInteraction = new KeyframeChannel<>("pov_hand_world_interaction", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> replayInteraction = new KeyframeChannel<>("pov_hand_replay_interaction", KeyframeFactories.BOOLEAN);

    /* Recorded playback channels */
    public final KeyframeChannel<Float> rightSwingProgress = new KeyframeChannel<>("pov_hand_right_swing_progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> leftSwingProgress = new KeyframeChannel<>("pov_hand_left_swing_progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> mainEquip = new KeyframeChannel<>("pov_hand_main_equip", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offEquip = new KeyframeChannel<>("pov_hand_off_equip", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> activeHand = new KeyframeChannel<>("pov_hand_active_hand", KeyframeFactories.INTEGER);
    public final KeyframeChannel<ItemStack> activeItem = new KeyframeChannel<>("pov_hand_active_item", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<Boolean> showUseParticles = new KeyframeChannel<>("pov_hand_show_use_particles", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> useTime = new KeyframeChannel<>("pov_hand_use_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> bobPhase = new KeyframeChannel<>("pov_hand_bob_phase", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> bobStrength = new KeyframeChannel<>("pov_hand_bob_strength", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> renderYaw = new KeyframeChannel<>("pov_hand_render_yaw", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> renderPitch = new KeyframeChannel<>("pov_hand_render_pitch", KeyframeFactories.FLOAT);


    /**
     * Returns whether {@code id} is one of the 17 authored HUD/Hand channels preserved on full record.
     */
    public static boolean isAuthoredChannel(String id)
    {
        return id != null && AUTHORED_CHANNELS.contains(id);
    }


    public RecordedHandData()
    {
        this(new ValueStringKeys("pov_disabled_tracks"));
    }


    public RecordedHandData(ValueStringKeys sharedDisabledTracks)
    {
        super("pov_hand");

        this.disabledTracks = sharedDisabledTracks;

        this.add(this.baseForm);
        this.add(this.handPoseTracks);
        this.add(this.bodypartTracks);
        this.add(this.disabledTracks);

        this.add(this.visible);
        this.add(this.model);
        this.add(this.texture);
        this.add(this.color);
        this.add(this.cameraOffset);
        this.add(this.pose);
        this.add(this.itemPose);
        this.add(this.rightHandVisible);
        this.add(this.leftHandVisible);
        this.add(this.rightPose);
        this.add(this.leftPose);
        this.add(this.mainArm);

        this.add(this.colorOverlay);
        this.add(this.worldInteraction);
        this.add(this.replayInteraction);

        this.add(this.rightSwingProgress);
        this.add(this.leftSwingProgress);
        this.add(this.mainEquip);
        this.add(this.offEquip);
        this.add(this.activeHand);
        this.add(this.activeItem);
        this.add(this.showUseParticles);
        this.add(this.useTime);
        this.add(this.bobPhase);
        this.add(this.bobStrength);
        this.add(this.renderYaw);
        this.add(this.renderPitch);
    }


    /**
     * Registers all hand channels and properties directly on a parent {@link ValueGroup}.
     */
    public void registerInto(ValueGroup target)
    {
        for (BaseValue value : this.getAll())
        {
            target.add(value);
        }
    }


    /**
     * Shifts nested form property tracks alongside keyframe channels.
     */
    public void shiftProperties(float tick)
    {
        this.handPoseTracks.shift(tick);
        this.bodypartTracks.shift(tick);
    }
}
