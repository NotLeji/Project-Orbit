package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.hand.HandPlaybackSession;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.UseAction;

import java.util.List;

/**
 * Captures deduplicated first-person hand playback channels: arm-split swing progress,
 * consume-swing rejection suppression, 4-tick spyglass equip clamp ({@code 0F}),
 * inverted equip lowering ({@code 1F - equipProgress}), active item use, bobbing phase/strength,
 * and lagged render yaw/pitch.
 */
public class HandRecorder
{
    private static final int SPYGLASS_COOLDOWN_TICKS = 4;

    private boolean initialized;
    private int startTick = -1;

    private int mainSpyglassCooldown;
    private int offSpyglassCooldown;
    private boolean wasConsumingMainOrOff;


    /**
     * Returns whether a swing on {@code preferredHand} maps to the visual right arm
     * given {@code mainArm}.
     */
    public static boolean isSwingRightArm(Arm mainArm, Hand preferredHand)
    {
        boolean mainIsLeft = mainArm == Arm.LEFT;

        return (preferredHand == Hand.MAIN_HAND) != mainIsLeft;
    }


    /**
     * Inserts pre-compression end-hold keyframes at {@code endTick} on all recorded hand
     * playback channels while leaving authored channels untouched.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecordingEndKeyframes(ReplayKeyframes keyframes, int endTick)
    {
        if (keyframes == null)
        {
            return;
        }

        RecordedHandData hand = keyframes.hand;

        insertEndHold(hand.rightSwingProgress, endTick, false);
        insertEndHold(hand.leftSwingProgress, endTick, false);
        insertEndHold(hand.mainEquip, endTick, false);
        insertEndHold(hand.offEquip, endTick, false);
        insertEndHold(hand.activeHand, endTick, true);
        insertEndHold(hand.activeItem, endTick, true);
        insertEndHold(hand.showUseParticles, endTick, true);
        insertEndHold(hand.useTime, endTick, true);
        insertEndHold(hand.bobPhase, endTick, false);
        insertEndHold(hand.bobStrength, endTick, false);
        insertEndHold(hand.renderYaw, endTick, false);
        insertEndHold(hand.renderPitch, endTick, false);
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void insertEndHold(KeyframeChannel channel, int endTick, boolean constantInterp)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        List<Keyframe> list = channel.getKeyframes();
        Keyframe last = list.get(list.size() - 1);

        if (last.getTick() >= endTick - 0.0001F)
        {
            return;
        }

        Object copied = channel.getFactory().copy(last.getValue());

        if (constantInterp)
        {
            PovActionClip.constant(channel, (float) endTick, copied);
        }
        else
        {
            PovActionClip.linear(channel, (float) endTick, copied);
        }
    }


    /**
     * Captures live first-person hand state at {@code tick}.
     */
    public void capture(MinecraftClient mc, ClientPlayerEntity player, ReplayKeyframes keyframes, int tick)
    {
        if (mc == null || player == null || keyframes == null)
        {
            return;
        }

        Arm mainArm = player.getMainArm();
        boolean mainIsLeft = mainArm == Arm.LEFT;
        int activeHand = 0;
        ItemStack activeItem = ItemStack.EMPTY;
        int useTime = 0;
        boolean showUseParticles = true;

        if (player.isUsingItem())
        {
            activeHand = player.getActiveHand() == Hand.MAIN_HAND ? 1 : 2;
            ItemStack currentActive = player.getActiveItem();

            activeItem = currentActive == null || currentActive.isEmpty() ? ItemStack.EMPTY : currentActive.copy();
            useTime = Math.max(0, player.getItemUseTime());

            UseAction action = activeItem.isEmpty() ? UseAction.NONE : activeItem.getUseAction();

            showUseParticles = action == UseAction.EAT || action == UseAction.DRINK;
            this.wasConsumingMainOrOff = showUseParticles;
        }

        float rawSwing = player.handSwinging || player.handSwingProgress > 0F
            ? MathUtils.clamp(player.getHandSwingProgress(1F), 0F, 1F)
            : 0F;

        if (activeHand == 0 && rawSwing > 0F)
        {
            ItemStack preferredStack = player.getStackInHand(player.preferredHand == null ? Hand.MAIN_HAND : player.preferredHand);
            UseAction prefAction = preferredStack == null || preferredStack.isEmpty() ? UseAction.NONE : preferredStack.getUseAction();

            if (this.wasConsumingMainOrOff && HandPlaybackSession.shouldSuppressConsumeSwing(0, prefAction))
            {
                rawSwing = 0F;
            }
            else if (prefAction != UseAction.EAT && prefAction != UseAction.DRINK)
            {
                this.wasConsumingMainOrOff = false;
            }
        }
        else if (rawSwing <= 0F && activeHand == 0)
        {
            this.wasConsumingMainOrOff = false;
        }

        boolean swingRight = isSwingRightArm(mainArm, player.preferredHand == null ? Hand.MAIN_HAND : player.preferredHand);
        float rightSwing = swingRight ? rawSwing : 0F;
        float leftSwing = swingRight ? 0F : rawSwing;

        float mainEquipProgress = 1F;
        float offEquipProgress = 1F;

        if (mc.gameRenderer != null && mc.gameRenderer.firstPersonRenderer instanceof PovHandRenderer.HeldItemAccessor accessor)
        {
            mainEquipProgress = accessor.bbs$getEquipProgressMainHand();
            offEquipProgress = accessor.bbs$getEquipProgressOffHand();
        }

        float mainEquip = MathUtils.clamp(1F - mainEquipProgress, 0F, 1F);
        float offEquip = MathUtils.clamp(1F - offEquipProgress, 0F, 1F);

        this.recordValues(
            keyframes.hand,
            tick,
            mainIsLeft,
            rightSwing,
            leftSwing,
            mainEquip,
            offEquip,
            activeHand,
            activeItem,
            showUseParticles,
            useTime,
            player.horizontalSpeed,
            Math.max(0F, player.strideDistance),
            player.renderYaw,
            player.renderPitch
        );
    }


    /**
     * Records sampled hand values into {@code hand} with deduplication and spyglass equip clamping.
     */
    public void recordValues(
        RecordedHandData hand,
        int tick,
        boolean mainIsLeft,
        float rightSwing,
        float leftSwing,
        float mainEquip,
        float offEquip,
        int activeHand,
        ItemStack activeItem,
        boolean showUseParticles,
        int useTime,
        float bobPhase,
        float bobStrength,
        float renderYaw,
        float renderPitch
    )
    {
        if (hand == null)
        {
            return;
        }

        boolean first = !this.initialized;

        if (first)
        {
            this.initialized = true;
            this.startTick = tick;
        }

        ItemStack safeActiveItem = activeItem == null ? null : (activeItem.isEmpty() ? ItemStack.EMPTY : activeItem.copy());
        boolean isSpyglass = safeActiveItem != null && !safeActiveItem.isEmpty() && safeActiveItem.isOf(Items.SPYGLASS);

        this.recordValues(
            hand, tick, mainIsLeft, rightSwing, leftSwing, mainEquip, offEquip,
            activeHand, safeActiveItem, isSpyglass, showUseParticles, useTime,
            bobPhase, bobStrength, renderYaw, renderPitch
        );
    }


    /**
     * Records sampled hand values into {@code hand} with explicit {@code isSpyglass} flag
     * (safe for headless testing without Minecraft registry bootstrap).
     */
    public void recordValues(
        RecordedHandData hand,
        int tick,
        boolean mainIsLeft,
        float rightSwing,
        float leftSwing,
        float mainEquip,
        float offEquip,
        int activeHand,
        ItemStack safeActiveItem,
        boolean isSpyglass,
        boolean showUseParticles,
        int useTime,
        float bobPhase,
        float bobStrength,
        float renderYaw,
        float renderPitch
    )
    {
        if (hand == null)
        {
            return;
        }

        if (!this.initialized)
        {
            this.initialized = true;
            this.startTick = tick;
        }

        if (activeHand == 1 && isSpyglass)
        {
            this.mainSpyglassCooldown = SPYGLASS_COOLDOWN_TICKS;
        }
        else if (this.mainSpyglassCooldown > 0)
        {
            this.mainSpyglassCooldown -= 1;
        }

        if (activeHand == 2 && isSpyglass)
        {
            this.offSpyglassCooldown = SPYGLASS_COOLDOWN_TICKS;
        }
        else if (this.offSpyglassCooldown > 0)
        {
            this.offSpyglassCooldown -= 1;
        }

        float effectiveMainEquip = this.mainSpyglassCooldown > 0 ? 0F : MathUtils.clamp(mainEquip, 0F, 1F);
        float effectiveOffEquip = this.offSpyglassCooldown > 0 ? 0F : MathUtils.clamp(offEquip, 0F, 1F);

        /* Record every tick so idle plateaus keep their end-of-plateau keyframe
         * and linear playback never creeps slowly across silent gaps. */
        PovActionClip.constant(hand.mainArm, (float) tick, mainIsLeft);
        PovActionClip.linear(hand.rightSwingProgress, (float) tick, rightSwing);
        PovActionClip.linear(hand.leftSwingProgress, (float) tick, leftSwing);
        PovActionClip.linear(hand.mainEquip, (float) tick, effectiveMainEquip);
        PovActionClip.linear(hand.offEquip, (float) tick, effectiveOffEquip);
        PovActionClip.constant(hand.activeHand, (float) tick, activeHand);

        if (safeActiveItem != null)
        {
            PovActionClip.constant(hand.activeItem, (float) tick, safeActiveItem);
        }

        PovActionClip.constant(hand.showUseParticles, (float) tick, showUseParticles);
        PovActionClip.constant(hand.useTime, (float) tick, useTime);
        PovActionClip.linear(hand.bobPhase, (float) tick, bobPhase);
        PovActionClip.linear(hand.bobStrength, (float) tick, bobStrength);
        PovActionClip.linear(hand.renderYaw, (float) tick, renderYaw);
        PovActionClip.linear(hand.renderPitch, (float) tick, renderPitch);
    }


    /**
     * Ensures end recording bounds on hand playback channels at {@code endTick}.
     */
    public void ensureEndRecordingBounds(ReplayKeyframes keyframes, int endTick)
    {
        addRecordingEndKeyframes(keyframes, endTick);
    }
}
