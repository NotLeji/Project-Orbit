package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.values.ValueBlockHitResult;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;

public class InteractBlockActionClip extends ActionClip
{
    public final ValueBlockHitResult hit = new ValueBlockHitResult("hit");
    public final ValueBoolean hand = new ValueBoolean("hand", true);

    public InteractBlockActionClip()
    {
        super();

        this.add(this.hit);
        this.add(this.hand);
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        super.shift(dx, dy, dz);

        this.hit.shift(dx, dy, dz);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Project film, Character replay, int tick)
    {
        this.applyPositionRotation(player, replay, tick);

        Hand hand = this.hand.get() ? Hand.MAIN_HAND : Hand.OFF_HAND;
        BlockHitResult result = this.hit.getHitResult();
        BlockState state = player.getWorld().getBlockState(result.getBlockPos());
        ItemStack stack = player.getStackInHand(hand);
        ItemActionResult itemResult = state.onUseWithItem(stack, player.getWorld(), player, hand, result);
        boolean defaultUsed = itemResult == ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == Hand.MAIN_HAND;

        if (defaultUsed)
        {
            state.onUse(player.getWorld(), player, result);
        }

        BBSLog.info(
            "ACTION", "INTERACT_BLOCK",
            "pos", result.getBlockPos().toShortString(),
            "block", Registries.BLOCK.getId(state.getBlock()),
            "hand", hand.name(),
            "item", Registries.ITEM.getId(stack.getItem()),
            "itemResult", itemResult.name(),
            "defaultUsed", defaultUsed
        );
    }

    /**
     * A container the interaction opened stays open for as long as the clip is
     * long (LUCKYWAY) - the recorder grew it for exactly as long as the player
     * kept the screen up. A clip of a single tick is a tap, a button or a door,
     * and holds nothing open.
     */
    @Override
    public void applyRange(LivingEntity actor, SuperFakePlayer player, Project film, Character replay, int tick)
    {
        if (this.duration.get() > 1)
        {
            player.wantLidOpen(this.hit.getBlockPos());
        }
    }

    @Override
    protected Clip create()
    {
        return new InteractBlockActionClip();
    }
}