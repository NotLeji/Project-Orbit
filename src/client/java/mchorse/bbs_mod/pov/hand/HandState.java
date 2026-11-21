package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;

/**
 * Sampled first-person hand appearance, pose, depth interaction, and playback snapshot.
 */
public class HandState
{
    public boolean visible = true;
    public String model = "";
    public Link texture;
    public final Color color = Color.white();
    public final Color colorOverlay = new Color(1F, 1F, 1F, 0F);
    public final Transform cameraOffset = new Transform();
    public final Pose pose = new Pose();
    public final Pose itemPose = new Pose();
    public boolean rightHandVisible = true;
    public boolean leftHandVisible;
    public final PoseTransform rightPose = new PoseTransform();
    public final PoseTransform leftPose = new PoseTransform();
    public boolean mainArm;

    public boolean worldInteraction;
    public boolean replayInteraction;

    public float rightSwingProgress;
    public float leftSwingProgress;
    public float mainEquip = 1F;
    public float offEquip = 1F;
    public int activeHand;
    public ItemStack activeItem;
    public boolean showUseParticles = true;
    public int useTime;
    public float bobPhase;
    public float bobStrength;
    public float renderYaw;
    public float renderPitch;
    public float viewYaw;
    public float viewPitch;
    public float lagInfluence = 1F;

    public ItemStack mainHandItem;
    public ItemStack offHandItem;
}
