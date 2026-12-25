package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.StringKeyframeFactory;

import java.util.List;
import java.util.Map;

/**
 * Shared helpers for replay action timelines, POV action timelines, and clip-owned keyframe channels,
 * unified under the {@code bbs_clip} MCP tool.
 */
public class BbsPovMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        /* Consolidated into bbs_clip in BbsCameraVfxMcpTools. */
    }


    public static JsonObject handleReplayActions(JsonObject args, String action, boolean pov)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        Clips clips = pov ? replay.povActions : replay.actions;
        IFactory<Clip, ClipFactoryData> factory = clips.getFactory();

        if ("list".equals(action))
        {
            return listClipsResult(filmId, replayIndex, clips);
        }

        if ("get".equals(action))
        {
            int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
            Clip clip = requireClip(clips, clipIndex);
            JsonObject out = serializeActionClip(clipIndex, clip);
            out.addProperty("id", filmId);
            out.addProperty("replayIndex", replayIndex);

            return out;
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

        if ("duplicate".equals(action))
        {
            int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
            Clip src = requireClip(clips, clipIndex);
            Link type = factory.getType(src);
            Clip copy = factory.create(type);
            copy.fromData(src.toData());

            if (McpToolHelpers.hasArg(args, "tick"))
            {
                copy.tick.set(args.get("tick").getAsInt());
            }

            if (McpToolHelpers.hasArg(args, "layer"))
            {
                copy.layer.set(args.get("layer").getAsInt());
            }

            clips.addClip(copy);
            boolean saved = McpToolHelpers.saveFilm(filmId, film);
            JsonObject out = new JsonObject();
            out.addProperty("id", filmId);
            out.addProperty("replayIndex", replayIndex);
            out.addProperty("clipIndex", clips.get().indexOf(copy));
            out.addProperty("saved", saved);

            return out;
        }

        if ("clip_keyframe".equals(action) || (pov && "add_keyframe".equals(action)))
        {
            String subAction = McpToolHelpers.optionalString(args, "subAction", "add").toLowerCase();

            if ("list".equals(subAction))
            {
                return listClipChannelKeyframes(filmId, clips, MinecraftServerTools.requireInt(args, "clipIndex"), MinecraftServerTools.requireString(args, "channel"));
            }

            if ("delete".equals(subAction))
            {
                int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
                Clip clip = requireClip(clips, clipIndex);
                KeyframeChannel<?> ch = requireChannel(clip, MinecraftServerTools.requireString(args, "channel"));
                int removed = deleteChannelKeyframe(ch, args);
                boolean saved = McpToolHelpers.saveFilm(filmId, film);
                JsonObject out = new JsonObject();
                out.addProperty("id", filmId);
                out.addProperty("clipIndex", clipIndex);
                out.addProperty("removed", removed);
                out.addProperty("saved", saved);

                return out;
            }

            return addClipKeyframe(args, filmId, film, clips);
        }

        throw new IllegalArgumentException("Unsupported timeline clip action: " + action);
    }


    private static JsonObject serializeActionClip(int index, Clip clip)
    {
        JsonObject co = new JsonObject();
        co.addProperty("index", index);
        co.addProperty("type", clip.getClass().getSimpleName());
        co.addProperty("tick", clip.tick.get());
        co.addProperty("duration", clip.duration.get());
        co.addProperty("layer", clip.layer.get());
        co.addProperty("enabled", clip.enabled.get());
        co.addProperty("data", DataToString.toString(clip.toData()));

        return co;
    }


    private static JsonObject listClipsResult(String filmId, int replayIndex, Clips clips)
    {
        JsonArray arr = new JsonArray();
        int i = 0;

        for (Clip clip : clips.get())
        {
            arr.add(serializeActionClip(i++, clip));
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.add("clips", arr);

        return out;
    }


    private static JsonObject addActionClip(JsonObject args, String filmId, Project film, int replayIndex, Clips clips, IFactory<Clip, ClipFactoryData> factory, boolean pov)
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

        ClipsPanelSettings.applyDefaults(clip);

        clip.tick.set(tick);
        clip.duration.set(Math.max(1, duration));
        applyClipArgs(clip, args);
        clips.addClip(clip);

        boolean saved = McpToolHelpers.saveFilm(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("clipIndex", clips.get().size() - 1);
        out.addProperty("type", link.toString());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject setActionClip(JsonObject args, String filmId, Project film, int replayIndex, Clips clips)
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

        boolean saved = McpToolHelpers.saveFilm(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeActionClip(JsonObject args, String filmId, Project film, int replayIndex, Clips clips)
    {
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        Clip clip = requireClip(clips, clipIndex);

        clips.remove(clip);

        boolean saved = McpToolHelpers.saveFilm(filmId, film);
        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("removedIndex", clipIndex);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject addClipKeyframe(JsonObject args, String filmId, Project film, Clips clips)
    {
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String channelName = MinecraftServerTools.requireString(args, "channel");
        float tick = MinecraftServerTools.requireFloat(args, "tick");
        Clip clip = requireClip(clips, clipIndex);
        KeyframeChannel<?> channel = requireChannel(clip, channelName);
        int kfIndex = insertKeyframeValue(channel, tick, args.get("value"));
        boolean saved = McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("channel", channelName);
        out.addProperty("keyframeIndex", kfIndex);
        out.addProperty("saved", saved);

        return out;
    }


    public static JsonObject handleCameraClipKeyframe(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String subAction = McpToolHelpers.optionalString(args, "subAction", McpToolHelpers.optionalString(args, "action", "list"));
        String channelName = MinecraftServerTools.requireString(args, "channel");
        Clip clip = requireClip(film.camera, clipIndex);
        KeyframeChannel<?> channel = requireChannel(clip, channelName);

        if ("list".equals(subAction))
        {
            return listClipChannelKeyframes(filmId, film.camera, clipIndex, channelName);
        }

        if ("add".equals(subAction))
        {
            float tick = MinecraftServerTools.requireFloat(args, "tick");
            int kfIndex = insertKeyframeValue(channel, tick, args.get("value"));
            boolean saved = McpToolHelpers.saveFilm(filmId, film);
            JsonObject out = new JsonObject();

            out.addProperty("id", filmId);
            out.addProperty("clipIndex", clipIndex);
            out.addProperty("channel", channelName);
            out.addProperty("keyframeIndex", kfIndex);
            out.addProperty("saved", saved);

            return out;
        }

        if ("delete".equals(subAction))
        {
            int removed = deleteChannelKeyframe(channel, args);
            boolean saved = McpToolHelpers.saveFilm(filmId, film);
            JsonObject out = new JsonObject();

            out.addProperty("id", filmId);
            out.addProperty("clipIndex", clipIndex);
            out.addProperty("channel", channelName);
            out.addProperty("removed", removed);
            out.addProperty("saved", saved);

            return out;
        }

        throw new IllegalArgumentException("Unsupported clip_keyframe subAction: " + subAction);
    }


    private static JsonObject listClipChannelKeyframes(String filmId, Clips clips, int clipIndex, String channelName)
    {
        Clip clip = requireClip(clips, clipIndex);
        KeyframeChannel<?> channel = requireChannel(clip, channelName);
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

        if (!(value instanceof KeyframeChannel<?>) && clip.get("channels") instanceof ValueGroup channels)
        {
            value = channels.get(channelName);
        }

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

        BaseType data = null;

        if (rawValue.isJsonPrimitive() && rawValue.getAsJsonPrimitive().isString())
        {
            String rawStr = rawValue.getAsString();

            if (!(channel.getFactory() instanceof StringKeyframeFactory))
            {
                data = DataToString.fromString(rawStr);
            }

            if (data == null)
            {
                data = DataToString.fromString("\"" + rawStr.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
            }
        }
        else
        {
            data = DataToString.fromString(rawValue.toString());
        }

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
}
