package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.pov.actions.PovActionTimelineFactory;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.clips.Envelope;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.KeyframeStyle;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Consolidated MCP tool {@code bbs_clip} unifying camera clips, screen VFX, audio clips,
 * PathClip point editing, envelopes, replay actions, POV actions, and clip-owned keyframe channels.
 */
public class BbsCameraVfxMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_clip",
            "Unified timeline clip manager for camera, screen VFX, audio, replay actions, and POV actions (types, list, get, add, set, remove, duplicate, path, envelope, clip_keyframe, audio_assets).",
            true,
            clipSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleClip(args)).toString())
        ));
    }


    private static JsonObject handleClip(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        String timeline = McpToolHelpers.optionalString(args, "timeline", "camera").toLowerCase();

        if ("types".equals(action))
        {
            return listClipTypes(args, timeline);
        }

        if ("audio_assets".equals(action))
        {
            return listAudioAssets();
        }

        if ("actions".equals(timeline))
        {
            return BbsPovMcpTools.handleReplayActions(args, action, false);
        }

        if ("pov_actions".equals(timeline))
        {
            return BbsPovMcpTools.handleReplayActions(args, action, true);
        }

        if (!"camera".equals(timeline))
        {
            throw new IllegalArgumentException("Unknown timeline: " + timeline + " (expected camera, actions, or pov_actions)");
        }

        return switch (action)
        {
            case "list" -> listCameraClips(McpToolHelpers.resolveFilm(args), args);
            case "get" -> getCameraClip(McpToolHelpers.resolveFilm(args), args);
            case "add" -> addCameraClip(McpToolHelpers.resolveFilm(args), args);
            case "set" -> setCameraClip(McpToolHelpers.resolveFilm(args), args);
            case "remove" -> removeCameraClip(McpToolHelpers.resolveFilm(args), args);
            case "duplicate" -> duplicateCameraClip(McpToolHelpers.resolveFilm(args), args);
            case "path" -> handleCameraPath(McpToolHelpers.resolveFilm(args), args);
            case "envelope" -> handleClipEnvelope(McpToolHelpers.resolveFilm(args), args);
            case "clip_keyframe" -> BbsPovMcpTools.handleCameraClipKeyframe(args);
            default -> throw new IllegalArgumentException("Unsupported bbs_clip action: " + action);
        };
    }


    private static JsonObject listClipTypes(JsonObject args, String timeline)
    {
        IFactory<Clip, ClipFactoryData> factory = resolveFactory(timeline);
        JsonObject out = new JsonObject();
        String requested = McpToolHelpers.optionalString(args, "type");

        if (requested != null && !requested.isEmpty())
        {
            Link link = requested.contains(":") ? Link.create(requested) : Link.bbs(requested);
            Clip sample = factory.create(link);

            if (sample == null)
            {
                throw new IllegalArgumentException("Unknown clip type for " + timeline + ": " + requested);
            }

            out.addProperty("timeline", timeline);
            out.addProperty("type", link.toString());
            out.addProperty("class", sample.getClass().getSimpleName());

            JsonObject props = new JsonObject();

            for (BaseValue v : sample.getAll())
            {
                JsonObject p = new JsonObject();
                p.addProperty("valueClass", v.getClass().getSimpleName());
                p.addProperty("default", DataToString.toString(v.toData(), true));
                props.add(v.getId(), p);
            }

            out.add("properties", props);

            return out;
        }

        JsonArray clipTypes = new JsonArray();

        for (Link key : factory.getKeys())
        {
            ClipFactoryData data = factory.getData(key);

            if (data != null && data.hidden)
            {
                continue;
            }

            clipTypes.add(key.toString());
        }

        JsonArray interps = new JsonArray();

        for (String key : Interpolations.MAP.keySet())
        {
            interps.add(key);
        }

        out.addProperty("timeline", timeline);
        out.addProperty("clipCount", clipTypes.size());
        out.add("clipTypes", clipTypes);
        out.add("interpolations", interps);

        return out;
    }


    private static IFactory<Clip, ClipFactoryData> resolveFactory(String timeline)
    {
        if ("actions".equals(timeline))
        {
            return BBSMod.getFactoryActionClips();
        }

        if ("pov_actions".equals(timeline))
        {
            PovActionTimelineFactory.setup();

            return RecordedPovActions.FACTORY;
        }

        return BBSMod.getFactoryCameraClips();
    }


    private static JsonObject listAudioAssets()
    {
        Collection<Link> sounds = BBSMod.getProvider().getLinksFromPath(Link.assets("sounds"), true);
        JsonArray assetArr = new JsonArray();

        for (Link l : sounds)
        {
            if (AudioReader.isSupported(l.path.toLowerCase(Locale.ROOT)))
            {
                assetArr.add(l.toString());
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", assetArr.size());
        out.add("assets", assetArr);

        return out;
    }


    private static JsonObject listCameraClips(Film film, JsonObject args)
    {
        boolean includeData = McpToolHelpers.optionalBool(args, "includeData", false);
        Integer filterTick = McpToolHelpers.hasArg(args, "tick") ? args.get("tick").getAsInt() : null;
        String filterType = McpToolHelpers.optionalString(args, "type");
        JsonArray arr = new JsonArray();
        List<Clip> clips = film.camera.get();

        for (int i = 0; i < clips.size(); i++)
        {
            Clip clip = clips.get(i);

            if (filterTick != null && !clip.isInside(filterTick))
            {
                continue;
            }

            Link type = BBSMod.getFactoryCameraClips().getType(clip);

            if (filterType != null && !filterType.isEmpty() && (type == null || !type.toString().contains(filterType)))
            {
                continue;
            }

            arr.add(serializeCameraClip(i, clip, type, includeData));
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("totalDuration", film.camera.calculateDuration());
        out.addProperty("count", arr.size());
        out.add("clips", arr);

        return out;
    }


    private static JsonObject getCameraClip(Film film, JsonObject args)
    {
        int index = resolveClipIndex(args);
        Clip clip = requireCameraClip(film, index);
        Link type = BBSMod.getFactoryCameraClips().getType(clip);
        JsonObject out = serializeCameraClip(index, clip, type, true);
        out.addProperty("id", film.getId());
        out.add("envelope", serializeEnvelope(film.getId(), index, clip.envelope));

        if (clip instanceof PathClip pathClip)
        {
            out.add("path", serializePathClip(film.getId(), index, pathClip));
        }

        return out;
    }


    private static JsonObject serializeCameraClip(int index, Clip clip, Link type, boolean includeData)
    {
        JsonObject co = new JsonObject();
        co.addProperty("index", index);
        co.addProperty("type", type != null ? type.toString() : clip.getClass().getSimpleName());
        co.addProperty("class", clip.getClass().getSimpleName());
        co.addProperty("tick", clip.tick.get());
        co.addProperty("duration", clip.duration.get());
        co.addProperty("layer", clip.layer.get());
        co.addProperty("enabled", clip.enabled.get());
        co.addProperty("title", clip.title.get());

        if (clip instanceof AudioClip ac && ac.audio.get() != null)
        {
            co.addProperty("audio", ac.audio.get().toString());
        }

        if (includeData)
        {
            co.addProperty("data", DataToString.toString(clip.toData(), true));
        }

        return co;
    }


    private static JsonObject addCameraClip(Film film, JsonObject args)
    {
        String type = MinecraftServerTools.requireString(args, "type");
        int tick = MinecraftServerTools.requireInt(args, "tick");
        int duration = MinecraftServerTools.requireInt(args, "duration");
        Link link = type.contains(":") ? Link.create(type) : Link.bbs(type);
        Clip clip = BBSMod.getFactoryCameraClips().create(link);

        if (clip == null)
        {
            throw new IllegalArgumentException("Unknown camera clip type: " + type);
        }

        ClipsPanelSettings.applyDefaults(clip);
        clip.tick.set(tick);
        clip.duration.set(duration);
        applyClipFieldsAndEnvelope(clip, args);
        applyAudioShortcut(clip, args);

        film.camera.addClip(clip);
        int index = film.camera.get().indexOf(clip);
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("clipIndex", index);
        out.addProperty("type", link.toString());
        out.addProperty("tick", clip.tick.get());
        out.addProperty("duration", clip.duration.get());
        out.addProperty("layer", clip.layer.get());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject setCameraClip(Film film, JsonObject args)
    {
        int index = resolveClipIndex(args);
        Clip clip = requireCameraClip(film, index);

        if (McpToolHelpers.hasArg(args, "tick"))
        {
            clip.tick.set(args.get("tick").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "duration"))
        {
            clip.duration.set(args.get("duration").getAsInt());
        }

        applyClipFieldsAndEnvelope(clip, args);
        applyAudioShortcut(clip, args);

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("clipIndex", index);
        out.addProperty("tick", clip.tick.get());
        out.addProperty("duration", clip.duration.get());
        out.addProperty("layer", clip.layer.get());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeCameraClip(Film film, JsonObject args)
    {
        int index = resolveClipIndex(args);
        Clip clip = requireCameraClip(film, index);
        film.camera.remove(clip);
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("removedIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject duplicateCameraClip(Film film, JsonObject args)
    {
        int index = resolveClipIndex(args);
        Clip source = requireCameraClip(film, index);
        Link type = BBSMod.getFactoryCameraClips().getType(source);
        Clip copy = BBSMod.getFactoryCameraClips().create(type);

        if (copy == null)
        {
            throw new IllegalStateException("Cannot duplicate clip of type: " + source.getClass().getSimpleName());
        }

        copy.fromData(source.toData());

        if (McpToolHelpers.hasArg(args, "tick"))
        {
            copy.tick.set(args.get("tick").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "layer"))
        {
            copy.layer.set(args.get("layer").getAsInt());
        }

        film.camera.addClip(copy);
        int newIndex = film.camera.get().indexOf(copy);
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("clipIndex", newIndex);
        out.addProperty("tick", copy.tick.get());
        out.addProperty("layer", copy.layer.get());
        out.addProperty("saved", saved);

        return out;
    }


    private static void applyAudioShortcut(Clip clip, JsonObject args)
    {
        if (clip instanceof AudioClip ac && McpToolHelpers.hasArg(args, "audio"))
        {
            ac.audio.set(Link.create(args.get("audio").getAsString()));
        }
    }


    private static JsonObject handleCameraPath(Film film, JsonObject args)
    {
        int clipIndex = resolveClipIndex(args);
        String subAction = McpToolHelpers.optionalString(args, "subAction", "list").toLowerCase();
        Clip clip = requireCameraClip(film, clipIndex);

        if (!(clip instanceof PathClip pathClip))
        {
            throw new IllegalArgumentException("Clip at index " + clipIndex + " is not a PathClip (" + clip.getClass().getSimpleName() + ")");
        }

        if ("list".equals(subAction))
        {
            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        if ("add".equals(subAction))
        {
            Position pos = parsePosition(args, null);

            if (McpToolHelpers.hasArg(args, "index"))
            {
                pathClip.points.add(args.get("index").getAsInt(), pos);
            }
            else
            {
                pathClip.points.add(pos);
            }

            McpToolHelpers.saveFilm(film.getId(), film);

            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        if ("set".equals(subAction))
        {
            int idx = MinecraftServerTools.requireInt(args, "index");

            if (idx < 0 || idx >= pathClip.points.size())
            {
                throw new IllegalArgumentException("Invalid point index: " + idx);
            }

            Position current = pathClip.points.get(idx);
            current.set(parsePosition(args, current));
            McpToolHelpers.saveFilm(film.getId(), film);

            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        if ("remove".equals(subAction))
        {
            int idx = MinecraftServerTools.requireInt(args, "index");

            if (idx < 0 || idx >= pathClip.points.size())
            {
                throw new IllegalArgumentException("Invalid point index: " + idx);
            }

            pathClip.points.remove(idx);
            McpToolHelpers.saveFilm(film.getId(), film);

            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        if ("reorder".equals(subAction))
        {
            int from = MinecraftServerTools.requireInt(args, "index");
            int to = MinecraftServerTools.requireInt(args, "toIndex");
            int size = pathClip.points.size();

            if (from < 0 || from >= size || to < 0 || to >= size)
            {
                throw new IllegalArgumentException("Invalid point reorder indices: " + from + " -> " + to);
            }

            pathClip.points.move(from, to);
            McpToolHelpers.saveFilm(film.getId(), film);

            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        if ("set_interp".equals(subAction))
        {
            if (McpToolHelpers.hasArg(args, "pointInterp"))
            {
                pathClip.interpolationPoint.setInterp(Interpolations.get(args.get("pointInterp").getAsString()));
            }

            if (McpToolHelpers.hasArg(args, "angleInterp"))
            {
                pathClip.interpolationAngle.setInterp(Interpolations.get(args.get("angleInterp").getAsString()));
            }

            McpToolHelpers.saveFilm(film.getId(), film);

            return serializePathClip(film.getId(), clipIndex, pathClip);
        }

        throw new IllegalArgumentException("Unsupported path subAction: " + subAction);
    }


    private static JsonObject serializePathClip(String filmId, int clipIndex, PathClip pathClip)
    {
        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("pointInterp", pathClip.interpolationPoint.getKey());
        out.addProperty("angleInterp", pathClip.interpolationAngle.getKey());

        JsonArray pts = new JsonArray();

        for (int i = 0; i < pathClip.points.size(); i++)
        {
            Position p = pathClip.points.get(i);
            JsonObject po = new JsonObject();
            po.addProperty("index", i);
            po.addProperty("x", p.point.x);
            po.addProperty("y", p.point.y);
            po.addProperty("z", p.point.z);
            po.addProperty("yaw", p.angle.yaw);
            po.addProperty("pitch", p.angle.pitch);
            po.addProperty("roll", p.angle.roll);
            po.addProperty("fov", p.angle.fov);
            pts.add(po);
        }

        out.add("points", pts);

        return out;
    }


    public static Position parsePosition(JsonObject args, Position base)
    {
        Position pos = base != null ? base.copy() : new Position();

        if (McpToolHelpers.hasArg(args, "x")) pos.point.x = args.get("x").getAsDouble();
        if (McpToolHelpers.hasArg(args, "y")) pos.point.y = args.get("y").getAsDouble();
        if (McpToolHelpers.hasArg(args, "z")) pos.point.z = args.get("z").getAsDouble();
        if (McpToolHelpers.hasArg(args, "yaw")) pos.angle.yaw = args.get("yaw").getAsFloat();
        if (McpToolHelpers.hasArg(args, "pitch")) pos.angle.pitch = args.get("pitch").getAsFloat();
        if (McpToolHelpers.hasArg(args, "roll")) pos.angle.roll = args.get("roll").getAsFloat();
        if (McpToolHelpers.hasArg(args, "fov")) pos.angle.fov = args.get("fov").getAsFloat();

        return pos;
    }


    private static JsonObject handleClipEnvelope(Film film, JsonObject args)
    {
        int clipIndex = resolveClipIndex(args);
        String subAction = McpToolHelpers.optionalString(args, "subAction", "get").toLowerCase();
        Clip clip = requireCameraClip(film, clipIndex);
        Envelope env = clip.envelope;

        if ("set".equals(subAction))
        {
            applyEnvelopeArgs(env, args);
            McpToolHelpers.saveFilm(film.getId(), film);
        }
        else if (!"get".equals(subAction))
        {
            throw new IllegalArgumentException("Unsupported envelope subAction: " + subAction);
        }

        return serializeEnvelope(film.getId(), clipIndex, env);
    }


    public static void applyEnvelopeArgs(Envelope env, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "enabled")) env.enabled.set(args.get("enabled").getAsBoolean());
        if (McpToolHelpers.hasArg(args, "mode")) env.mode.set(args.get("mode").getAsInt());
        if (McpToolHelpers.hasArg(args, "fadeIn")) env.fadeIn.set(args.get("fadeIn").getAsFloat());
        if (McpToolHelpers.hasArg(args, "fadeOut")) env.fadeOut.set(args.get("fadeOut").getAsFloat());
        if (McpToolHelpers.hasArg(args, "pre")) env.pre.setInterp(Interpolations.get(args.get("pre").getAsString()));
        if (McpToolHelpers.hasArg(args, "post")) env.post.setInterp(Interpolations.get(args.get("post").getAsString()));
        if (McpToolHelpers.hasArg(args, "keyframes")) env.keyframes.set(args.get("keyframes").getAsBoolean());

        if (args.has("points") && args.get("points").isJsonArray())
        {
            env.channel.removeAll();

            for (JsonElement el : args.getAsJsonArray("points"))
            {
                JsonObject pt = el.getAsJsonObject();
                int idx = env.channel.insert(pt.get("tick").getAsFloat(), pt.get("value").getAsDouble());

                if (idx >= 0 && McpToolHelpers.hasArg(pt, "interp"))
                {
                    env.channel.get(idx).getInterpolation().setInterp(Interpolations.get(pt.get("interp").getAsString()));
                }
            }
        }
    }


    private static JsonObject serializeEnvelope(String filmId, int clipIndex, Envelope env)
    {
        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("enabled", env.enabled.get());
        out.addProperty("mode", env.mode.get());
        out.addProperty("fadeIn", env.fadeIn.get());
        out.addProperty("fadeOut", env.fadeOut.get());
        out.addProperty("pre", env.pre.getKey());
        out.addProperty("post", env.post.getKey());
        out.addProperty("keyframes", env.keyframes.get());

        JsonArray pts = new JsonArray();

        for (Keyframe<Double> kf : env.channel.getKeyframes())
        {
            JsonObject p = new JsonObject();
            p.addProperty("tick", kf.getTick());
            p.addProperty("value", kf.getValue());
            p.addProperty("interp", kf.getInterpolation().getKey());
            pts.add(p);
        }

        out.add("points", pts);

        return out;
    }


    public static void applyCurveInterpArgs(Keyframe<?> kf, JsonObject args)
    {
        kf.preNotify();

        if (McpToolHelpers.hasArg(args, "interp")) kf.getInterpolation().setInterp(Interpolations.get(args.get("interp").getAsString()));
        if (McpToolHelpers.hasArg(args, "v1")) kf.getInterpolation().setV1(args.get("v1").getAsDouble());
        if (McpToolHelpers.hasArg(args, "v2")) kf.getInterpolation().setV2(args.get("v2").getAsDouble());
        if (McpToolHelpers.hasArg(args, "v3")) kf.getInterpolation().setV3(args.get("v3").getAsDouble());
        if (McpToolHelpers.hasArg(args, "v4")) kf.getInterpolation().setV4(args.get("v4").getAsDouble());
        if (McpToolHelpers.hasArg(args, "lx")) kf.lx = args.get("lx").getAsFloat();
        if (McpToolHelpers.hasArg(args, "ly")) kf.ly = args.get("ly").getAsFloat();
        if (McpToolHelpers.hasArg(args, "rx")) kf.rx = args.get("rx").getAsFloat();
        if (McpToolHelpers.hasArg(args, "ry")) kf.ry = args.get("ry").getAsFloat();
        if (McpToolHelpers.hasArg(args, "duration")) kf.setDuration(args.get("duration").getAsFloat());
        if (McpToolHelpers.hasArg(args, "motionShift")) kf.setMotionShift(args.get("motionShift").getAsFloat());

        if (McpToolHelpers.hasArg(args, "shape"))
        {
            KeyframeStyle style = kf.getStyle().copy();
            style.setShape(KeyframeShape.valueOf(args.get("shape").getAsString().toUpperCase(Locale.ROOT)));
            kf.setStyle(style);
        }

        kf.postNotify();
    }


    private static void applyClipFieldsAndEnvelope(Clip clip, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "title"))
        {
            clip.title.set(args.get("title").getAsString());
        }

        BbsPovMcpTools.applyClipArgs(clip, args);

        if (args.has("envelope") && args.get("envelope").isJsonObject())
        {
            applyEnvelopeArgs(clip.envelope, args.getAsJsonObject("envelope"));
        }
    }


    private static int resolveClipIndex(JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "clipIndex"))
        {
            return args.get("clipIndex").getAsInt();
        }

        return MinecraftServerTools.requireInt(args, "index");
    }


    public static Clip requireCameraClip(Film film, int index)
    {
        List<Clip> clips = film.camera.get();

        if (index < 0 || index >= clips.size())
        {
            throw new IllegalArgumentException("Invalid clipIndex: " + index);
        }

        return clips.get(index);
    }


    private static JsonObject clipSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "types | list | get | add | set | remove | duplicate | path | envelope | clip_keyframe | audio_assets",
            "timeline", "string", "camera (default — camera/VFX/audio) | actions (replay actions) | pov_actions (replay POV actions)",
            "id", "string", "Film ID (falls back to open film)",
            "replayIndex", "integer", "Replay index (required for timeline='actions' or 'pov_actions')",
            "clipIndex", "integer", "Clip index on timeline (alias: index)",
            "index", "integer", "Point index (path) or clip index alias",
            "subAction", "string", "Sub-action for path (list|add|set|remove|reorder|set_interp), envelope (get|set), clip_keyframe (list|add|delete)",
            "type", "string", "Clip type ID (e.g. bbs:path, bbs:idle, bbs:color, bbs:subtitle, bbs:audio, damage, chat)",
            "tick", "integer", "Start tick (or filter tick on list; relative tick on clip_keyframe)",
            "duration", "integer", "Clip duration in ticks",
            "layer", "integer", "Timeline track layer",
            "enabled", "boolean", "Enabled flag",
            "title", "string", "Clip title label",
            "audio", "string", "Audio asset Link for AudioClip (e.g. bbs:sounds/music.ogg)",
            "data", "string", "Optional SNBT/JSON clip data string",
            "includeData", "boolean", "Include serialized SNBT data in list (default false)",
            "toIndex", "integer", "Target index for path reorder",
            "x", "number", "Path point X",
            "y", "number", "Path point Y",
            "z", "number", "Path point Z",
            "yaw", "number", "Path point yaw",
            "pitch", "number", "Path point pitch",
            "roll", "number", "Path point roll",
            "fov", "number", "Path point FOV",
            "pointInterp", "string", "Path point interpolation key",
            "angleInterp", "string", "Path angle interpolation key",
            "fadeIn", "number", "Envelope fade-in ticks",
            "fadeOut", "number", "Envelope fade-out ticks",
            "pre", "string", "Envelope pre interpolation key",
            "post", "string", "Envelope post interpolation key",
            "mode", "integer", "Envelope mode (0=both, 1=in, 2=out)",
            "keyframes", "boolean", "Use custom keyframe curve for envelope",
            "channel", "string", "Clip keyframe channel (e.g. executed_text, fov_keyframes)",
            "value", "string", "Keyframe value for clip_keyframe",
            "keyframeIndex", "integer", "Keyframe index for clip_keyframe delete"
        );
        McpToolHelpers.addObjectProp(schema.getAsJsonObject("properties"), "properties", "Key/value map of clip properties");
        McpToolHelpers.addObjectProp(schema.getAsJsonObject("properties"), "envelope", "Optional envelope settings object");

        return schema;
    }
}
