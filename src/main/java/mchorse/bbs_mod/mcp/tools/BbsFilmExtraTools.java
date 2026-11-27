package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpManager;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extended common BBS MCP tools for film management, replay CRUD, bulk keyframes, camera clips, audio, and batching.
 */
public class BbsFilmExtraTools
{
    public static void register(McpToolRegistry registry)
    {
        registerFilmTools(registry);
        registerReplayTools(registry);
        registerKeyframeTools(registry);
        registerCameraAndAudioTools(registry);

        registry.register(new McpTool(
            "bbs_batch",
            "Execute a sequence of MCP tool calls in one request (respects read-only mode).",
            true,
            batchSchema(),
            (args) -> McpProtocol.textResult(runBatch(registry, args).toString())
        ));

        registry.register(new McpTool(
            "bbs_script",
            "Execute multi-step MCP script supporting $prev.<key> and $step[i].<key> substitution from prior steps.",
            true,
            batchSchema(),
            (args) -> McpProtocol.textResult(runBatch(registry, args).toString())
        ));
    }


    private static void registerFilmTools(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_delete",
            "Delete a saved BBS film by ID.",
            true,
            idSchema("Film ID"),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() ->
                {
                    JsonObject out = new JsonObject();
                    out.addProperty("id", id);
                    out.addProperty("deleted", BBSMod.getFilms().delete(id));

                    return out;
                }).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_film_duplicate",
            "Duplicate an existing BBS film to a new ID.",
            true,
            twoIdsSchema("Source film ID", "New film ID"),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");
                String newId = MinecraftServerTools.requireString(args, "newId");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> duplicateFilm(id, newId)).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_film_rename",
            "Rename a saved BBS film.",
            true,
            twoIdsSchema("Current film ID", "New film ID"),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");
                String newId = MinecraftServerTools.requireString(args, "newId");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() ->
                {
                    JsonObject out = new JsonObject();
                    out.addProperty("id", id);
                    out.addProperty("newId", newId);
                    out.addProperty("renamed", BBSMod.getFilms().rename(id, newId));

                    return out;
                }).toString());
            }
        ));
    }


    private static void registerReplayTools(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_replay_add",
            "Add a new replay to a film with optional formId, model, label, and initial x/y/z.",
            true,
            replayAddSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> addReplay(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_remove",
            "Remove a replay from a film by replayIndex.",
            true,
            replayTargetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> removeReplay(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_duplicate",
            "Duplicate an existing replay in a film by replayIndex.",
            true,
            replayTargetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> duplicateReplay(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_set",
            "Update replay label, nameTag, enabled, actor, fp, povHandPhysics, povEnabled, povCameraShake, formId, or model.",
            true,
            replaySetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> setReplay(args)).toString())
        ));

        BbsPovMcpTools.register(registry);
    }


    private static void registerKeyframeTools(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_keyframes_add_bulk",
            "Insert multiple keyframes ({channel, tick, value, interp?}) into a replay in one call.",
            true,
            bulkKeyframesSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> addKeyframesBulk(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_keyframe_list",
            "List keyframes in a replay (optionally filtered by channel).",
            false,
            keyframeListSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> listKeyframes(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_keyframe_delete",
            "Delete a keyframe from a replay channel by index or tick.",
            true,
            keyframeDeleteSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> deleteKeyframe(args)).toString())
        ));
    }


    private static void registerCameraAndAudioTools(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_camera_add_clip",
            "Add a camera clip (idle, dolly, orbit, shake, look, tracker, audio, etc.) to a film.",
            true,
            cameraAddClipSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> addCameraClip(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_remove_clip",
            "Remove a camera clip from a film by clip index.",
            true,
            cameraRemoveClipSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> removeCameraClip(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_audio_list",
            "List available sound assets and audio clips in a film (if id provided).",
            false,
            audioListSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> listAudio(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_audio_add",
            "Add an AudioClip to a film's camera timeline.",
            true,
            audioAddSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> addAudioClip(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_audio_remove",
            "Remove an AudioClip from a film's camera timeline by clip index.",
            true,
            cameraRemoveClipSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> removeAudioClip(args)).toString())
        ));
    }


    private static JsonObject duplicateFilm(String id, String newId)
    {
        Film film = requireFilm(id);

        boolean saved = BBSMod.getFilms().save(newId, film.toData().asMap());
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("newId", newId);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject addReplay(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        Film film = requireFilm(filmId);
        Replay replay = film.replays.addReplay();

        if (args.has("label") && !args.get("label").isJsonNull())
        {
            replay.label.set(args.get("label").getAsString());
        }

        String formId = args.has("formId") && !args.get("formId").isJsonNull()
            ? args.get("formId").getAsString()
            : "bbs:model";
        Form form = createForm(formId, args.has("model") && !args.get("model").isJsonNull() ? args.get("model").getAsString() : null);

        if (form != null)
        {
            replay.form.set(form);
        }

        if (args.has("x") && !args.get("x").isJsonNull())
        {
            replay.keyframes.x.insert(0F, args.get("x").getAsDouble());
        }

        if (args.has("y") && !args.get("y").isJsonNull())
        {
            replay.keyframes.y.insert(0F, args.get("y").getAsDouble());
        }

        if (args.has("z") && !args.get("z").isJsonNull())
        {
            replay.keyframes.z.insert(0F, args.get("z").getAsDouble());
        }

        int index = film.replays.getList().size() - 1;
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", index);
        out.addProperty("replayId", replay.getId());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeReplay(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Film film = requireFilm(filmId);
        Replay replay = requireReplay(film, replayIndex);

        film.replays.remove(replay);
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("removedIndex", replayIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject duplicateReplay(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Film film = requireFilm(filmId);
        Replay source = requireReplay(film, replayIndex);

        Replay copy = film.replays.addReplay();
        String newReplayId = copy.getId();
        copy.fromData(source.toData());
        int newIndex = film.replays.getList().size() - 1;
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("newReplayIndex", newIndex);
        out.addProperty("replayId", newReplayId);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject setReplay(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Film film = requireFilm(filmId);
        Replay replay = requireReplay(film, replayIndex);

        if (args.has("label") && !args.get("label").isJsonNull())
        {
            replay.label.set(args.get("label").getAsString());
        }

        if (args.has("nameTag") && !args.get("nameTag").isJsonNull())
        {
            replay.nameTag.set(args.get("nameTag").getAsString());
        }

        if (args.has("enabled") && !args.get("enabled").isJsonNull())
        {
            replay.enabled.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("actor") && !args.get("actor").isJsonNull())
        {
            replay.actor.set(args.get("actor").getAsBoolean());
        }

        if (args.has("fp") && !args.get("fp").isJsonNull())
        {
            replay.fp.set(args.get("fp").getAsBoolean());
        }

        if (args.has("povHandPhysics") && !args.get("povHandPhysics").isJsonNull())
        {
            replay.povHandPhysics.set(args.get("povHandPhysics").getAsBoolean());
        }

        if (args.has("povEnabled") && !args.get("povEnabled").isJsonNull())
        {
            replay.povEnabled.set(args.get("povEnabled").getAsBoolean());
        }

        if (args.has("povCameraShake") && !args.get("povCameraShake").isJsonNull())
        {
            replay.povCameraShake.set(args.get("povCameraShake").getAsBoolean());
        }

        if (args.has("formId") && !args.get("formId").isJsonNull())
        {
            String model = args.has("model") && !args.get("model").isJsonNull() ? args.get("model").getAsString() : null;
            replay.form.set(createForm(args.get("formId").getAsString(), model));
        }
        else if (args.has("model") && !args.get("model").isJsonNull() && replay.form.get() instanceof ModelForm mf)
        {
            mf.model.set(args.get("model").getAsString());
        }

        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject addKeyframesBulk(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");

        if (!args.has("entries") || !args.get("entries").isJsonArray())
        {
            throw new IllegalArgumentException("Missing required array parameter: entries");
        }

        Film film = requireFilm(filmId);
        Replay replay = requireReplay(film, replayIndex);
        JsonArray entries = args.getAsJsonArray("entries");
        int inserted = 0;

        for (JsonElement el : entries)
        {
            if (!el.isJsonObject())
            {
                throw new IllegalArgumentException("Each entry must be an object");
            }

            JsonObject entry = el.getAsJsonObject();
            String channelName = MinecraftServerTools.requireString(entry, "channel");
            float tick = MinecraftServerTools.requireFloat(entry, "tick");
            BaseValue rawChannel = replay.keyframes.get(channelName);

            if (!(rawChannel instanceof KeyframeChannel channel))
            {
                throw new IllegalArgumentException("Unknown replay keyframe channel: " + channelName);
            }

            int idx = BbsCommonTools.insertKeyframeValue(channel, tick, entry.get("value"));

            if (entry.has("interp") && !entry.get("interp").isJsonNull())
            {
                IInterp interp = parseInterp(entry.get("interp").getAsString());
                ((Keyframe<?>) channel.get(idx)).getInterpolation().setInterp(interp);
            }

            inserted++;
        }

        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("inserted", inserted);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listKeyframes(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String filterChannel = args.has("channel") && !args.get("channel").isJsonNull()
            ? args.get("channel").getAsString()
            : null;
        Film film = requireFilm(filmId);
        Replay replay = requireReplay(film, replayIndex);

        JsonObject channels = new JsonObject();

        for (BaseValue val : replay.keyframes.getAll())
        {
            if (!(val instanceof KeyframeChannel<?> channel))
            {
                continue;
            }

            if (filterChannel != null && !filterChannel.equals(channel.getId()))
            {
                continue;
            }

            if (filterChannel == null && channel.isEmpty())
            {
                continue;
            }

            JsonArray arr = new JsonArray();
            List<? extends Keyframe<?>> list = channel.getList();

            for (int i = 0; i < list.size(); i++)
            {
                Keyframe<?> kf = list.get(i);
                JsonObject ko = new JsonObject();
                ko.addProperty("index", i);
                ko.addProperty("tick", kf.getTick());
                ko.addProperty("value", String.valueOf(kf.getValue()));
                ko.addProperty("interp", kf.getInterpolation().getInterp().getKey());
                arr.add(ko);
            }

            channels.add(channel.getId(), arr);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.add("channels", channels);

        return out;
    }


    private static JsonObject deleteKeyframe(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String channelName = MinecraftServerTools.requireString(args, "channel");
        Film film = requireFilm(filmId);
        Replay replay = requireReplay(film, replayIndex);
        BaseValue rawChannel = replay.keyframes.get(channelName);

        if (!(rawChannel instanceof KeyframeChannel<?> channel))
        {
            throw new IllegalArgumentException("Unknown replay keyframe channel: " + channelName);
        }

        int removedIndex = -1;

        if (args.has("index") && !args.get("index").isJsonNull())
        {
            int index = args.get("index").getAsInt();

            if (index < 0 || index >= channel.getList().size())
            {
                throw new IllegalArgumentException("Invalid keyframe index: " + index);
            }

            channel.remove(index);
            removedIndex = index;
        }
        else if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            float tick = args.get("tick").getAsFloat();
            List<? extends Keyframe<?>> list = channel.getList();

            for (int i = 0; i < list.size(); i++)
            {
                if (Math.abs(list.get(i).getTick() - tick) < 0.001F)
                {
                    channel.remove(i);
                    removedIndex = i;
                    break;
                }
            }
        }
        else
        {
            throw new IllegalArgumentException("Provide index or tick to delete");
        }

        boolean saved = removedIndex >= 0 && BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();
        out.addProperty("removedIndex", removedIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject addCameraClip(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        String type = MinecraftServerTools.requireString(args, "type");
        int tick = MinecraftServerTools.requireInt(args, "tick");
        int duration = MinecraftServerTools.requireInt(args, "duration");
        Film film = requireFilm(filmId);

        Link link = type.contains(":") ? Link.create(type) : Link.bbs(type);
        Clip clip = BBSMod.getFactoryCameraClips().create(link);

        if (clip == null)
        {
            throw new IllegalArgumentException("Unknown camera clip type: " + type);
        }

        ClipsPanelSettings.applyDefaults(clip);
        clip.tick.set(tick);
        clip.duration.set(duration);

        if (args.has("layer") && !args.get("layer").isJsonNull())
        {
            clip.layer.set(args.get("layer").getAsInt());
        }

        if (args.has("data") && !args.get("data").isJsonNull())
        {
            MapType map = DataToString.mapFromString(args.get("data").getAsString());

            if (map != null)
            {
                clip.fromData(map);
                clip.tick.set(tick);
                clip.duration.set(duration);
            }
        }

        film.camera.addClip(clip);
        int index = film.camera.get().size() - 1;
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("clipIndex", index);
        out.addProperty("type", link.toString());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeCameraClip(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int index = MinecraftServerTools.requireInt(args, "index");
        Film film = requireFilm(filmId);
        List<Clip> clips = film.camera.get();

        if (index < 0 || index >= clips.size())
        {
            throw new IllegalArgumentException("Invalid clip index: " + index);
        }

        film.camera.remove(clips.get(index));
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("removedIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listAudio(JsonObject args)
    {
        JsonObject out = new JsonObject();
        Collection<Link> sounds = BBSMod.getProvider().getLinksFromPath(Link.assets("sounds"), true);
        JsonArray assetArr = new JsonArray();

        for (Link l : sounds)
        {
            if (AudioReader.isSupported(l.path.toLowerCase(Locale.ROOT)))
            {
                assetArr.add(l.toString());
            }
        }

        out.add("assets", assetArr);

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            Film film = requireFilm(args.get("id").getAsString());
            JsonArray clips = new JsonArray();

            for (Clip clip : film.camera.get())
            {
                if (clip instanceof AudioClip ac)
                {
                    JsonObject co = new JsonObject();
                    co.addProperty("tick", ac.tick.get());
                    co.addProperty("duration", ac.duration.get());
                    co.addProperty("audio", ac.audio.get() != null ? ac.audio.get().toString() : "");
                    clips.add(co);
                }
            }

            out.add("filmClips", clips);
        }

        return out;
    }


    private static JsonObject addAudioClip(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        String audio = MinecraftServerTools.requireString(args, "audio");
        int tick = MinecraftServerTools.requireInt(args, "tick");
        int duration = MinecraftServerTools.requireInt(args, "duration");
        Film film = requireFilm(filmId);

        AudioClip clip = new AudioClip();
        clip.audio.set(Link.create(audio));
        clip.tick.set(tick);
        clip.duration.set(duration);

        if (args.has("layer") && !args.get("layer").isJsonNull())
        {
            clip.layer.set(args.get("layer").getAsInt());
        }

        film.camera.addClip(clip);
        int index = film.camera.get().size() - 1;
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("clipIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeAudioClip(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int index = MinecraftServerTools.requireInt(args, "index");
        Film film = requireFilm(filmId);
        List<Clip> clips = film.camera.get();

        if (index < 0 || index >= clips.size() || !(clips.get(index) instanceof AudioClip))
        {
            throw new IllegalArgumentException("Invalid AudioClip index: " + index);
        }

        film.camera.remove(clips.get(index));
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("removedIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject runBatch(McpToolRegistry registry, JsonObject args) throws Exception
    {
        if (!args.has("steps") || !args.get("steps").isJsonArray())
        {
            throw new IllegalArgumentException("Missing required array parameter: steps");
        }

        boolean readOnly = McpManager.getInstance().getServer().isReadOnly();
        JsonArray steps = args.getAsJsonArray("steps");
        JsonArray results = new JsonArray();
        List<JsonObject> stepOutputs = new ArrayList<>();

        for (JsonElement el : steps)
        {
            if (!el.isJsonObject())
            {
                throw new IllegalArgumentException("Each batch step must be an object");
            }

            JsonObject step = el.getAsJsonObject();
            String toolName = MinecraftServerTools.requireString(step, "tool");

            if ("bbs_batch".equals(toolName) || "bbs_script".equals(toolName))
            {
                throw new IllegalArgumentException("Recursive batch/script call is not allowed");
            }

            McpTool tool = registry.get(toolName);

            if (tool == null)
            {
                throw new IllegalArgumentException("Unknown tool in batch: " + toolName);
            }

            if (readOnly && tool.isMutating())
            {
                throw new IllegalStateException("Read-only mode blocks mutating tool in batch: " + toolName);
            }

            JsonObject stepArgs = step.has("arguments") && step.get("arguments").isJsonObject()
                ? resolveVars(step.getAsJsonObject("arguments"), stepOutputs).getAsJsonObject()
                : new JsonObject();
            JsonObject res = tool.getHandler().handle(stepArgs);
            stepOutputs.add(extractJsonOutput(res));

            JsonObject item = new JsonObject();
            item.addProperty("tool", toolName);
            item.add("result", res);
            results.add(item);
        }

        JsonObject out = new JsonObject();
        out.addProperty("executed", results.size());
        out.add("results", results);

        return out;
    }


    private static JsonObject extractJsonOutput(JsonObject toolResult)
    {
        try
        {
            if (toolResult != null && toolResult.has("content") && toolResult.get("content").isJsonArray())
            {
                JsonArray arr = toolResult.getAsJsonArray("content");

                if (!arr.isEmpty() && arr.get(0).isJsonObject() && arr.get(0).getAsJsonObject().has("text"))
                {
                    JsonElement parsed = JsonParser.parseString(arr.get(0).getAsJsonObject().get("text").getAsString());

                    if (parsed != null && parsed.isJsonObject())
                    {
                        return parsed.getAsJsonObject();
                    }
                }
            }
        }
        catch (Exception ignored)
        {
        }

        return new JsonObject();
    }


    private static JsonElement resolveVars(JsonElement el, List<JsonObject> outputs)
    {
        if (el.isJsonObject())
        {
            JsonObject copy = new JsonObject();

            for (Map.Entry<String, JsonElement> entry : el.getAsJsonObject().entrySet())
            {
                copy.add(entry.getKey(), resolveVars(entry.getValue(), outputs));
            }

            return copy;
        }

        if (el.isJsonArray())
        {
            JsonArray copy = new JsonArray();

            for (JsonElement item : el.getAsJsonArray())
            {
                copy.add(resolveVars(item, outputs));
            }

            return copy;
        }

        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString())
        {
            String s = el.getAsString();

            if (s.startsWith("$prev.") && !outputs.isEmpty())
            {
                String key = s.substring(6);
                JsonObject prev = outputs.get(outputs.size() - 1);

                if (prev.has(key))
                {
                    return prev.get(key);
                }
            }
            else if (s.startsWith("$step["))
            {
                int close = s.indexOf("].");

                if (close > 6)
                {
                    int idx = Integer.parseInt(s.substring(6, close));
                    String key = s.substring(close + 2);

                    if (idx >= 0 && idx < outputs.size() && outputs.get(idx).has(key))
                    {
                        return outputs.get(idx).get(key);
                    }
                }
            }
        }

        return el;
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


    private static Form createForm(String formId, String model)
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


    private static Film requireFilm(String filmId)
    {
        return BbsCommonTools.loadFilmOrThrow(filmId);
    }


    private static Replay requireReplay(Film film, int replayIndex)
    {
        List<Replay> list = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= list.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        return list.get(replayIndex);
    }


    private static JsonObject idSchema(String desc)
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "id", "string", desc);
        MinecraftServerTools.setRequired(schema, "id");

        return schema;
    }


    private static JsonObject twoIdsSchema(String desc1, String desc2)
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", desc1);
        MinecraftServerTools.addProp(props, "newId", "string", desc2);
        MinecraftServerTools.setRequired(schema, "id", "newId");

        return schema;
    }


    private static JsonObject replayAddSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "formId", "string", "Form ID (default bbs:model)");
        MinecraftServerTools.addProp(props, "model", "string", "Model key if ModelForm");
        MinecraftServerTools.addProp(props, "label", "string", "Replay label");
        MinecraftServerTools.addProp(props, "x", "number", "Initial X");
        MinecraftServerTools.addProp(props, "y", "number", "Initial Y");
        MinecraftServerTools.addProp(props, "z", "number", "Initial Z");
        MinecraftServerTools.setRequired(schema, "id");

        return schema;
    }


    private static JsonObject replayTargetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.setRequired(schema, "id", "replayIndex");

        return schema;
    }


    private static JsonObject replaySetSchema()
    {
        JsonObject schema = replayTargetSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "label", "string", "New label");
        MinecraftServerTools.addProp(props, "nameTag", "string", "In-world name tag & death message actor name");
        MinecraftServerTools.addProp(props, "enabled", "boolean", "Enabled flag");
        MinecraftServerTools.addProp(props, "actor", "boolean", "Spawn server ActorEntity");
        MinecraftServerTools.addProp(props, "fp", "boolean", "First-person actor flag");
        MinecraftServerTools.addProp(props, "povHandPhysics", "boolean", "Auto-generate kinematic physics colliders for POV hands and attached POV bodyparts");
        MinecraftServerTools.addProp(props, "povEnabled", "boolean", "Enable POV recording/playback");
        MinecraftServerTools.addProp(props, "povCameraShake", "boolean", "Enable POV camera shake");
        MinecraftServerTools.addProp(props, "formId", "string", "Replace form by ID");
        MinecraftServerTools.addProp(props, "model", "string", "Set ModelForm model key");

        return schema;
    }


    private static JsonObject bulkKeyframesSchema()
    {
        JsonObject schema = replayTargetSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        JsonObject arr = new JsonObject();
        arr.addProperty("type", "array");
        arr.addProperty("description", "Array of {channel, tick, value, interp?}");
        props.add("entries", arr);
        MinecraftServerTools.setRequired(schema, "id", "replayIndex", "entries");

        return schema;
    }


    private static JsonObject keyframeListSchema()
    {
        JsonObject schema = replayTargetSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "channel", "string", "Optional channel filter");

        return schema;
    }


    private static JsonObject keyframeDeleteSchema()
    {
        JsonObject schema = replayTargetSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "channel", "string", "Channel name");
        MinecraftServerTools.addProp(props, "index", "integer", "Keyframe index");
        MinecraftServerTools.addProp(props, "tick", "number", "Keyframe tick");
        MinecraftServerTools.setRequired(schema, "id", "replayIndex", "channel");

        return schema;
    }


    private static JsonObject cameraAddClipSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "type", "string", "Clip type (idle, dolly, orbit, shake, look, tracker, audio, pov, etc.)");
        MinecraftServerTools.addProp(props, "tick", "integer", "Start tick");
        MinecraftServerTools.addProp(props, "duration", "integer", "Duration in ticks");
        MinecraftServerTools.addProp(props, "layer", "integer", "Track layer");
        MinecraftServerTools.addProp(props, "data", "string", "Optional SNBT/JSON clip data");
        MinecraftServerTools.setRequired(schema, "id", "type", "tick", "duration");

        return schema;
    }


    private static JsonObject cameraRemoveClipSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "index", "integer", "Clip index");
        MinecraftServerTools.setRequired(schema, "id", "index");

        return schema;
    }


    private static JsonObject audioListSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "id", "string", "Optional film ID");

        return schema;
    }


    private static JsonObject audioAddSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "audio", "string", "Audio asset Link (e.g. assets:sounds/...)");
        MinecraftServerTools.addProp(props, "tick", "integer", "Start tick");
        MinecraftServerTools.addProp(props, "duration", "integer", "Duration in ticks");
        MinecraftServerTools.addProp(props, "layer", "integer", "Track layer");
        MinecraftServerTools.setRequired(schema, "id", "audio", "tick", "duration");

        return schema;
    }


    private static JsonObject batchSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        JsonObject arr = new JsonObject();
        arr.addProperty("type", "array");
        arr.addProperty("description", "Array of {tool, arguments}");
        props.add("steps", arr);
        MinecraftServerTools.setRequired(schema, "steps");

        return schema;
    }
}
