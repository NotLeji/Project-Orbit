package mchorse.bbs_mod.actions;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * Applies block-entity NBT to a world position and marks the chunk for client sync
 * even when the underlying block state did not change (for example, sign text edits).
 */
public final class BlockEntitySync
{
    public static int countNonEmptySignLines(NbtCompound nbt)
    {
        if (nbt == null || nbt.isEmpty())
        {
            return 0;
        }

        return countSideLines(nbt, "front_text") + countSideLines(nbt, "back_text");
    }


    private static int countSideLines(NbtCompound nbt, String sideKey)
    {
        if (!nbt.contains(sideKey, NbtElement.COMPOUND_TYPE))
        {
            return 0;
        }

        NbtCompound side = nbt.getCompound(sideKey);

        if (!side.contains("messages", NbtElement.LIST_TYPE))
        {
            return 0;
        }

        NbtList messages = side.getList("messages", NbtElement.STRING_TYPE);
        int count = 0;

        for (int i = 0; i < messages.size(); i++)
        {
            String raw = messages.getString(i);

            if (raw != null && !raw.isEmpty() && !"\"\"".equals(raw) && !"{\"text\":\"\"}".equals(raw))
            {
                count += 1;
            }
        }

        return count;
    }


    public static boolean applyAndSync(World world, BlockPos pos, BlockState state, NbtCompound nbt)
    {
        if (world == null || pos == null || state == null || nbt == null || nbt.isEmpty())
        {
            return false;
        }

        BlockEntity target = null;
        BlockEntity existing = world.getBlockEntity(pos);
        Identifier nbtId = Identifier.tryParse(nbt.getString("id"));

        if (existing != null && nbtId != null && nbtId.equals(Registries.BLOCK_ENTITY_TYPE.getId(existing.getType())))
        {
            existing.read(nbt, world.getRegistryManager());
            target = existing;
        }
        else
        {
            BlockEntity created = BlockEntity.createFromNbt(pos, state, nbt, world.getRegistryManager());

            if (created != null)
            {
                world.addBlockEntity(created);
                target = created;
            }
        }

        if (target == null)
        {
            return false;
        }

        target.markDirty();
        world.updateListeners(pos, state, state, Block.NOTIFY_ALL);

        if (world instanceof ServerWorld serverWorld)
        {
            broadcastUpdatePacket(serverWorld, pos, target);
        }

        return true;
    }


    private static void broadcastUpdatePacket(ServerWorld serverWorld, BlockPos pos, BlockEntity target)
    {
        serverWorld.getChunkManager().markForUpdate(pos);

        Packet<ClientPlayPacketListener> packet = target.toUpdatePacket();

        if (packet == null)
        {
            return;
        }

        List<ServerPlayerEntity> watchers = serverWorld.getChunkManager().chunkLoadingManager.getPlayersWatchingChunk(new ChunkPos(pos));

        for (ServerPlayerEntity watcher : watchers)
        {
            watcher.networkHandler.sendPacket(packet);
        }
    }


    private BlockEntitySync()
    {}
}
