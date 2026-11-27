package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Map;

/**
 * MCP tools for replay action clips, POV action clips, and clip-owned keyframe channels
 * (such as {@code PovClip}'s 28 keyframe channels, {@code DamageActionClip}, {@code ChatPovActionClip},
 * and {@code MenuPovActionClip}).
 */
public class BbsPovMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_replay_actions",
            "List, add, update, or remove clips in a replay's actions timeline (damage, attack, swipe, place_block, etc.).",
            true,
            replayActionsSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleReplayActions(args, false)).toString())
        ));

        registry.register(new McpTool(
            "bbs_pov_actions",
            "List, add, update, keyframe, or remove clips in a replay's povActions timeline (chat, menu, gui, boss_bar, toast, status_effects, screen_effect, view_particle, particle_effect, camera_shake).",
            true,
            povActionsSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleReplayActions(args, true)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_clip_keyframe",
            "List, add, or delete keyframes on any camera clip's keyframe channel (e.g. PovClip hud_game_mode_keyframes, cursor_x_keyframes, death_message_keyframes).",
            true,
            cameraClipKeyframeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleCameraClipKeyframe(args)).toString())
        ));
    }


    private static JsonObject handleReplayActions(JsonObject args, boolean pov)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        List<Replay> replays = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Replay replay = replays.get(replayIndex);
        Clips clips = pov ? replay.povActions : replay.actions;
        IFactory<Clip, ClipFactoryData> factory = clips.getFactory();

        if ("list".equals(action))
        {
            return listClipsResult(filmId, replayIndex, clips);
        }

        if ("add".equals(action))
        {
            return addActionClip(args, filmId, film, replayIndex, clips, factory, pov);
        }

        if ("set".equals(action))
        {
            return setActionClip(args, filmId, film, replayIndex, clips);
        }

        if ("remove".equals(action))
        {
            return removeActionClip(args, filmId, film, replayIndex, clips);
        }

        if (pov && "add_keyframe".equals(action))
        {
            return addClipKeyframe(args, filmId, film, clips);
        }

        throw new IllegalArgumentException("Unsupported action: " + action);
    }


    private static JsonObject listClipsResult(String filmId, int replayIndex, Clips clips)
    {
        JsonArray arr = new JsonArray();
        int i = 0;

        for (Clip clip : clips.get())
        {
            JsonObject co = new JsonObject();

            co.addProperty("index", i++);
            co.addProperty("type", clip.getClass().getSimpleName());
            co.addProperty("tick", clip.tick.get());
            co.addProperty("duration", clip.duration.get());
            co.addProperty("layer", clip.layer.get());
            co.addProperty("enabled", clip.enabled.get());
            co.addProperty("data", DataToString.toString(clip.toData()));
            arr.add(co);
        }

        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.add("clips", arr);

        return out;
    }


    private static JsonObject addActionClip(JsonObject args, String filmId, Film film, int replayIndex, Clips clips, IFactory<Clip, ClipFactoryData> factory, boolean pov)
    {
        String type = MinecraftServerTools.requireString(args, "type");
        int tick = MinecraftServerTools.requireInt(args, "tick");
        int duration = args.has("duration") && !args.get("duration").isJsonNull() ? args.get("duration").getAsInt() : 1;
        Link link = type.contains(":") ? Link.create(type) : Link.bbs(type);

        if (!pov && Link.bbs("chat").equals(link))
        {
            throw new IllegalArgumentException("Legacy replay bbs:chat is hidden; use bbs_pov_actions with type='chat' instead.");
        }

        Clip clip = factory.create(link);

        if (clip == null)
        {
            throw new IllegalArgumentException("Unknown clip type: " + type);
        }

        if (pov)
        {
            ClipsPanelSettings.applyDefaults(clip);
        }

        clip.tick.set(tick);
        clip.duration.set(Math.max(1, duration));
        applyClipArgs(clip, args);
        clips.addClip(clip);

        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("clipIndex", clips.get().size() - 1);
        out.addProperty("type", link.toString());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject setActionClip(JsonObject args, String filmId, Film film, int replayIndex, Clips clips)
    {
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        Clip clip = requireClip(clips, clipIndex);

        if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            clip.tick.set(args.get("tick").getAsInt());
        }

        if (args.has("duration") && !args.get("duration").isJsonNull())
        {
            clip.duration.set(Math.max(1, args.get("duration").getAsInt()));
        }

        applyClipArgs(clip, args);

        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeActionClip(JsonObject args, String filmId, Film film, int replayIndex, Clips clips)
    {
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        Clip clip = requireClip(clips, clipIndex);

        clips.remove(clip);

        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("removedIndex", clipIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject addClipKeyframe(JsonObject args, String filmId, Film film, Clips clips)
    {
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String channelName = MinecraftServerTools.requireString(args, "channel");
        float tick = MinecraftServerTools.requireFloat(args, "tick");
        Clip clip = requireClip(clips, clipIndex);
        KeyframeChannel<?> channel = requireChannel(clip, channelName);
        int kfIndex = insertKeyframeValue(channel, tick, args.get("value"));
        boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("channel", channelName);
        out.addProperty("keyframeIndex", kfIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject handleCameraClipKeyframe(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        String channelName = MinecraftServerTools.requireString(args, "channel");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Clip clip = requireClip(film.camera, clipIndex);
        KeyframeChannel<?> channel = requireChannel(clip, channelName);

        if ("list".equals(action))
        {
            JsonArray arr = new JsonArray();
            int i = 0;

            for (Keyframe<?> kf : channel.getKeyframes())
            {
                JsonObject ko = new JsonObject();

                ko.addProperty("index", i++);
                ko.addProperty("tick", kf.getTick());
                ko.addProperty("value", String.valueOf(kf.getValue()));
                arr.add(ko);
            }

            JsonObject out = new JsonObject();

            out.addProperty("id", filmId);
            out.addProperty("clipIndex", clipIndex);
            out.addProperty("channel", channelName);
            out.add("keyframes", arr);

            return out;
        }

        if ("add".equals(action))
        {
            float tick = MinecraftServerTools.requireFloat(args, "tick");
            int kfIndex = insertKeyframeValue(channel, tick, args.get("value"));
            boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
            JsonObject out = new JsonObject();

            out.addProperty("id", filmId);
            out.addProperty("clipIndex", clipIndex);
            out.addProperty("channel", channelName);
            out.addProperty("keyframeIndex", kfIndex);
            out.addProperty("saved", saved);

            return out;
        }

        if ("delete".equals(action))
        {
            int removed = deleteChannelKeyframe(channel, args);
            boolean saved = BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
            JsonObject out = new JsonObject();

            out.addProperty("id", filmId);
            out.addProperty("clipIndex", clipIndex);
            out.addProperty("channel", channelName);
            out.addProperty("removed", removed);
            out.addProperty("saved", saved);

            return out;
        }

        throw new IllegalArgumentException("Unsupported action: " + action);
    }


    public static void applyClipArgs(Clip clip, JsonObject args)
    {
        if (args.has("layer") && !args.get("layer").isJsonNull())
        {
            clip.layer.set(args.get("layer").getAsInt());
        }

        if (args.has("enabled") && !args.get("enabled").isJsonNull())
        {
            clip.enabled.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("data") && !args.get("data").isJsonNull())
        {
            MapType map = DataToString.mapFromString(args.get("data").getAsString());

            if (map != null)
            {
                int tick = clip.tick.get();
                int duration = clip.duration.get();

                clip.fromData(map);
                clip.tick.set(tick);
                clip.duration.set(duration);
            }
        }

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : args.getAsJsonObject("properties").entrySet())
            {
                BaseValue prop = clip.get(entry.getKey());

                if (prop != null && !entry.getValue().isJsonNull())
                {
                    String raw = entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isString()
                        ? "\"" + entry.getValue().getAsString().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
                        : entry.getValue().toString();
                    BaseType parsed = DataToString.fromString(raw);

                    if (parsed != null)
                    {
                        prop.fromData(parsed);
                    }
                }
            }
        }
    }


    private static Clip requireClip(Clips clips, int clipIndex)
    {
        List<Clip> list = clips.get();

        if (clipIndex < 0 || clipIndex >= list.size())
        {
            throw new IllegalArgumentException("Invalid clipIndex: " + clipIndex);
        }

        return list.get(clipIndex);
    }


    private static KeyframeChannel<?> requireChannel(Clip clip, String channelName)
    {
        BaseValue value = clip.get(channelName);

        if (!(value instanceof KeyframeChannel<?> channel))
        {
            throw new IllegalArgumentException("Unknown keyframe channel on clip: " + channelName);
        }

        return channel;
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private static int insertKeyframeValue(KeyframeChannel channel, float tick, JsonElement rawValue)
    {
        if (rawValue == null || rawValue.isJsonNull())
        {
            throw new IllegalArgumentException("Missing required parameter: value");
        }

        String encoded = rawValue.isJsonPrimitive() && rawValue.getAsJsonPrimitive().isString()
            ? "\"" + rawValue.getAsString().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            : rawValue.toString();
        BaseType data = DataToString.fromString(encoded);
        Object parsed = data == null ? null : channel.getFactory().fromData(data);

        if (parsed == null)
        {
            throw new IllegalArgumentException("Could not parse keyframe value for channel " + channel.getId());
        }

        return channel.insert(tick, parsed);
    }


    private static int deleteChannelKeyframe(KeyframeChannel<?> channel, JsonObject args)
    {
        if (args.has("keyframeIndex") && !args.get("keyframeIndex").isJsonNull())
        {
            int idx = args.get("keyframeIndex").getAsInt();

            if (idx < 0 || idx >= channel.getKeyframes().size())
            {
                throw new IllegalArgumentException("Invalid keyframeIndex: " + idx);
            }

            channel.remove(idx);

            return 1;
        }

        if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            float tick = args.get("tick").getAsFloat();
            int removed = 0;

            for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
            {
                if (Math.abs(channel.getKeyframes().get(i).getTick() - tick) < 0.001F)
                {
                    channel.remove(i);
                    removed++;
                }
            }

            return removed;
        }

        throw new IllegalArgumentException("Specify keyframeIndex or tick to delete");
    }


    private static JsonObject replayActionsSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "action", "string", "list | add | set | remove");
        MinecraftServerTools.addProp(props, "clipIndex", "integer", "Clip index (for set/remove)");
        MinecraftServerTools.addProp(props, "type", "string", "Clip type for add (damage, attack, swipe, place_block, break_block, use_item, etc.)");
        MinecraftServerTools.addProp(props, "tick", "integer", "Start tick");
        MinecraftServerTools.addProp(props, "duration", "integer", "Duration in ticks (default 1)");
        MinecraftServerTools.addProp(props, "layer", "integer", "Track layer");
        MinecraftServerTools.addProp(props, "enabled", "boolean", "Enabled flag");
        MinecraftServerTools.addProp(props, "data", "string", "Optional SNBT/JSON clip data");
        props.add("properties", objectProperty("Optional map of clip property keys to values (e.g. damage, fatal, critical, attacker_name)"));
        MinecraftServerTools.setRequired(schema, "id", "replayIndex", "action");

        return schema;
    }


    private static JsonObject povActionsSchema()
    {
        JsonObject schema = replayActionsSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        MinecraftServerTools.addProp(props, "action", "string", "list | add | set | remove | add_keyframe");
        MinecraftServerTools.addProp(props, "type", "string", "POV clip type (chat, menu, gui, boss_bar, toast, status_effects, screen_effect, view_particle, particle_effect, camera_shake)");
        MinecraftServerTools.addProp(props, "channel", "string", "Clip keyframe channel ID for add_keyframe (e.g. executed_text, death_message, cursor_layout)");
        MinecraftServerTools.addProp(props, "value", "string", "Keyframe value for add_keyframe (number, boolean, string, or SNBT)");

        return schema;
    }


    private static JsonObject cameraClipKeyframeSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "clipIndex", "integer", "Camera clip index");
        MinecraftServerTools.addProp(props, "action", "string", "list | add | delete");
        MinecraftServerTools.addProp(props, "channel", "string", "Clip keyframe channel ID (e.g. hud_game_mode_keyframes, cursor_x_keyframes, death_message_keyframes)");
        MinecraftServerTools.addProp(props, "tick", "number", "Relative tick for add/delete");
        MinecraftServerTools.addProp(props, "value", "string", "Keyframe value for add");
        MinecraftServerTools.addProp(props, "keyframeIndex", "integer", "Keyframe index for delete");
        MinecraftServerTools.setRequired(schema, "id", "clipIndex", "action", "channel");

        return schema;
    }


    private static JsonObject objectProperty(String description)
    {
        JsonObject obj = new JsonObject();

        obj.addProperty("type", "object");
        obj.addProperty("description", description);

        return obj;
    }
}
