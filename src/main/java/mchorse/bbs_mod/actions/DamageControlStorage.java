package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Crash-safe on-disk persistence for {@link DamageControl} block snapshots.
 *
 * <p>Each dimension writes its own palette-indexed compressed NBT file under
 * {@code <world>/bbs/damage_control/<namespace>__<path>.dat}. Files are atomically
 * replaced via a sibling {@code .tmp} file and deleted only after a clean restore
 * finishes, so an interrupted recovery stays idempotent across restarts.</p>
 */
public final class DamageControlStorage
{
    public static final int FORMAT_VERSION = 1;
    private static final String FOLDER_NAME = "bbs/damage_control";
    private static final String KEY_VERSION = "version";
    private static final String KEY_DIMENSION = "dimension";
    private static final String KEY_PALETTE = "palette";
    private static final String KEY_BLOCKS = "blocks";
    private static final String KEY_POS = "p";
    private static final String KEY_STATE = "s";
    private static final String KEY_BLOCK_ENTITY = "be";


    public static File getDirectory(MinecraftServer server)
    {
        return new File(server.getSavePath(WorldSavePath.ROOT).toFile(), FOLDER_NAME);
    }


    public static String sanitizeDimensionFileName(Identifier dimensionId)
    {
        String namespace = dimensionId.getNamespace().replaceAll("[^a-zA-Z0-9._-]", "_");
        String path = dimensionId.getPath().replace('/', '_').replace('\\', '_').replaceAll("[^a-zA-Z0-9._-]", "_");
        String hash = String.format("%08x", dimensionId.toString().hashCode());

        return namespace + "__" + path + "_" + hash + ".dat";
    }


    public static File getWorldFile(MinecraftServer server, RegistryKey<World> dimensionKey)
    {
        return new File(getDirectory(server), sanitizeDimensionFileName(dimensionKey.getValue()));
    }


    public static NbtCompound encode(String dimensionId, List<RawBlockEntry> entries)
    {
        NbtCompound root = new NbtCompound();
        NbtList palette = new NbtList();
        NbtList blocks = new NbtList();
        Map<NbtCompound, Integer> paletteIndex = new LinkedHashMap<>();

        for (RawBlockEntry entry : entries)
        {
            if (entry == null || entry.stateNbt() == null)
            {
                continue;
            }

            Integer index = paletteIndex.get(entry.stateNbt());

            if (index == null)
            {
                index = palette.size();
                paletteIndex.put(entry.stateNbt(), index);
                palette.add(entry.stateNbt().copy());
            }

            NbtCompound item = new NbtCompound();

            item.putLong(KEY_POS, entry.packedPos());
            item.putInt(KEY_STATE, index);

            if (entry.blockEntityNbt() != null && !entry.blockEntityNbt().isEmpty())
            {
                item.put(KEY_BLOCK_ENTITY, entry.blockEntityNbt().copy());
            }

            blocks.add(item);
        }

        root.putInt(KEY_VERSION, FORMAT_VERSION);
        root.putString(KEY_DIMENSION, dimensionId == null ? "" : dimensionId);
        root.put(KEY_PALETTE, palette);
        root.put(KEY_BLOCKS, blocks);

        return root;
    }


    public static List<RawBlockEntry> decode(NbtCompound root)
    {
        List<RawBlockEntry> entries = new ArrayList<>();

        if (root == null)
        {
            return entries;
        }

        if (root.contains(KEY_VERSION, NbtElement.INT_TYPE) && root.getInt(KEY_VERSION) != FORMAT_VERSION)
        {
            BBSLog.warn("ACTION", "DC_SNAPSHOT_VERSION_SKIP", "version", root.getInt(KEY_VERSION), "expected", FORMAT_VERSION);

            return entries;
        }

        NbtList palette = root.getList(KEY_PALETTE, NbtElement.COMPOUND_TYPE);
        NbtList blocks = root.getList(KEY_BLOCKS, NbtElement.COMPOUND_TYPE);

        for (int i = 0; i < blocks.size(); i++)
        {
            NbtCompound item = blocks.getCompound(i);

            if (!item.contains(KEY_POS, NbtElement.LONG_TYPE) || !item.contains(KEY_STATE, NbtElement.INT_TYPE))
            {
                BBSLog.warnOnce("dc:decode:shape:" + i, "ACTION", "DC_SNAPSHOT_SKIP", "index", i, "reason", "missing_fields");

                continue;
            }

            int stateIdx = item.getInt(KEY_STATE);

            if (stateIdx < 0 || stateIdx >= palette.size())
            {
                BBSLog.warnOnce("dc:decode:palette:" + stateIdx, "ACTION", "DC_SNAPSHOT_SKIP", "index", i, "stateIdx", stateIdx, "paletteSize", palette.size());

                continue;
            }

            NbtCompound stateNbt = palette.getCompound(stateIdx).copy();
            NbtCompound blockEntityNbt = item.contains(KEY_BLOCK_ENTITY, NbtElement.COMPOUND_TYPE)
                ? item.getCompound(KEY_BLOCK_ENTITY).copy()
                : null;

            entries.add(new RawBlockEntry(item.getLong(KEY_POS), stateNbt, blockEntityNbt));
        }

        return entries;
    }


    public static void writeAtomic(File target, NbtCompound data) throws IOException
    {
        File parent = target.getParentFile();

        if (parent != null && !parent.exists())
        {
            parent.mkdirs();
        }

        File tmp = new File(target.getPath() + ".tmp");

        NbtIo.writeCompressed(data, tmp.toPath());

        try
        {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }


    public static NbtCompound readCompressed(File target) throws IOException
    {
        return NbtIo.readCompressed(target.toPath(), NbtSizeTracker.ofUnlimitedBytes());
    }


    public static void deleteQuietly(File target)
    {
        if (target == null)
        {
            return;
        }

        File tmp = new File(target.getPath() + ".tmp");

        try
        {
            Files.deleteIfExists(tmp.toPath());
        }
        catch (IOException e)
        {
            BBSLog.warnOnce("dc:del:tmp:" + target.getName(), "ACTION", "DC_DELETE_FAIL", "file", tmp.getName(), "err", e.getMessage());
        }

        try
        {
            Files.deleteIfExists(target.toPath());
        }
        catch (IOException e)
        {
            BBSLog.warnOnce("dc:del:" + target.getName(), "ACTION", "DC_DELETE_FAIL", "file", target.getName(), "err", e.getMessage());
        }
    }


    public static int recoverAll(MinecraftServer server)
    {
        if (server == null)
        {
            return 0;
        }

        File dir = getDirectory(server);

        if (!dir.isDirectory())
        {
            return 0;
        }

        File[] files = dir.listFiles((d, name) -> name.endsWith(".dat"));

        if (files == null || files.length == 0)
        {
            return 0;
        }

        int totalRestored = 0;

        for (File file : files)
        {
            totalRestored += recoverFile(server, file);
        }

        return totalRestored;
    }


    private static int recoverFile(MinecraftServer server, File file)
    {
        NbtCompound root;

        try
        {
            root = readCompressed(file);
        }
        catch (Exception e)
        {
            BBSLog.error("ACTION", "DC_CRASH_RECOVER_READ_FAIL", e, "file", file.getName());

            try
            {
                Files.move(file.toPath(), new File(file.getPath() + ".corrupt").toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (IOException ignored)
            {}

            return 0;
        }

        String dimStr = root.getString(KEY_DIMENSION);
        Identifier dimId = Identifier.tryParse(dimStr);

        if (dimId == null)
        {
            BBSLog.warn("ACTION", "DC_CRASH_RECOVER_SKIP", "file", file.getName(), "reason", "invalid_dimension", "dimension", dimStr);

            return 0;
        }

        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, dimId);
        ServerWorld world = server.getWorld(key);

        if (world == null)
        {
            BBSLog.warn("ACTION", "DC_CRASH_RECOVER_SKIP", "file", file.getName(), "reason", "world_unloaded", "dimension", dimStr);

            return 0;
        }

        RegistryEntryLookup<Block> blockLookup = world.createCommandRegistryWrapper(RegistryKeys.BLOCK);
        List<RawBlockEntry> entries = decode(root);
        int restored = 0;
        int failed = 0;

        for (RawBlockEntry entry : entries)
        {
            BlockPos pos = BlockPos.fromLong(entry.packedPos());

            try
            {
                BlockState state = NbtHelper.toBlockState(blockLookup, entry.stateNbt());

                world.setBlockState(pos, state, 2);

                if (entry.blockEntityNbt() != null)
                {
                    BlockEntitySync.applyAndSync(world, pos, state, entry.blockEntityNbt());
                }

                restored += 1;
            }
            catch (Exception e)
            {
                failed += 1;
                BBSLog.warnOnce(
                    "dc:recover:" + pos.toShortString() + ":" + e.getClass().getSimpleName(),
                    "ACTION", "DC_RESTORE_FAIL",
                    "kind", "crash_recover",
                    "pos", pos.toShortString(),
                    "err", e.getClass().getSimpleName(),
                    "errMsg", e.getMessage()
                );
            }
        }

        /* Delete only when every entry restored cleanly so transient failures retry next boot. */
        if (failed == 0)
        {
            deleteQuietly(file);
        }

        BBSLog.info("ACTION", "DC_CRASH_RECOVER", "world", dimStr, "blocks", restored, "failed", failed, "file", file.getName());

        return restored;
    }


    private DamageControlStorage()
    {}


    public record RawBlockEntry(long packedPos, NbtCompound stateNbt, NbtCompound blockEntityNbt)
    {}
}
