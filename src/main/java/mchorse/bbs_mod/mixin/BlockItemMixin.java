package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public class BlockItemMixin
{
    @Unique
    private static final ThreadLocal<PlaceBlockActionClip> PENDING_CLIP = new ThreadLocal<>();


    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;Lnet/minecraft/block/BlockState;)Z", at = @At("HEAD"))
    public void onPlace(ItemPlacementContext context, BlockState state, CallbackInfoReturnable<Boolean> info)
    {
        if (context.getPlayer() instanceof ServerPlayerEntity player)
        {
            BBSMod.getActions().addAction(player, () ->
            {
                PlaceBlockActionClip clip = new PlaceBlockActionClip();
                BlockPos pos = context.getBlockPos();

                clip.x.set(pos.getX());
                clip.y.set(pos.getY());
                clip.z.set(pos.getZ());
                clip.state.set(state);

                PENDING_CLIP.set(clip);

                return clip;
            });
        }
    }


    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;", at = @At("RETURN"))
    public void onPlaceReturn(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> info)
    {
        PlaceBlockActionClip clip = PENDING_CLIP.get();

        PENDING_CLIP.remove();

        if (clip == null)
        {
            return;
        }

        BlockPos pos = new BlockPos(clip.x.get(), clip.y.get(), clip.z.get());
        ActionResult result = info.getReturnValue();

        if (result == null || !result.isAccepted())
        {
            BBSLog.warn(
                "ACTION", "REC_PLACE_DROP",
                "pos", pos.toShortString(),
                "block", Registries.BLOCK.getId(clip.state.get().getBlock()),
                "result", result == null ? "null" : result.name()
            );

            return;
        }

        World world = context.getWorld();
        BlockEntity blockEntity = world.getBlockEntity(pos);

        if (blockEntity != null)
        {
            clip.setBlockEntityNbt(blockEntity.createNbtWithIdentifyingData(world.getRegistryManager()));
            BBSLog.info(
                "ACTION", "REC_PLACE_BE",
                "pos", pos.toShortString(),
                "block", Registries.BLOCK.getId(clip.state.get().getBlock()),
                "result", result.name(),
                "hasBe", true
            );
        }
    }
}