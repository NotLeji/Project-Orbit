package mchorse.bbs_mod.actions;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Applies block-entity NBT to a world position and marks the chunk for client sync
 * even when the underlying block state did not change (for example, sign text edits).
 */
public final class BlockEntitySync
{
    public static boolean applyAndSync(World world, BlockPos pos, BlockState state, NbtCompound nbt)
    {
        if (world == null || pos == null || state == null || nbt == null || nbt.isEmpty())
        {
            return false;
        }

        BlockEntity blockEntity = BlockEntity.createFromNbt(pos, state, nbt, world.getRegistryManager());

        if (blockEntity == null)
        {
            return false;
        }

        world.addBlockEntity(blockEntity);
        blockEntity.markDirty();

        if (world instanceof ServerWorld serverWorld)
        {
            serverWorld.getChunkManager().markForUpdate(pos);
        }

        return true;
    }


    private BlockEntitySync()
    {}
}
