package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.PlacementBrush;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.utils.categories.Categories;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import org.joml.Vector3d;

import java.util.List;
import java.util.Map;

/**
 * Consolidated MCP tools for actor/replay CRUD/baking ({@code bbs_actor})
 * and unified keyframe/curve/channel editing ({@code bbs_keyframe}).
 */
public class BbsProjectExtraTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_actor",
            "List, inspect, add, brush-place, edit, duplicate, remove, batch-update, or bake film actors/replays (list, get, add, place, set, remove, duplicate, batch_set, bake).",
            true,
            actorSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleActor(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_keyframe",
            "Unified keyframe, Bezier curve, and channel operations across replay entity channels, form property/bone tracks, and camera clips (list, tracks, set, set_bulk, delete, curve, simplify, shift, insert_space, copy_range).",
            true,
            keyframeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleKeyframe(args)).toString())
        ));
    }


    private static JsonObject handleActor(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        Project film = McpToolHelpers.resolveFilm(args);

        return switch (action)
        {
            case "list" -> listActors(film);
            case "get" -> getActor(film, MinecraftServerTools.requireInt(args, "replayIndex"));
            case "add" -> addActor(film, args);
            case "place" -> placeActors(film, args);
            case "set" -> setActor(film, args);
            case "remove" -> removeActor(film, MinecraftServerTools.requireInt(args, "replayIndex"));
            case "duplicate" -> duplicateActor(film, args);
            case "batch_set" -> batchSetActors(film, args);
            case "bake" -> bakeActor(film, args);
            default -> throw new IllegalArgumentException("Unknown bbs_actor action: " + action);
        };
    }


    private static JsonObject listActors(Project film)
    {
        JsonArray arr = new JsonArray();
        List<Character> list = film.replays.getList();

        for (int i = 0; i < list.size(); i++)
        {
            arr.add(serializeReplaySummary(i, list.get(i)));
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("count", arr.size());
        out.add("replays", arr);

        return out;
    }


    private static JsonObject getActor(Project film, int replayIndex)
    {
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        JsonObject out = serializeReplaySummary(replayIndex, replay);
        out.addProperty("id", film.getId());
        out.addProperty("povCameraShake", replay.povCameraShake.get());
        out.addProperty("actionsCount", replay.actions.get().size());
        out.addProperty("povActionsCount", replay.povActions.get().size());

        if (replay.get(CurveForm.FOLLOW_ENABLED) instanceof ValueBoolean followEnabled)
        {
            out.addProperty("followCurveEnabled", followEnabled.get());
        }

        if (replay.get(CurveForm.FOLLOW_TARGET) instanceof ValueInt followTarget)
        {
            out.addProperty("followCurveTarget", followTarget.get());
        }

        if (replay.get(CurveForm.FOLLOW_ALIGN) instanceof ValueBoolean followAlign)
        {
            out.addProperty("followCurveAlign", followAlign.get());
        }

        if (replay.form.get() != null)
        {
            out.addProperty("formData", DataToString.toString(replay.form.get().toData(), true));
        }

        return out;
    }


    private static JsonObject serializeReplaySummary(int index, Character replay)
    {
        JsonObject ro = new JsonObject();
        ro.addProperty("index", index);
        ro.addProperty("replayId", replay.getId());
        ro.addProperty("label", replay.label.get());
        ro.addProperty("nameTag", replay.nameTag.get());
        ro.addProperty("category", replay.category.get());
        ro.addProperty("enabled", replay.enabled.get());
        ro.addProperty("processCpu", replay.processCpu.get());
        ro.addProperty("actor", replay.actor.get());
        ro.addProperty("fp", replay.fp.get());
        ro.addProperty("povHandPhysics", replay.povHandPhysics.get());
        ro.addProperty("povEnabled", replay.povEnabled.get());

        Form form = replay.form.get();
        ro.addProperty("formId", form != null ? form.getFormId() : "");

        if (form instanceof ModelForm mf)
        {
            ro.addProperty("model", mf.model.get());
        }

        return ro;
    }


    private static JsonObject addActor(Project film, JsonObject args)
    {
        Character replay = film.replays.addReplay();

        if (McpToolHelpers.hasArg(args, "label")) replay.label.set(args.get("label").getAsString());
        if (McpToolHelpers.hasArg(args, "nameTag")) replay.nameTag.set(args.get("nameTag").getAsString());

        if (McpToolHelpers.hasArg(args, "category"))
        {
            String cat = args.get("category").getAsString();
            replay.category.set(cat);
            ensureAndExpandCategory(film, cat);
        }

        String formId = McpToolHelpers.optionalString(args, "formId", "bbs:model");
        Form form = createForm(formId, McpToolHelpers.optionalString(args, "model"));

        if (form != null)
        {
            replay.form.set(form);
        }

        if (McpToolHelpers.hasArg(args, "x")) replay.keyframes.x.insert(0F, args.get("x").getAsDouble());
        if (McpToolHelpers.hasArg(args, "y")) replay.keyframes.y.insert(0F, args.get("y").getAsDouble());
        if (McpToolHelpers.hasArg(args, "z")) replay.keyframes.z.insert(0F, args.get("z").getAsDouble());
        if (McpToolHelpers.hasArg(args, "yaw")) replay.keyframes.yaw.insert(0F, args.get("yaw").getAsDouble());
        if (McpToolHelpers.hasArg(args, "pitch")) replay.keyframes.pitch.insert(0F, args.get("pitch").getAsDouble());

        applyActorFlags(replay, args);

        int index = film.replays.getList().size() - 1;
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("replayIndex", index);
        out.addProperty("replayId", replay.getId());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject placeActors(Project film, JsonObject args)
    {
        PlacementBrush.Shape shape = PlacementBrush.Shape.fromName(McpToolHelpers.optionalString(args, "brushMode", "single"));
        Vector3d center = new Vector3d(
            McpToolHelpers.optionalDouble(args, "x", 0D),
            McpToolHelpers.optionalDouble(args, "y", 0D),
            McpToolHelpers.optionalDouble(args, "z", 0D)
        );
        float yaw = (float) McpToolHelpers.optionalDouble(args, "yaw", 0D);
        float pitch = (float) McpToolHelpers.optionalDouble(args, "pitch", 0D);
        int tick = McpToolHelpers.optionalInt(args, "tick", 0);
        float radius = (float) McpToolHelpers.optionalDouble(args, "radius", 3D);
        int count = McpToolHelpers.optionalInt(args, "count", 6);
        float spacing = (float) McpToolHelpers.optionalDouble(args, "spacing", 2D);
        long seed = args.has("seed") && !args.get("seed").isJsonNull() ? args.get("seed").getAsLong() : 1L;
        List<Vector3d> points = PlacementBrush.generatePoints(shape, center, yaw, radius, count, spacing, seed);

        boolean clone = McpToolHelpers.hasArg(args, "replayIndex");
        Character template = clone ? McpToolHelpers.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex")) : null;
        String category = McpToolHelpers.hasArg(args, "category") ? Character.normalizeCategory(args.get("category").getAsString()) : null;

        if (category != null && !category.isEmpty())
        {
            ensureAndExpandCategory(film, category);
        }

        String formId = McpToolHelpers.optionalString(args, "formId", "bbs:model");
        Form baseForm = clone ? null : createForm(formId, McpToolHelpers.optionalString(args, "model"));
        JsonArray createdIndices = new JsonArray();
        JsonArray replayIds = new JsonArray();

        for (Vector3d point : points)
        {
            Character created = film.replays.addReplay();

            if (template != null)
            {
                created.copy(template);
                PlacementBrush.repositionTemplate(created.keyframes, point, pitch, yaw, tick);

                if (points.size() > 1)
                {
                    created.fp.set(false);
                }
            }
            else
            {
                created.category.set("");

                if (baseForm != null)
                {
                    created.form.set(FormUtils.copy(baseForm));
                }

                PlacementBrush.applyPlacement(created.keyframes, point, pitch, yaw, tick);
            }

            if (McpToolHelpers.hasArg(args, "label")) created.label.set(args.get("label").getAsString());
            if (McpToolHelpers.hasArg(args, "nameTag")) created.nameTag.set(args.get("nameTag").getAsString());
            if (category != null) created.category.set(category);

            applyActorFlags(created, args);
            createdIndices.add(film.replays.getList().size() - 1);
            replayIds.add(created.getId());
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);
        JsonObject out = new JsonObject();

        out.addProperty("id", film.getId());
        out.addProperty("brushMode", shape.name().toLowerCase());
        out.addProperty("count", points.size());
        out.add("createdIndices", createdIndices);
        out.add("replayIds", replayIds);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject setActor(Project film, JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);

        applyActorUpdate(film, replay, args);

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static void applyActorUpdate(Project film, Character replay, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "label")) replay.label.set(args.get("label").getAsString());
        if (McpToolHelpers.hasArg(args, "nameTag")) replay.nameTag.set(args.get("nameTag").getAsString());

        if (McpToolHelpers.hasArg(args, "category"))
        {
            String cat = args.get("category").getAsString();
            replay.category.set(cat);
            ensureAndExpandCategory(film, cat);
        }

        applyActorFlags(replay, args);

        if (McpToolHelpers.hasArg(args, "formId"))
        {
            replay.form.set(createForm(args.get("formId").getAsString(), McpToolHelpers.optionalString(args, "model")));
        }
        else if (McpToolHelpers.hasArg(args, "model") && replay.form.get() instanceof ModelForm mf)
        {
            mf.model.set(args.get("model").getAsString());
        }
    }


    private static void ensureAndExpandCategory(Project film, String rawCategory)
    {
        ensureAndExpandCategory(film.replayCategories, rawCategory);
    }


    public static void ensureAndExpandCategory(Categories categories, String rawCategory)
    {
        String normalized = Character.normalizeCategory(rawCategory);

        if (normalized == null || normalized.isEmpty())
        {
            return;
        }

        boolean existed = categories.getByPath(normalized) != null;
        categories.ensure(normalized);

        if (!existed)
        {
            String cursor = normalized;

            while (!cursor.isEmpty())
            {
                categories.setExpanded(cursor, true);
                int slash = cursor.lastIndexOf('/');
                cursor = slash >= 0 ? cursor.substring(0, slash) : "";
            }
        }
    }


    private static void applyActorFlags(Character replay, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "enabled")) replay.enabled.set(args.get("enabled").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "processCpu")) replay.processCpu.set(args.get("processCpu").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "actor")) replay.actor.set(args.get("actor").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "fp")) replay.fp.set(args.get("fp").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "povHandPhysics")) replay.povHandPhysics.set(args.get("povHandPhysics").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "povEnabled")) replay.povEnabled.set(args.get("povEnabled").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "povCameraShake")) replay.povCameraShake.set(args.get("povCameraShake").getAsBoolean());

        if (McpToolHelpers.hasArg(args, "followCurveEnabled")
            && replay.get(CurveForm.FOLLOW_ENABLED) instanceof ValueBoolean followEnabled)
        {
            followEnabled.set(args.get("followCurveEnabled").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "followCurveTarget")
            && replay.get(CurveForm.FOLLOW_TARGET) instanceof ValueInt followTarget)
        {
            followTarget.set(args.get("followCurveTarget").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "followCurveAlign")
            && replay.get(CurveForm.FOLLOW_ALIGN) instanceof ValueBoolean followAlign)
        {
            followAlign.set(args.get("followCurveAlign").getAsBoolean());
        }
    }


    private static JsonObject removeActor(Project film, int replayIndex)
    {
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        film.replays.remove(replay);
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("removedIndex", replayIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject duplicateActor(Project film, JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        int count = Math.max(1, Math.min(100, McpToolHelpers.optionalInt(args, "count", 1)));
        Character source = McpToolHelpers.requireReplay(film, replayIndex);
        String targetCategory = McpToolHelpers.optionalString(args, "category");

        if (targetCategory != null && !targetCategory.isEmpty())
        {
            ensureAndExpandCategory(film, targetCategory);
        }

        JsonArray createdIndices = new JsonArray();
        String lastReplayId = "";

        for (int i = 0; i < count; i++)
        {
            Character copy = film.replays.addReplay();
            lastReplayId = copy.getId();
            copy.fromData(source.toData());

            if (targetCategory != null)
            {
                copy.category.set(targetCategory);
            }

            if (count > 1)
            {
                copy.fp.set(false);
            }

            createdIndices.add(film.replays.getList().size() - 1);
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("newReplayIndex", createdIndices.get(createdIndices.size() - 1).getAsInt());
        out.addProperty("replayId", lastReplayId);
        out.add("indices", createdIndices);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject batchSetActors(Project film, JsonObject args)
    {
        if (!args.has("indices") || !args.get("indices").isJsonArray())
        {
            throw new IllegalArgumentException("Missing required array parameter: indices");
        }

        int updated = 0;

        for (JsonElement el : args.getAsJsonArray("indices"))
        {
            Character replay = McpToolHelpers.requireReplay(film, el.getAsInt());
            applyActorUpdate(film, replay, args);
            updated++;
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("updated", updated);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject bakeActor(Project film, JsonObject args)
    {
        McpToolHelpers.ClientBakeBridge bridge = McpToolHelpers.getClientBakeBridge();

        if (bridge == null)
        {
            throw new IllegalStateException("Baking requires a running Minecraft client");
        }

        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);

        return McpDispatcher.runOnClient(() -> bridge.bakeReplay(film, replay, replayIndex, args));
    }


    private static JsonObject handleKeyframe(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        Project film = McpToolHelpers.resolveFilm(args);
        String source = McpToolHelpers.optionalString(args, "source", autoDetectSource(args)).toLowerCase();

        if ("tracks".equals(action))
        {
            Character replay = McpToolHelpers.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex"));

            return listAvailableTracks(film.getId(), replay);
        }

        if ("list".equals(action))
        {
            return listUnifiedKeyframes(film, source, args);
        }

        if ("set".equals(action))
        {
            return setSingleKeyframe(film, source, args);
        }

        if ("set_bulk".equals(action) || "bulk".equals(action))
        {
            return setBulkKeyframes(film, source, args);
        }

        if ("delete".equals(action))
        {
            return deleteUnifiedKeyframe(film, source, args);
        }

        if ("curve".equals(action))
        {
            KeyframeChannel<?> ch = resolveOrCreateChannel(film, source, args, false);
            Keyframe<?> kf = findKeyframe(ch, args);
            BbsCameraVfxMcpTools.applyCurveInterpArgs(kf, args);
            McpToolHelpers.saveFilm(film.getId(), film);

            return buildCurveOut(kf);
        }

        if ("simplify".equals(action) || "shift".equals(action) || "insert_space".equals(action) || "copy_range".equals(action) || "channel_op".equals(action))
        {
            String op = "channel_op".equals(action) ? McpToolHelpers.optionalString(args, "subAction", "simplify").toLowerCase() : action;

            return applyChannelOp(film, source, op, args);
        }

        throw new IllegalArgumentException("Unsupported bbs_keyframe action: " + action);
    }


    private static String autoDetectSource(JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "clipIndex"))
        {
            return "camera_clip";
        }

        if (McpToolHelpers.hasArg(args, "property") || McpToolHelpers.hasArg(args, "formPath"))
        {
            return "replay_property";
        }

        return "replay_entity";
    }


    private static JsonObject listAvailableTracks(String filmId, Character replay)
    {
        JsonArray entityArr = new JsonArray();

        for (BaseValue val : replay.keyframes.getAll())
        {
            if (val instanceof KeyframeChannel<?> ch)
            {
                JsonObject item = new JsonObject();
                item.addProperty("channel", ch.getId());
                item.addProperty("count", ch.getKeyframes().size());
                entityArr.add(item);
            }
        }

        JsonArray propArr = new JsonArray();

        for (Map.Entry<TrackId, KeyframeChannel> entry : replay.properties.tracks.entrySet())
        {
            JsonObject item = new JsonObject();
            item.addProperty("track", entry.getKey().toKey());
            item.addProperty("factory", entry.getValue().getFactory().getClass().getSimpleName());
            item.addProperty("count", entry.getValue().getKeyframes().size());
            propArr.add(item);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.add("entityChannels", entityArr);
        out.add("propertyTracks", propArr);

        return out;
    }


    private static JsonObject listUnifiedKeyframes(Project film, String source, JsonObject args)
    {
        if ("replay_entity".equals(source) && !McpToolHelpers.hasArg(args, "channel"))
        {
            Character replay = McpToolHelpers.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex"));
            JsonObject channels = new JsonObject();

            for (BaseValue val : replay.keyframes.getAll())
            {
                if (val instanceof KeyframeChannel<?> ch && !ch.isEmpty())
                {
                    channels.add(ch.getId(), serializeChannel(ch));
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("id", film.getId());
            out.add("channels", channels);

            return out;
        }

        KeyframeChannel<?> ch = resolveOrCreateChannel(film, source, args, false);
        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("channel", ch.getId());
        out.add("keyframes", serializeChannel(ch));

        return out;
    }


    private static <T> JsonArray serializeChannel(KeyframeChannel<T> ch)
    {
        JsonArray arr = new JsonArray();
        List<Keyframe<T>> list = ch.getList();

        for (int i = 0; i < list.size(); i++)
        {
            Keyframe<T> kf = list.get(i);
            JsonObject ko = new JsonObject();
            ko.addProperty("index", i);
            ko.addProperty("tick", kf.getTick());
            ko.addProperty("interp", kf.getInterpolation().getKey());
            ko.addProperty("value", DataToString.toString(ch.getFactory().toData(kf.getValue()), true));
            arr.add(ko);
        }

        return arr;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject setSingleKeyframe(Project film, String source, JsonObject args)
    {
        KeyframeChannel ch = resolveOrCreateChannel(film, source, args, true);
        float tick = McpToolHelpers.hasArg(args, "tick") ? args.get("tick").getAsFloat() : 0F;
        Object val = BbsAnimationMcpTools.parseFactoryValue(ch.getFactory(), args.get("value"));
        int idx = ch.insert(tick, val);

        BbsAnimationMcpTools.applyOptionalInterp(ch, idx, args);

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("channel", ch.getId());
        out.addProperty("keyframeIndex", idx);
        out.addProperty("tick", tick);
        out.addProperty("saved", saved);

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject setBulkKeyframes(Project film, String source, JsonObject args)
    {
        JsonArray entries = BbsAnimationMcpTools.requireArray(args, "entries");
        JsonObject baseArgs = new JsonObject();
        boolean explicitSource = McpToolHelpers.hasArg(args, "source");
        int inserted = 0;

        for (Map.Entry<String, JsonElement> e : args.entrySet())
        {
            if (!"entries".equals(e.getKey()))
            {
                baseArgs.add(e.getKey(), e.getValue());
            }
        }

        for (JsonElement el : entries)
        {
            JsonObject entry = el.getAsJsonObject();
            JsonObject merged = baseArgs.deepCopy();

            for (Map.Entry<String, JsonElement> e : entry.entrySet())
            {
                merged.add(e.getKey(), e.getValue());
            }

            String entrySource = explicitSource
                ? source
                : McpToolHelpers.optionalString(merged, "source", autoDetectSource(merged)).toLowerCase();
            KeyframeChannel ch = resolveOrCreateChannel(film, entrySource, merged, true);
            float tick = MinecraftServerTools.requireFloat(merged, "tick");
            Object val = BbsAnimationMcpTools.parseFactoryValue(ch.getFactory(), merged.get("value"));
            int idx = ch.insert(tick, val);
            BbsAnimationMcpTools.applyOptionalInterp(ch, idx, merged);
            inserted++;
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("inserted", inserted);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject deleteUnifiedKeyframe(Project film, String source, JsonObject args)
    {
        KeyframeChannel<?> ch = resolveOrCreateChannel(film, source, args, false);
        int removed = 0;

        if (McpToolHelpers.hasArg(args, "index"))
        {
            int idx = args.get("index").getAsInt();

            if (idx < 0 || idx >= ch.getList().size())
            {
                throw new IllegalArgumentException("Invalid keyframe index: " + idx);
            }

            ch.remove(idx);
            removed = 1;
        }
        else if (McpToolHelpers.hasArg(args, "tick"))
        {
            float target = args.get("tick").getAsFloat();

            for (int i = ch.getList().size() - 1; i >= 0; i--)
            {
                if (Math.abs(ch.getList().get(i).getTick() - target) < 0.001F)
                {
                    ch.remove(i);
                    removed++;
                }
            }
        }
        else
        {
            throw new IllegalArgumentException("Provide index or tick to delete");
        }

        boolean saved = removed > 0 && McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("removed", removed);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject applyChannelOp(Project film, String source, String op, JsonObject args)
    {
        KeyframeChannel<?> ch = resolveOrCreateChannel(film, source, args, false);
        JsonObject out = new JsonObject();

        switch (op)
        {
            case "simplify" ->
            {
                int before = ch.getKeyframes().size();
                ch.simplify();
                out.addProperty("before", before);
                out.addProperty("after", ch.getKeyframes().size());
            }
            case "shift" ->
            {
                float offset = MinecraftServerTools.requireFloat(args, "offset");
                ch.moveX(offset);
                out.addProperty("offset", offset);
                out.addProperty("count", ch.getKeyframes().size());
            }
            case "insert_space" ->
            {
                int where = MinecraftServerTools.requireInt(args, "where");
                int ticks = MinecraftServerTools.requireInt(args, "ticks");
                ch.insertSpace(where, ticks);
                out.addProperty("where", where);
                out.addProperty("ticks", ticks);
            }
            case "copy_range" ->
            {
                int destTick = MinecraftServerTools.requireInt(args, "destTick");
                int start = MinecraftServerTools.requireInt(args, "rangeStart");
                int end = MinecraftServerTools.requireInt(args, "rangeEnd");
                ch.copyOverRange(ch, destTick, start, end);
                out.addProperty("destTick", destTick);
                out.addProperty("count", ch.getKeyframes().size());
            }
            default -> throw new IllegalArgumentException("Unsupported channel op: " + op);
        }

        out.addProperty("saved", McpToolHelpers.saveFilm(film.getId(), film));

        return out;
    }


    private static KeyframeChannel<?> resolveOrCreateChannel(Project film, String source, JsonObject args, boolean create)
    {
        if ("camera_clip".equals(source))
        {
            String channelName = MinecraftServerTools.requireString(args, "channel");
            Clip clip = BbsCameraVfxMcpTools.requireCameraClip(film, MinecraftServerTools.requireInt(args, "clipIndex"));
            BaseValue v = clip.get(channelName);

            if (!(v instanceof KeyframeChannel<?> ch))
            {
                throw new IllegalArgumentException("Unknown camera clip channel: " + channelName);
            }

            return ch;
        }

        Character replay = McpToolHelpers.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex"));

        if ("replay_property".equals(source))
        {
            String formPath = McpToolHelpers.optionalString(args, "formPath", "");
            String propOrTrack = McpToolHelpers.optionalString(args, "property", McpToolHelpers.optionalString(args, "channel"));

            if (propOrTrack == null || propOrTrack.isEmpty())
            {
                throw new IllegalArgumentException("Missing required property or channel track name");
            }

            TrackId tid = (!formPath.isEmpty() || !propOrTrack.contains("."))
                ? TrackId.property(formPath, propOrTrack)
                : TrackId.parse(propOrTrack);
            KeyframeChannel<?> ch = create && replay.form.get() != null
                ? replay.properties.getOrCreate(replay.form.get(), tid)
                : replay.properties.get(tid);

            if (ch == null)
            {
                throw new IllegalArgumentException("Unknown/unkeyframeable property track: " + tid.toKey());
            }

            return ch;
        }

        String channelName = MinecraftServerTools.requireString(args, "channel");
        BaseValue raw = replay.keyframes.get(channelName);

        if (!(raw instanceof KeyframeChannel<?> ch))
        {
            throw new IllegalArgumentException("Unknown replay entity channel: " + channelName);
        }

        return ch;
    }


    private static Keyframe<?> findKeyframe(KeyframeChannel<?> ch, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "index"))
        {
            int idx = args.get("index").getAsInt();

            if (idx < 0 || idx >= ch.getKeyframes().size())
            {
                throw new IllegalArgumentException("Invalid keyframe index: " + idx);
            }

            return ch.get(idx);
        }

        float tick = MinecraftServerTools.requireFloat(args, "tick");

        for (Keyframe<?> kf : ch.getKeyframes())
        {
            if (Math.abs(kf.getTick() - tick) < 0.001F)
            {
                return kf;
            }
        }

        throw new IllegalArgumentException("No keyframe found at tick: " + tick);
    }


    private static JsonObject buildCurveOut(Keyframe<?> kf)
    {
        JsonObject out = new JsonObject();
        out.addProperty("tick", kf.getTick());
        out.addProperty("interp", kf.getInterpolation().getKey());
        out.addProperty("lx", kf.lx);
        out.addProperty("ly", kf.ly);
        out.addProperty("rx", kf.rx);
        out.addProperty("ry", kf.ry);
        out.addProperty("saved", true);

        return out;
    }


    public static IInterp parseInterp(String name)
    {
        IInterp interp = Interpolations.MAP.get(name.toLowerCase());

        if (interp == null)
        {
            throw new IllegalArgumentException("Unknown interpolation: " + name);
        }

        return interp;
    }


    static Form createForm(String formId, String model)
    {
        Link link = formId.contains(":") ? Link.create(formId) : Link.bbs(formId);
        Form form = BBSMod.getForms().create(link);

        if (form == null)
        {
            throw new IllegalArgumentException("Unknown formId: " + formId);
        }

        if (model != null && form instanceof ModelForm mf)
        {
            mf.model.set(model);
        }

        return form;
    }


    private static JsonObject actorSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "list | get | add | place | set | remove | duplicate | batch_set | bake",
            "id", "string", "Film ID (falls back to open film)",
            "replayIndex", "integer", "0-based replay index (template source for place/duplicate)",
            "label", "string", "Replay display label",
            "nameTag", "string", "Overhead nametag",
            "category", "string", "Replay category folder path (auto-created in film)",
            "formId", "string", "Form type ID (default bbs:model)",
            "model", "string", "Model key (when formId is bbs:model)",
            "x", "number", "Initial/center X (add/place)",
            "y", "number", "Initial/center Y (add/place)",
            "z", "number", "Initial/center Z (add/place)",
            "yaw", "number", "Initial/fixed yaw in degrees (add/place)",
            "pitch", "number", "Initial/fixed pitch in degrees (add/place)",
            "tick", "integer", "Initial keyframe tick (place, default 0)",
            "brushMode", "string", "Brush formation (place): single | circle | ring | arc | square | grid | line | spiral | scatter",
            "radius", "number", "Brush radius in blocks (place, default 3)",
            "spacing", "number", "Brush spacing for grid/line (place, default 2)",
            "seed", "integer", "Scatter brush RNG seed (place, default 1)",
            "enabled", "boolean", "Replay enabled",
            "processCpu", "boolean", "When false (default), skips CPU tick/frame updates while hidden or culled when Character Cap (LOD) is active; has no effect when Character Cap is off",
            "actor", "boolean", "Replay is world actor",
            "fp", "boolean", "First-person playback replay",
            "povHandPhysics", "boolean", "POV hand physics toggle",
            "povEnabled", "boolean", "POV HUD/overlay playback enabled",
            "povCameraShake", "boolean", "POV camera shake toggle",
            "followCurveEnabled", "boolean", "Attach replay to a 3D Curve or chained replay",
            "followCurveTarget", "integer", "Target replay index for follow-curve chaining (-1 clears)",
            "followCurveAlign", "boolean", "Align replay rotation along the followed curve tangent",
            "count", "integer", "Count (duplicate 1..100, or place 1..64)",
            "mode", "string", "Bake mode: ik | look_at | physics (bake)",
            "from", "integer", "Bake start tick",
            "to", "integer", "Bake end tick",
            "step", "integer", "Bake tick step",
            "formPath", "string", "Nested body-part path for bake",
            "chains", "string", "IK chain filter for bake"
        );
        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "indices", "integer", "Replay indices for batch_set");

        return schema;
    }


    private static JsonObject keyframeSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "list | tracks | set | set_bulk | delete | curve | simplify | shift | insert_space | copy_range",
            "source", "string", "replay_entity (default) | replay_property | camera_clip",
            "id", "string", "Film ID (falls back to open film)",
            "replayIndex", "integer", "Replay index (for replay_entity/replay_property/tracks)",
            "clipIndex", "integer", "Camera clip index (for camera_clip)",
            "formPath", "string", "Optional body-part path (for replay_property)",
            "property", "string", "Form property name (for replay_property, e.g. transform, color, visible)",
            "channel", "string", "Channel/TrackId key (e.g. x, yaw, pose.bones.right_arm, fov)",
            "tick", "number", "Keyframe tick",
            "value", "string", "Keyframe value (number, boolean, JSON, or SNBT string)",
            "index", "integer", "Keyframe index (for delete/curve)",
            "interp", "string", "Interpolation key (e.g. linear, cubic_inout, bezier, back_out)",
            "v1", "number", "Easing arg v1",
            "v2", "number", "Easing arg v2",
            "v3", "number", "Easing arg v3",
            "v4", "number", "Easing arg v4",
            "lx", "number", "Left Bezier handle X",
            "ly", "number", "Left Bezier handle Y",
            "rx", "number", "Right Bezier handle X",
            "ry", "number", "Right Bezier handle Y",
            "duration", "number", "Keyframe hold duration",
            "motionShift", "number", "Motion shift (-0.49..0.49)",
            "shape", "string", "SQUARE | CIRCLE | TRIANGLE | DIAMOND | TRI_STAR | FOUR_STAR | FIVE_STAR | SIX_STAR",
            "offset", "number", "Tick offset (shift)",
            "where", "integer", "Insert tick (insert_space)",
            "ticks", "integer", "Ticks to insert (insert_space)",
            "destTick", "integer", "Destination tick (copy_range)",
            "rangeStart", "integer", "Source start tick (copy_range)",
            "rangeEnd", "integer", "Source end tick (copy_range)"
        );
        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "entries", "object", "Bulk entries [{channel?, property?, tick, value, interp?}]");

        return schema;
    }
}
