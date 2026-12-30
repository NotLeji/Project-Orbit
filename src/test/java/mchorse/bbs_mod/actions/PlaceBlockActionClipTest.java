package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.data.types.MapType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Headless checks for {@link PlaceBlockActionClip} block-entity NBT encoding, decoding, and serialization helpers.
 */
public class PlaceBlockActionClipTest
{
    private static int checks;
    private static int failures;


    public static void main(String[] args)
    {
        checks = 0;
        failures = 0;

        testEmptyBlockEntityOmitted();
        testShulkerBoxNbtRoundTrip();
        testOakSignNbtRoundTrip();
        testSignFrontAndBackAndLineCount();
        testCopyAndClearSemantics();
        testBlockEntitySyncNullSafety();
        testInventorySnapshotHelpers();
        testActionPlayerSeekPlan();
        testDamageControlStorageFilename();
        testDamageControlStorageAtomicRoundTrip();
        testDamageControlStoragePaletteAndMalformed();

        if (failures > 0)
        {
            throw new AssertionError(failures + " of " + checks + " PlaceBlockActionClip checks failed");
        }

        System.out.println("PlaceBlockActionClipTest: " + checks + " checks passed!");
    }


    private static void testEmptyBlockEntityOmitted()
    {
        MapType data = new MapType();

        data.putInt("x", 10);
        data.putInt("y", 64);
        data.putInt("z", -5);

        PlaceBlockActionClip.writeBlockEntity(data, null);
        check(!data.has(PlaceBlockActionClip.BLOCK_ENTITY_KEY), "Null blockEntity is omitted from serialized data");

        PlaceBlockActionClip.writeBlockEntity(data, new MapType());
        check(!data.has(PlaceBlockActionClip.BLOCK_ENTITY_KEY), "Empty blockEntity is omitted from serialized data");

        check(PlaceBlockActionClip.encodeBlockEntityNbt(null) == null, "Null NBT encodes to null");
        check(PlaceBlockActionClip.encodeBlockEntityNbt(new NbtCompound()) == null, "Empty NBT encodes to null");
        check(PlaceBlockActionClip.decodeBlockEntityNbt(null) == null, "Null MapType decodes to null");
        check(PlaceBlockActionClip.decodeBlockEntityNbt(new MapType()) == null, "Empty MapType decodes to null");
    }


    private static void testShulkerBoxNbtRoundTrip()
    {
        NbtCompound nbt = new NbtCompound();
        NbtList items = new NbtList();
        NbtCompound item = new NbtCompound();

        item.putByte("Slot", (byte) 0);
        item.putString("id", "minecraft:diamond");
        item.putInt("count", 16);
        items.add(item);

        nbt.putString("id", "minecraft:shulker_box");
        nbt.putString("CustomName", "{\"text\":\"Loot Box\"}");
        nbt.put("Items", items);

        MapType encoded = PlaceBlockActionClip.encodeBlockEntityNbt(nbt);
        MapType serialized = new MapType();

        PlaceBlockActionClip.writeBlockEntity(serialized, encoded);

        MapType read = PlaceBlockActionClip.readBlockEntity(serialized);
        NbtCompound restoredNbt = PlaceBlockActionClip.decodeBlockEntityNbt(read);

        check(serialized.has(PlaceBlockActionClip.BLOCK_ENTITY_KEY), "Serialized data contains blockEntity key");
        check(restoredNbt != null, "Restored blockEntity NBT is non-null");
        check("minecraft:shulker_box".equals(restoredNbt.getString("id")), "Restored Shulker Box id matches");
        check("{\"text\":\"Loot Box\"}".equals(restoredNbt.getString("CustomName")), "Restored CustomName matches");

        NbtList restoredItems = restoredNbt.getList("Items", 10);

        check(restoredItems.size() == 1, "Restored Items list has 1 entry");

        NbtCompound restoredItem = restoredItems.getCompound(0);

        check(restoredItem.getByte("Slot") == 0, "Restored item Slot matches");
        check("minecraft:diamond".equals(restoredItem.getString("id")), "Restored item id matches");
        check(restoredItem.getInt("count") == 16, "Restored item count matches");
    }


    private static void testOakSignNbtRoundTrip()
    {
        NbtCompound nbt = new NbtCompound();
        NbtCompound frontText = new NbtCompound();
        NbtList messages = new NbtList();

        messages.add(NbtString.of("{\"text\":\"Hello\"}"));
        messages.add(NbtString.of("{\"text\":\"World\"}"));
        messages.add(NbtString.of("{\"text\":\"\"}"));
        messages.add(NbtString.of("{\"text\":\"\"}"));
        frontText.put("messages", messages);
        nbt.putString("id", "minecraft:sign");
        nbt.put("front_text", frontText);

        MapType encoded = PlaceBlockActionClip.encodeBlockEntityNbt(nbt);
        MapType serialized = new MapType();

        PlaceBlockActionClip.writeBlockEntity(serialized, encoded);

        NbtCompound restored = PlaceBlockActionClip.decodeBlockEntityNbt(PlaceBlockActionClip.readBlockEntity(serialized));

        check(restored != null, "Restored sign NBT is non-null");
        check("minecraft:sign".equals(restored.getString("id")), "Restored sign id matches");
        check(restored.getCompound("front_text").getList("messages", 8).getString(0).contains("Hello"), "Restored sign line 0 matches");
    }


    private static void testSignFrontAndBackAndLineCount()
    {
        check(BlockEntitySync.countNonEmptySignLines(null) == 0, "Null sign NBT has 0 non-empty lines");
        check(BlockEntitySync.countNonEmptySignLines(new NbtCompound()) == 0, "Empty sign NBT has 0 non-empty lines");

        NbtCompound emptySign = new NbtCompound();
        NbtCompound emptyFront = new NbtCompound();
        NbtList emptyMessages = new NbtList();

        emptyMessages.add(NbtString.of("\"\""));
        emptyMessages.add(NbtString.of("{\"text\":\"\"}"));
        emptyMessages.add(NbtString.of(""));
        emptyMessages.add(NbtString.of("\"\""));
        emptyFront.put("messages", emptyMessages);
        emptySign.put("front_text", emptyFront);
        check(BlockEntitySync.countNonEmptySignLines(emptySign) == 0, "Empty quoted/JSON sign lines count as 0");

        NbtCompound sign = new NbtCompound();
        NbtCompound front = new NbtCompound();
        NbtList frontMessages = new NbtList();
        NbtCompound back = new NbtCompound();
        NbtList backMessages = new NbtList();

        frontMessages.add(NbtString.of("\"Line A\""));
        frontMessages.add(NbtString.of("\"\""));
        frontMessages.add(NbtString.of("\"Line C\""));
        frontMessages.add(NbtString.of("\"\""));
        front.put("messages", frontMessages);

        backMessages.add(NbtString.of("\"Back 1\""));
        backMessages.add(NbtString.of("\"\""));
        backMessages.add(NbtString.of("\"\""));
        backMessages.add(NbtString.of("\"\""));
        back.put("messages", backMessages);

        sign.putString("id", "minecraft:sign");
        sign.put("front_text", front);
        sign.put("back_text", back);

        MapType serialized = new MapType();

        PlaceBlockActionClip.writeBlockEntity(serialized, PlaceBlockActionClip.encodeBlockEntityNbt(sign));

        NbtCompound restored = PlaceBlockActionClip.decodeBlockEntityNbt(PlaceBlockActionClip.readBlockEntity(serialized));

        check(restored != null, "Front+back sign NBT round-trips non-null");
        check(BlockEntitySync.countNonEmptySignLines(restored) == 3, "Front+back sign reports 3 non-empty lines");
        check(restored.getCompound("back_text").getList("messages", 8).getString(0).contains("Back 1"), "Back sign text preserved");
    }


    private static void testCopyAndClearSemantics()
    {
        NbtCompound nbt = new NbtCompound();

        nbt.putString("id", "minecraft:chest");
        nbt.putString("Lock", "secret");

        MapType encoded = PlaceBlockActionClip.encodeBlockEntityNbt(nbt);
        MapType serialized = new MapType();

        PlaceBlockActionClip.writeBlockEntity(serialized, encoded);
        encoded.putString("Lock", "changed");

        MapType copied = PlaceBlockActionClip.readBlockEntity(serialized);
        NbtCompound decoded = PlaceBlockActionClip.decodeBlockEntityNbt(copied);

        check("secret".equals(decoded.getString("Lock")), "writeBlockEntity/readBlockEntity deep-copy blockEntity data");
        check(PlaceBlockActionClip.readBlockEntity(new MapType()) == null, "readBlockEntity returns null when key absent");
    }


    private static void testBlockEntitySyncNullSafety()
    {
        check(!BlockEntitySync.applyAndSync(null, null, null, null), "BlockEntitySync returns false on null inputs");
        check(!BlockEntitySync.applyAndSync(null, null, null, new NbtCompound()), "BlockEntitySync returns false on empty NBT");
    }


    private static void testInventorySnapshotHelpers()
    {
        /* ItemStack.<clinit> requires Minecraft Bootstrap; test null-safety without touching ItemStack.EMPTY. */
        List<ItemStack> source = new ArrayList<>();

        source.add(null);
        source.add(null);

        check(PlayerInventorySnapshot.capture(null) == null, "capture(null) returns null");
        check(source.size() == 2, "source list initialized");
    }


    private static void testActionPlayerSeekPlan()
    {
        ActionPlayer.SeekPlan forwardZero = ActionPlayer.computeSeekPlan(0, 450, PlayerType.FILM_EDITOR);

        check(!forwardZero.rewind(), "Forward seek from 0 does not rewind");
        check(forwardZero.replayStart() == 0 && forwardZero.replayEnd() == 450, "Forward seek from 0 replays 0..450");

        ActionPlayer.SeekPlan forwardMid = ActionPlayer.computeSeekPlan(100, 450, PlayerType.FILM_EDITOR);

        check(!forwardMid.rewind(), "Forward seek from 100 does not rewind");
        check(forwardMid.replayStart() == 100 && forwardMid.replayEnd() == 450, "Forward seek from 100 replays 100..450");

        ActionPlayer.SeekPlan sameTick = ActionPlayer.computeSeekPlan(450, 450, PlayerType.FILM_EDITOR);

        check(!sameTick.rewind(), "Same-tick seek does not rewind");
        check(sameTick.replayStart() == sameTick.replayEnd(), "Same-tick seek replays no range");

        ActionPlayer.SeekPlan sameZero = ActionPlayer.computeSeekPlan(0, 0, PlayerType.FILM_EDITOR);

        check(!sameZero.rewind(), "Same-tick 0 seek does not rewind");
        check(sameZero.replayStart() == sameZero.replayEnd(), "Same-tick 0 seek replays no range");

        ActionPlayer.SeekPlan backEditor = ActionPlayer.computeSeekPlan(510, 450, PlayerType.FILM_EDITOR);

        check(backEditor.rewind(), "Backward seek in FILM_EDITOR rewinds DamageControl");
        check(backEditor.replayStart() == 0 && backEditor.replayEnd() == 450, "Backward seek in FILM_EDITOR replays 0..450");

        ActionPlayer.SeekPlan backOne = ActionPlayer.computeSeekPlan(451, 450, PlayerType.FILM_EDITOR);

        check(backOne.rewind(), "Single-tick backward seek in FILM_EDITOR rewinds");
        check(backOne.replayStart() == 0 && backOne.replayEnd() == 450, "Single-tick backward seek replays 0..450");

        ActionPlayer.SeekPlan backToZero = ActionPlayer.computeSeekPlan(450, 0, PlayerType.FILM_EDITOR);

        check(backToZero.rewind(), "Backward seek to 0 in FILM_EDITOR rewinds");
        check(backToZero.replayStart() == 0 && backToZero.replayEnd() == 0, "Backward seek to 0 replays empty range");

        ActionPlayer.SeekPlan backNormal = ActionPlayer.computeSeekPlan(510, 450, PlayerType.NORMAL);

        check(!backNormal.rewind(), "Backward seek in NORMAL does not rewind");
        check(backNormal.replayStart() == backNormal.replayEnd(), "Backward seek in NORMAL skips reverse action walk");

        ActionPlayer.SeekPlan backRecording = ActionPlayer.computeSeekPlan(510, 450, PlayerType.RECORDING);

        check(!backRecording.rewind(), "Backward seek in RECORDING does not rewind");
        check(backRecording.replayStart() == backRecording.replayEnd(), "Backward seek in RECORDING skips reverse action walk");

        ActionPlayer.SeekPlan negativeClamp = ActionPlayer.computeSeekPlan(10, -5, PlayerType.FILM_EDITOR);

        check(negativeClamp.rewind(), "Backward seek with negative target rewinds in FILM_EDITOR");
        check(negativeClamp.replayStart() == 0 && negativeClamp.replayEnd() == 0, "Negative target clamps to 0");
    }


    private static void testDamageControlStorageFilename()
    {
        String overworld = DamageControlStorage.sanitizeDimensionFileName(Identifier.of("minecraft", "overworld"));
        String nested = DamageControlStorage.sanitizeDimensionFileName(Identifier.of("orbit", "arena/floor_1"));
        String underscored = DamageControlStorage.sanitizeDimensionFileName(Identifier.of("orbit", "arena_floor_1"));

        check(overworld.startsWith("minecraft__overworld_") && overworld.endsWith(".dat"), "Overworld filename sanitized cleanly with hash suffix");
        check(nested.startsWith("orbit__arena_floor_1_") && nested.endsWith(".dat"), "Nested custom dimension path escaped safely");
        check(!nested.equals(underscored), "Distinct ids orbit:arena/floor_1 and orbit:arena_floor_1 do not collide");
        check(!nested.contains("/") && !nested.contains("\\"), "Sanitized filename has no path separators");
    }


    private static void testDamageControlStorageAtomicRoundTrip()
    {
        try
        {
            File dir = Files.createTempDirectory("bbs-dc-test-").toFile();
            File target = new File(dir, "minecraft__overworld.dat");
            File tmp = new File(dir, "minecraft__overworld.dat.tmp");
            NbtCompound payload = new NbtCompound();

            payload.putInt("version", 1);
            payload.putString("dimension", "minecraft:overworld");
            DamageControlStorage.writeAtomic(target, payload);

            check(target.isFile(), "Atomic write creates target snapshot file");
            check(!tmp.exists(), "Atomic write leaves no sibling .tmp file");

            NbtCompound read = DamageControlStorage.readCompressed(target);

            check(read.getInt("version") == 1, "Compressed NBT read restores version");
            check("minecraft:overworld".equals(read.getString("dimension")), "Compressed NBT read restores dimension");

            Files.writeString(tmp.toPath(), "stale");
            DamageControlStorage.deleteQuietly(target);

            check(!target.exists(), "deleteQuietly removes snapshot file");
            check(!tmp.exists(), "deleteQuietly removes stale .tmp file");
            dir.delete();
        }
        catch (Exception e)
        {
            check(false, "Atomic write/read/delete threw: " + e.getMessage());
        }
    }


    private static void testDamageControlStoragePaletteAndMalformed()
    {
        NbtCompound stone = new NbtCompound();
        NbtCompound chestState = new NbtCompound();
        NbtCompound chestBe = new NbtCompound();
        List<DamageControlStorage.RawBlockEntry> entries = new ArrayList<>();

        stone.putString("Name", "minecraft:stone");
        chestState.putString("Name", "minecraft:chest");
        chestBe.putString("id", "minecraft:chest");
        chestBe.putString("CustomName", "\"Stash\"");

        entries.add(new DamageControlStorage.RawBlockEntry(BlockPos.asLong(1, 64, 2), stone, null));
        entries.add(new DamageControlStorage.RawBlockEntry(BlockPos.asLong(3, 64, 4), stone, null));
        entries.add(new DamageControlStorage.RawBlockEntry(BlockPos.asLong(5, 65, 6), chestState, chestBe));

        NbtCompound encoded = DamageControlStorage.encode("minecraft:overworld", entries);

        check("minecraft:overworld".equals(encoded.getString("dimension")), "Encoded root stores dimension id");
        check(encoded.getList("palette", 10).size() == 2, "Duplicate block states deduplicated in palette");
        check(encoded.getList("blocks", 10).size() == 3, "All block entries encoded");

        /* Inject malformed entry with out-of-range palette index; decode must skip it safely. */
        NbtCompound bad = new NbtCompound();

        bad.putLong("p", BlockPos.asLong(9, 9, 9));
        bad.putInt("s", 99);
        encoded.getList("blocks", 10).add(bad);

        List<DamageControlStorage.RawBlockEntry> decoded = DamageControlStorage.decode(encoded);

        check(decoded.size() == 3, "Malformed palette index entry skipped cleanly");
        check(decoded.get(0).packedPos() == BlockPos.asLong(1, 64, 2), "Entry 0 pos preserved");
        check("minecraft:stone".equals(decoded.get(0).stateNbt().getString("Name")), "Entry 0 state preserved");
        check(decoded.get(0).blockEntityNbt() == null, "Entry 0 null blockEntity preserved");
        check(decoded.get(2).blockEntityNbt() != null, "Entry 2 blockEntity preserved");
        check("\"Stash\"".equals(decoded.get(2).blockEntityNbt().getString("CustomName")), "Entry 2 blockEntity CustomName preserved");

        NbtCompound wrongVersion = encoded.copy();

        wrongVersion.putInt("version", 999);
        check(DamageControlStorage.decode(wrongVersion).isEmpty(), "Incompatible snapshot version returns empty list safely");
    }


    private static void check(boolean condition, String message)
    {
        checks += 1;

        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + message);
        }
    }
}
