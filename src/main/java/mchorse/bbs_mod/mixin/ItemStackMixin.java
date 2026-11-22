package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.item.UseBlockItemActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class ItemStackMixin
{
    @Unique
    private static final ThreadLocal<ItemStack> BBS_PRE_USE_STACK = new ThreadLocal<>();


    @Inject(method = "use", at = @At("HEAD"))
    public void onUseHead(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> info)
    {
        if (user instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            BBS_PRE_USE_STACK.set(user.getStackInHand(hand).copy());
        }
    }


    @Inject(method = "use", at = @At("RETURN"))
    public void onUseReturn(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> info)
    {
        if (user instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            ItemStack usedStack = BBS_PRE_USE_STACK.get();

            BBS_PRE_USE_STACK.remove();

            TypedActionResult<ItemStack> result = info.getReturnValue();

            if (usedStack != null && result != null && result.getResult().isAccepted())
            {
                BBSMod.getActions().addAction(player, () ->
                {
                    UseItemActionClip clip = new UseItemActionClip();

                    clip.itemStack.set(usedStack);
                    clip.hand.set(hand == Hand.MAIN_HAND);

                    return clip;
                });
            }
        }
    }


    @Inject(method = "useOnBlock", at = @At("HEAD"))
    public void onUseOnBlockHead(ItemUsageContext context, CallbackInfoReturnable<ActionResult> info)
    {
        if (context.getPlayer() instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            BBS_PRE_USE_STACK.set(context.getStack().copy());
        }
    }


    @Inject(method = "useOnBlock", at = @At("RETURN"))
    public void onUseOnBlockReturn(ItemUsageContext context, CallbackInfoReturnable<ActionResult> info)
    {
        if (context.getPlayer() instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            ItemStack usedStack = BBS_PRE_USE_STACK.get();

            BBS_PRE_USE_STACK.remove();

            ActionResult result = info.getReturnValue();

            if (usedStack != null && result != null && result.isAccepted())
            {
                BBSMod.getActions().addAction(player, () ->
                {
                    UseBlockItemActionClip clip = new UseBlockItemActionClip();

                    clip.hit.setHitResult(context);
                    clip.itemStack.set(usedStack);
                    clip.hand.set(context.getHand() == Hand.MAIN_HAND);

                    return clip;
                });
            }
        }
    }
}