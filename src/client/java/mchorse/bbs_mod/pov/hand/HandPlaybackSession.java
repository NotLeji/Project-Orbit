package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.UseAction;

/**
 * Active first-person item-use and deterministic tick-delta context during POV hand rendering.
 */
public class HandPlaybackSession
{
    private static boolean active;
    private static HandState currentState;
    private static int activeHand;
    private static ItemStack activeItem;
    private static int itemUseTimeLeft;
    private static float itemRenderTickDelta;


    /**
     * Begins a POV hand playback session for {@code state} at {@code exactTick}.
     */
    public static void begin(HandState state, float exactTick)
    {
        active = state != null;
        currentState = state;
        itemRenderTickDelta = exactTick - (float) Math.floor(exactTick);

        if (state == null || state.activeHand == 0 || state.activeItem == null || state.activeItem.isEmpty())
        {
            activeHand = 0;
            activeItem = null;
            itemUseTimeLeft = 0;

            return;
        }

        activeHand = state.activeHand;
        activeItem = state.activeItem;
        itemUseTimeLeft = computeTimeLeft(activeItem, state.useTime);
    }


    /**
     * Ends the current POV hand playback session.
     */
    public static void end()
    {
        active = false;
        currentState = null;
        activeHand = 0;
        activeItem = null;
        itemUseTimeLeft = 0;
        itemRenderTickDelta = 0F;
    }


    public static boolean isActive()
    {
        return active;
    }


    public static HandState getCurrentState()
    {
        return currentState;
    }


    public static Arm getMainArm()
    {
        return currentState != null && currentState.mainArm ? Arm.LEFT : Arm.RIGHT;
    }


    public static boolean isUsingItem()
    {
        return active && activeHand != 0 && activeItem != null && !activeItem.isEmpty();
    }


    public static Hand getActiveHand()
    {
        return activeHand == 2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
    }


    public static ItemStack getActiveItem()
    {
        return isUsingItem() ? activeItem : ItemStack.EMPTY;
    }


    /**
     * Returns {@code candidate} when it matches {@link #getActiveItem()} so vanilla identity checks pass.
     */
    public static ItemStack resolveIdentityActiveItem(ItemStack candidate)
    {
        if (!isUsingItem())
        {
            return ItemStack.EMPTY;
        }

        if (candidate != null && !candidate.isEmpty() && ItemStack.areItemsAndComponentsEqual(candidate, activeItem))
        {
            return candidate;
        }

        return activeItem;
    }


    public static ItemStack getActiveItemOrNull()
    {
        return isUsingItem() ? activeItem : null;
    }


    public static int getItemUseTimeLeft()
    {
        return isUsingItem() ? itemUseTimeLeft : 0;
    }


    public static float getItemRenderTickDelta()
    {
        return itemRenderTickDelta;
    }


    /**
     * Returns the swing progress for {@code hand}, suppressing rejected consume swings
     * when {@code activeHand == 0}.
     */
    public static float getEffectiveSwingProgress(HandState state, Hand hand)
    {
        if (state == null)
        {
            return 0F;
        }

        boolean rightHand = (hand == Hand.MAIN_HAND) != state.mainArm;
        float swing = rightHand ? state.rightSwingProgress : state.leftSwingProgress;

        if (state.activeHand == 0 && state.activeItem != null && !state.activeItem.isEmpty())
        {
            if (shouldSuppressConsumeSwing(state.activeHand, ItemUsePose.useActionOf(state.activeItem)))
            {
                return 0F;
            }
        }

        return swing;
    }


    /**
     * Returns whether a consume animation swing should be suppressed because {@code activeHand == 0}.
     */
    public static boolean shouldSuppressConsumeSwing(int handState, UseAction action)
    {
        return handState == 0 && (action == UseAction.EAT || action == UseAction.DRINK);
    }


    /**
     * Computes remaining vanilla item-use ticks from {@code maxUseTime} and elapsed {@code useTime}.
     */
    public static int computeTimeLeft(int maxUseTime, int useTime)
    {
        return Math.max(0, maxUseTime - Math.max(0, useTime) - 1);
    }


    private static int computeTimeLeft(ItemStack stack, int useTime)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        LivingEntity player = client == null ? null : client.player;
        int maxUse = ItemUsePose.maxUseTime(stack, player);

        return computeTimeLeft(maxUse, useTime);
    }
}
