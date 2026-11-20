package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

/**
 * Applies virtual {@code "Main Hand Item"} and {@code "Off Hand Item"} pose transforms
 * from {@code pov_hand_item_pose} onto the active held-item {@link MatrixStack}.
 */
public class PovItemPose
{
    /**
     * Returns the virtual bone name for {@code hand}.
     */
    public static String getVirtualBone(Hand hand)
    {
        return hand == Hand.OFF_HAND ? HandBoneUtils.VIRTUAL_OFF_HAND_ITEM : HandBoneUtils.VIRTUAL_MAIN_HAND_ITEM;
    }


    /**
     * Returns whether the virtual item bone for {@code hand} is visible.
     */
    public static boolean isVisible(HandState state, Hand hand)
    {
        if (state == null)
        {
            return true;
        }

        PoseTransform transform = state.itemPose.get(getVirtualBone(hand));

        return transform == null || transform.visible;
    }


    /**
     * Applies {@code pov_hand_item_pose} virtual bone transform onto {@code stack}
     * using {@code translate(-x/16, y/16, z/16) * rotate * scale}.
     */
    public static void apply(MatrixStack stack, HandState state, Hand hand)
    {
        if (stack == null || state == null)
        {
            return;
        }

        PoseTransform transform = state.itemPose.get(getVirtualBone(hand));

        if (transform == null)
        {
            return;
        }

        stack.translate(-transform.translate.x / 16F, transform.translate.y / 16F, transform.translate.z / 16F);
        stack.multiply(transform.createRotation());
        MatrixStackUtils.scaleStack(stack, transform.scale.x, transform.scale.y, transform.scale.z);
    }
}
