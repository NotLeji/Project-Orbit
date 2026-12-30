package mchorse.bbs_mod.mixin;

import com.mojang.brigadier.ParseResults;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.BlockEntitySync;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.c2s.play.UpdateSignC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.filter.FilteredMessage;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ServerPlayNetworkHandler.class)
public class ServerPlayNetworkHandlerMixin
{
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "parse", at = @At("HEAD"))
    public void onParse(String command, CallbackInfoReturnable<ParseResults<ServerCommandSource>> info)
    {
        BBSMod.getActions().addAction(this.player, () ->
        {
            CommandActionClip clip = new CommandActionClip();

            clip.command.set(command);

            return clip;
        });
    }

    @Redirect(method = "onPlayerInteractBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerPlayerInteractionManager;interactBlock(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/Hand;Lnet/minecraft/util/hit/BlockHitResult;)Lnet/minecraft/util/ActionResult;"))
    private ActionResult redirectOnBlockInteract(ServerPlayerInteractionManager manager, ServerPlayerEntity player, World world, ItemStack stack, Hand hand, BlockHitResult hitResult)
    {
        boolean[] recorded = new boolean[1];

        BBSMod.getActions().addAction(this.player, () ->
        {
            InteractBlockActionClip clip = new InteractBlockActionClip();

            clip.hit.setHitResult(hitResult);
            clip.hand.set(hand == Hand.MAIN_HAND);
            recorded[0] = true;

            return clip;
        });

        ActionResult result = manager.interactBlock(player, world, stack, hand, hitResult);

        if (recorded[0])
        {
            BBSLog.info(
                "ACTION", "REC_INTERACT",
                "pos", hitResult.getBlockPos().toShortString(),
                "hand", hand.name(),
                "item", Registries.ITEM.getId(stack.getItem()),
                "result", result.name()
            );
        }

        return result;
    }


    @Inject(method = "onSignUpdate", at = @At("HEAD"))
    private void onSignUpdateHead(UpdateSignC2SPacket packet, List<FilteredMessage> signText, CallbackInfo info)
    {
        if (BBSMod.getActions() == null || !BBSMod.getActions().isTracking())
        {
            return;
        }

        ServerWorld world = this.player.getServerWorld();
        BlockPos pos = packet.getPos();

        if (!world.isChunkLoaded(pos))
        {
            return;
        }

        BlockEntity blockEntity = world.getBlockEntity(pos);

        if (blockEntity instanceof SignBlockEntity sign)
        {
            BBSMod.getActions().changedBlock(world, pos, world.getBlockState(pos), sign.createNbtWithId(world.getRegistryManager()));
        }
    }


    @Inject(method = "onSignUpdate", at = @At("TAIL"))
    private void onSignUpdateTail(UpdateSignC2SPacket packet, List<FilteredMessage> signText, CallbackInfo info)
    {
        ServerWorld world = this.player.getServerWorld();
        BlockPos pos = packet.getPos();

        if (!world.isChunkLoaded(pos))
        {
            BBSLog.warn("ACTION", "SIGN_SYNC_SKIP", "pos", pos.toShortString(), "reason", "chunk_unloaded", "recorded", false);

            return;
        }

        BlockEntity blockEntity = world.getBlockEntity(pos);

        if (!(blockEntity instanceof SignBlockEntity))
        {
            BBSLog.warn("ACTION", "SIGN_SYNC_SKIP", "pos", pos.toShortString(), "reason", "not_sign_be", "recorded", false);

            return;
        }

        NbtCompound nbt = blockEntity.createNbtWithIdentifyingData(world.getRegistryManager());
        boolean[] recorded = new boolean[1];

        BBSMod.getActions().addAction(this.player, () ->
        {
            PlaceBlockActionClip clip = new PlaceBlockActionClip();

            clip.x.set(pos.getX());
            clip.y.set(pos.getY());
            clip.z.set(pos.getZ());
            clip.state.set(world.getBlockState(pos));
            clip.setBlockEntityNbt(nbt);
            recorded[0] = true;

            return clip;
        });

        BBSLog.info(
            "ACTION", "SIGN_SYNC",
            "pos", pos.toShortString(),
            "recorded", recorded[0],
            "nonEmptyLines", BlockEntitySync.countNonEmptySignLines(nbt)
        );
    }
}