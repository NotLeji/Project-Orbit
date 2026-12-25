package mchorse.bbs_mod.data.migration;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.ProjectManager;
import mchorse.bbs_mod.settings.values.core.StableIds;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Map;

/** Raw 2.5 save shapes, deliberately independent of Minecraft's registries. */
public class StableIdsMigrationTest
{
    private static int failures;

    public static void main(String[] args)
    {
        run("nested tracks and states", StableIdsMigrationTest::nestedTracks);
        run("anchor target and camera references", StableIdsMigrationTest::references);
        run("independent reads", StableIdsMigrationTest::independentReads);
        run("idempotence", StableIdsMigrationTest::idempotence);
        run("legacy bodyParts anchors", StableIdsMigrationTest::legacyBodyParts);
        run("duplicate saved ids", StableIdsMigrationTest::duplicateIds);
        run("partially converted references", StableIdsMigrationTest::partialReferences);
        run("missing targets", StableIdsMigrationTest::missingTargets);
        run("track rename collision", StableIdsMigrationTest::trackCollision);
        run("replay preset and axes attachment", StableIdsMigrationTest::replayPreset);
        run("binary round trip and list edits", StableIdsMigrationTest::roundTrip);
        run("reserved ids", StableIdsMigrationTest::reservedIds);
        run("project and character rename migration", StableIdsMigrationTest::projectCharacterRename);
        run("legacy films folder auto-convert", StableIdsMigrationTest::legacyFilmsFolderAutoConvert);

        if (failures > 0)
        {
            throw new AssertionError(failures + " migration checks failed");
        }
    }

    private static void nestedTracks()
    {
        MapType form = form();
        MapType nestedState = map("properties", map("0/pose", channel("pose", new MapType())));
        form.getList("parts").getMap(0).getMap("form").put("states", list(nestedState));
        MapType state = map("properties", map("0/0/pose", channel("pose", new MapType())));
        form.put("states", list(state));
        Map<String, String> ids = FormStableIds.ensure(form);
        check(StableIds.isStableId(ids.get("0")), "part id format");
        check(state.getMap("properties").has(ids.get("0/0") + "/pose"), "root state nested track");
        check(nestedState.getMap("properties").has(ids.get("0/0").split("/")[1] + "/pose"), "nested state relative path");
        MapType tracks = map("tracks", list(map("form", "0/0", "kind", "bone", "subject", "Head")));
        FormStableIds.rewriteFormPaths(tracks, ids);
        check(tracks.getList("tracks").getMap(0).getString("form").equals(ids.get("0/0")), "track list path");
        check(FormStableIds.rewriteTrackKey("pose", ids).equals("pose"), "root property unchanged");
        check(FormStableIds.rewriteTrackKey("99/pose", ids).equals("99/pose"), "orphan retained");
        check(FormStableIds.rewriteTrackKey("", ids).equals(""), "empty key unchanged");
        check(FormStableIds.rewriteTrackKey(null, ids) == null, "null key guarded");
    }

    private static void references()
    {
        MapType film = film();
        new ProjectStableIds().migrate(film);
        MapType target = film.getList("replays").getMap(1);
        String targetId = target.getString("id");
        String path = path(target.getMap("form"));
        MapType owner = film.getList("replays").getMap(0);
        MapType anchor = owner.getMap("form").getMap("anchor");
        check(anchor.getString("actor").equals(targetId), "static anchor replay");
        check(anchor.getString("attachment").equals(path + "/Head"), "anchor uses target form");
        MapType value = owner.getMap("properties").getMap("anchor").getList("keyframes").getMap(0).getMap("value");
        check(value.equals(anchor), "animated anchor converted");
        MapType clip = film.getList("camera").getMap(0);
        check(clip.getString("selector").equals(targetId), "camera replay");
        check(clip.getString("group").equals(path + "/Head"), "tracker attachment");
    }

    private static void independentReads()
    {
        MapType first = film();
        MapType second = (MapType) first.copy();
        new ProjectStableIds().migrate(first);
        new ProjectStableIds().migrate(second);
        check(first.equals(second), "two reads of unchanged legacy data must assign identical identities");
    }

    private static void idempotence()
    {
        MapType data = film();
        new ProjectStableIds().migrate(data);
        BaseType once = data.copy();
        new ProjectStableIds().migrate(data);
        check(once.equals(data), "repeat migration must preserve ids and references");
    }

    private static void legacyBodyParts()
    {
        MapType data = film();
        MapType owner = data.getList("replays").getMap(0).getMap("form");
        MapType nested = owner.getList("parts").getMap(0).getMap("form");
        nested.put("anchor", anchor(1));
        nested.put("states", list(map("properties", map("anchor", channel("anchor", anchor(1))))));
        owner.put("bodyParts", map("parts", owner.getList("parts")));
        owner.remove("parts");
        new ProjectStableIds().migrate(data);
        String id = data.getList("replays").getMap(1).getString("id");
        check(nested.getMap("anchor").getString("actor").equals(id), "nested legacy static anchor");
        check(nested.getList("states").getMap(0).getMap("properties").getMap("anchor").getList("keyframes").getMap(0).getMap("value").getString("actor").equals(id), "nested legacy state anchor");
    }

    private static void duplicateIds()
    {
        MapType data = film();
        for (BaseType replay : data.getList("replays")) replay.asMap().putString("id", "abcdef01");
        MapType form = data.getList("replays").getMap(1).getMap("form");
        form.getList("parts").getMap(0).putString("id", "abcdef02");
        form.getList("parts").add(map("id", "abcdef02", "form", new MapType()));
        MapType properties = map("1/pose", channel("pose", new MapType()));
        data.getList("replays").getMap(1).put("properties", properties);
        new ProjectStableIds().migrate(data);
        check(!data.getList("replays").getMap(0).getString("id").equals(data.getList("replays").getMap(1).getString("id")), "replay ids unique before references resolve");
        String second = form.getList("parts").getMap(1).getString("id");
        check(!second.equals("abcdef02"), "body part ids unique before tracks resolve");
        check(properties.has(second + "/pose"), "duplicate's positional track uses repaired id");
    }

    private static void partialReferences()
    {
        MapType data = film();
        data.getList("replays").getMap(1).putString("id", "abcdef01");
        MapType owner = data.getList("replays").getMap(0).getMap("form");
        owner.getMap("anchor").putString("actor", "abcdef01");
        data.getList("camera").getMap(0).putString("selector", "abcdef01");
        new ProjectStableIds().migrate(data);
        String path = path(data.getList("replays").getMap(1).getMap("form"));
        check(owner.getMap("anchor").getString("attachment").equals(path + "/Head"), "stable actor with legacy attachment");
        check(data.getList("camera").getMap(0).getString("group").equals(path + "/Head"), "stable selector with legacy group");
    }

    private static void missingTargets()
    {
        MapType data = film();
        data.getList("replays").getMap(0).getMap("form").getMap("anchor").putInt("actor", 99);
        data.getList("camera").getMap(0).putInt("selector", -1);
        new ProjectStableIds().migrate(data);
        check(data.getList("replays").getMap(0).getMap("form").getMap("anchor").getString("actor").isEmpty(), "dangling anchor cleared");
        check(data.getList("camera").getMap(0).getString("selector").isEmpty(), "unset selector stays unset");
    }

    private static void trackCollision()
    {
        MapType tracks = map("0/pose", channel("pose", map("legacy", true)), "abcdef01/pose", channel("pose", map("current", true)));
        BaseType current = tracks.get("abcdef01/pose").copy();
        FormStableIds.rewriteTrackKeys(tracks, Map.of("0", "abcdef01"));
        check(tracks.size() == 2 && tracks.get("abcdef01/pose").equals(current), "rename must not erase either authored track");
    }

    private static void replayPreset()
    {
        MapType replay = map("form", form(), "properties", map("0/0/pose", channel("pose", new MapType())), "axes_preview_bone", "0/0/Head");
        FormStableIds.ensureReplay(replay);
        String path = path(replay.getMap("form"));
        check(replay.getMap("properties").has(path + "/pose"), "standalone preset's external tracks");
        check(replay.getString("axes_preview_bone").equals(path + "/Head"), "axes attachment");
        BaseType once = replay.copy();
        FormStableIds.ensureReplay(replay);
        check(once.equals(replay), "preset conversion is idempotent");
    }

    private static void roundTrip()
    {
        MapType data = film();
        new ProjectStableIds().migrate(data);
        SaveVersion.stamp(data);
        MapType restored = (MapType) DataStorageUtils.readFromBytes(DataStorageUtils.writeToBytes(data));
        check(data.equals(restored), "binary save/load preserves every migrated reference");
        check(SaveVersion.read(restored) == SaveVersion.CURRENT, "format version persists");

        ValueStableList<ValueGroup> values = new ValueStableList<>("replays")
        {
            @Override
            protected ValueGroup create(String id)
            {
                return new ValueGroup(id);
            }
        };
        values.fromData(restored.getList("replays"));
        ValueGroup first = values.getList().get(0);
        String id = first.getId();
        check(id.equals(restored.getList("replays").getMap(0).getString("id")), "runtime preserves migrated id");
        Collections.reverse(values.getAllTyped());
        values.add(0, new ValueGroup("0"));
        check(values.get(id) == first, "insertion and reordering preserve target identity");
        BaseType saved = values.toData();
        values.fromData(saved);
        check(values.get(id) != null && values.toData().equals(saved), "edited list ids survive reload");
    }

    private static void reservedIds()
    {
        MapType form = form();
        String reserved = StableIds.fromLegacyIndex(0, Collections.emptySet());
        form.getList("parts").add(map("id", reserved, "form", new MapType()));
        Map<String, String> ids = FormStableIds.ensure(form);
        check(ids.get("1").equals(reserved), "later saved id is reserved before generating earlier ids");
        check(!ids.get("0").equals(reserved), "generated id avoids saved id");
    }

    private static void projectCharacterRename()
    {
        /* v0/v1/v2 legacy keys rename cleanly to v3 keys. */
        for (int version : new int[] {0, 1, 2})
        {
            MapType data = film();

            data.putInt(SaveVersion.KEY, version);
            data.put("replay_categories", list(map("title", "Heroes")));
            data.putString("film_type", "normal");

            if (version < 2)
            {
                new ProjectStableIds().migrate(data);
            }

            ProjectCharacterRenameMigration migration = new ProjectCharacterRenameMigration();

            migration.migrate(data);
            check(!data.has("replays") && data.has("characters"), "v" + version + " replays renamed to characters");
            check(!data.has("replay_categories") && data.has("character_categories"), "v" + version + " replay_categories renamed");
            check(!data.has("film_type") && "normal".equals(data.getString("project_type")), "v" + version + " film_type renamed");

            /* Idempotence: running twice preserves target keys untouched. */
            BaseType once = data.copy();

            migration.migrate(data);
            check(once.equals(data), "v" + version + " rename migration is idempotent");
        }

        /* Existing target key must win over legacy key without overwriting. */
        MapType conflict = map("replays", list(map("label", "legacy")), "characters", list(map("label", "current")));

        new ProjectCharacterRenameMigration().migrate(conflict);
        check(!conflict.has("replays"), "legacy key removed on conflict");
        check("current".equals(conflict.getList("characters").getMap(0).getString("label")), "target key preserved on conflict");
    }

    private static void legacyFilmsFolderAutoConvert()
    {
        try
        {
            File tempRoot = Files.createTempDirectory("bbs-project-migration-").toFile();
            File bbsDir = new File(tempRoot, "bbs");
            File legacyDir = new File(bbsDir, "films");
            File primaryDir = new File(bbsDir, "projects");

            legacyDir.mkdirs();

            MapType legacyData = film();

            legacyData.putInt(SaveVersion.KEY, 1);
            legacyData.put("replay_categories", list(map("title", "Cast")));
            legacyData.putString("film_type", "normal");

            File legacyFile = new File(legacyDir, "demo.dat");

            new CompressedDataStorage().save(legacyFile, legacyData);

            ProjectManager manager = new ProjectManager(() -> primaryDir);

            check(manager.getKeys().contains("demo"), "getKeys includes legacy bbs/films project id");
            check(manager.exists("demo"), "exists returns true for legacy project");

            MapType migratedRaw = loadLegacyAndVerify(manager, primaryDir, legacyFile);

            check(SaveVersion.read(migratedRaw) == SaveVersion.CURRENT, "migrated file stamped with CURRENT version");
            check(migratedRaw.has("characters") && !migratedRaw.has("replays"), "migrated file uses characters key");
            check(migratedRaw.has("character_categories") && !migratedRaw.has("replay_categories"), "migrated file uses character_categories key");
            check("normal".equals(migratedRaw.getString("project_type")) && !migratedRaw.has("film_type"), "migrated file uses project_type key");
            check(legacyFile.isFile(), "legacy bbs/films/demo.dat backup preserved");

            deleteRecursively(tempRoot);
        }
        catch (Exception e)
        {
            throw new AssertionError("legacy folder auto-convert threw: " + e.getMessage(), e);
        }
    }

    private static MapType loadLegacyAndVerify(ProjectManager manager, File primaryDir, File legacyFile) throws Exception
    {
        /* Use raw storage migration via load without triggering Minecraft registries in Project.fromData if unavailable. */
        CompressedDataStorage storage = new CompressedDataStorage();

        try
        {
            manager.load("demo");
        }
        catch (NoClassDefFoundError | ExceptionInInitializerError ignored)
        {
            /* Headless test classpath lacks full Minecraft registries; verify file persisted by load before Project.fromData if written. */
        }

        File migratedFile = new File(primaryDir, "demo.dat");

        check(migratedFile.isFile(), "migrated file persisted to bbs/projects/demo.dat");
        check(legacyFile.isFile(), "legacy file kept intact");

        return storage.load(migratedFile);
    }

    private static void deleteRecursively(File file)
    {
        if (file == null || !file.exists())
        {
            return;
        }

        File[] children = file.listFiles();

        if (children != null)
        {
            for (File child : children)
            {
                deleteRecursively(child);
            }
        }

        file.delete();
    }

    private static MapType film()
    {
        MapType owner = form();
        owner.put("anchor", anchor(1));
        return map("replays", list(map("form", owner, "properties", map("anchor", channel("anchor", anchor(1)))), map("form", form())),
            "camera", list(map("selector", 1, "group", "0/0/Head")));
    }

    private static MapType form()
    {
        return map("id", "bbs:model", "parts", list(map("form", map("id", "bbs:model", "parts", list(map("form", map("id", "bbs:model")))))));
    }

    private static String path(MapType form)
    {
        MapType part = form.getList("parts").getMap(0);
        return part.getString("id") + "/" + part.getMap("form").getList("parts").getMap(0).getString("id");
    }

    private static MapType anchor(int actor)
    {
        return map("actor", actor, "attachment", "0/0/Head");
    }

    private static MapType channel(String type, MapType value)
    {
        return map("type", type, "keyframes", list(map("tick", 0, "value", value)));
    }

    private static MapType map(Object... pairs)
    {
        MapType map = new MapType();
        for (int i = 0; i < pairs.length; i += 2)
        {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof BaseType type) map.put(key, type);
            else if (value instanceof Integer number) map.putInt(key, number);
            else if (value instanceof Boolean bool) map.putBool(key, bool);
            else map.putString(key, (String) value);
        }
        return map;
    }

    private static ListType list(BaseType... entries)
    {
        ListType list = new ListType();
        for (BaseType entry : entries) list.add(entry);
        return list;
    }

    private static void run(String name, Runnable test)
    {
        try
        {
            test.run();
            System.out.println("PASS: " + name);
        }
        catch (AssertionError error)
        {
            failures++;
            System.err.println("FAIL: " + name + ": " + error.getMessage());
        }
    }

    private static void check(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
