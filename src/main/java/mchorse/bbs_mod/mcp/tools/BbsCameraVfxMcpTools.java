package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Envelope;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.KeyframeStyle;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Common BBS MCP tools for camera clip schemas, PathClip point editing,
 * clip envelopes, keyframe curve/Bezier editing, and screen VFX / media clips.
 */
public class BbsCameraVfxMcpTools
{
    private static final Set<String> SCREEN_FX_TYPES = Set.of(
        "bbs:color", "bbs:letterbox", "bbs:vignette", "bbs:atmosphere",
        "bbs:lens_optics", "bbs:chromatic_aberration", "bbs:radial_blur",
        "bbs:halftone", "bbs:retro", "bbs:motion", "bbs:subtitle",
        "bbs:image", "bbs:video", "bbs:curve"
    );


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_camera_clip_types",
            "List all registered BBS camera/screen clip types and all 40 interpolation keys, or inspect a clip type's property schema.",
            false,
            MinecraftServerTools.schema(new String[] {},
                "type", "string", "Optional clip type ID (e.g. bbs:path, bbs:color, bbs:subtitle) to inspect properties"),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> listClipTypes(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_path",
            "Inspect or edit PathClip points and point/angle interpolation (list, add, set, remove, reorder, set_interp).",
            true,
            cameraPathSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleCameraPath(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_clip_envelope",
            "Get or set a camera clip's fade/envelope settings (enabled, mode, fadeIn, fadeOut, pre, post, keyframes).",
            true,
            clipEnvelopeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleClipEnvelope(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_keyframe_curve",
            "Edit keyframe interpolation, easing args, Bezier handles (lx/ly/rx/ry), shape, or bulk channel ops (simplify, shift, insert_space, copy_range).",
            true,
            keyframeCurveSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleKeyframeCurve(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_screen_fx",
            "List, add, update, or remove screen VFX, color grading, subtitle, and media clips on a film's camera timeline.",
            true,
            screenFxSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleScreenFx(args)).toString())
        ));
    }


    private static JsonObject listClipTypes(JsonObject args)
    {
        MapFactory<Clip, ClipFactoryData> factory = BBSMod.getFactoryCameraClips();
        JsonObject out = new JsonObject();
        String requested = BbsAnimationMcpTools.optionalString(args, "type");

        if (requested != null && !requested.isEmpty())
        {
            Link link = requested.contains(":") ? Link.create(requested) : Link.bbs(requested);
            Clip sample = factory.create(link);

            if (sample == null)
            {
                throw new IllegalArgumentException("Unknown clip type: " + requested);
            }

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

        out.addProperty("clipCount", clipTypes.size());
        out.add("clipTypes", clipTypes);
        out.add("interpolations", interps);

        return out;
    }


    private static JsonObject handleCameraPath(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Clip clip = requireCameraClip(film, clipIndex);

        if (!(clip instanceof PathClip pathClip))
        {
            throw new IllegalArgumentException("Clip at index " + clipIndex + " is not a PathClip (" + clip.getClass().getSimpleName() + ")");
        }

        if ("list".equals(action))
        {
            return serializePathClip(filmId, clipIndex, pathClip);
        }

        if ("add".equals(action))
        {
            Position pos = parsePosition(args, null);

            if (args.has("index") && !args.get("index").isJsonNull())
            {
                pathClip.points.add(args.get("index").getAsInt(), pos);
            }
            else
            {
                pathClip.points.add(pos);
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePathClip(filmId, clipIndex, pathClip);
        }

        if ("set".equals(action))
        {
            int idx = MinecraftServerTools.requireInt(args, "index");

            if (idx < 0 || idx >= pathClip.points.size())
            {
                throw new IllegalArgumentException("Invalid point index: " + idx);
            }

            Position current = pathClip.points.get(idx);
            Position updated = parsePosition(args, current);
            current.set(updated);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePathClip(filmId, clipIndex, pathClip);
        }

        if ("remove".equals(action))
        {
            int idx = MinecraftServerTools.requireInt(args, "index");

            if (idx < 0 || idx >= pathClip.points.size())
            {
                throw new IllegalArgumentException("Invalid point index: " + idx);
            }

            pathClip.points.remove(idx);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePathClip(filmId, clipIndex, pathClip);
        }

        if ("reorder".equals(action))
        {
            int from = MinecraftServerTools.requireInt(args, "index");
            int to = MinecraftServerTools.requireInt(args, "toIndex");
            int size = pathClip.points.size();

            if (from < 0 || from >= size || to < 0 || to >= size)
            {
                throw new IllegalArgumentException("Invalid point reorder indices: " + from + " -> " + to);
            }

            pathClip.points.move(from, to);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePathClip(filmId, clipIndex, pathClip);
        }

        if ("set_interp".equals(action))
        {
            if (args.has("pointInterp") && !args.get("pointInterp").isJsonNull())
            {
                pathClip.interpolationPoint.setInterp(Interpolations.get(args.get("pointInterp").getAsString()));
            }

            if (args.has("angleInterp") && !args.get("angleInterp").isJsonNull())
            {
                pathClip.interpolationAngle.setInterp(Interpolations.get(args.get("angleInterp").getAsString()));
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePathClip(filmId, clipIndex, pathClip);
        }

        throw new IllegalArgumentException("Unsupported camera_path action: " + action);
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


    private static Position parsePosition(JsonObject args, Position base)
    {
        Position pos = base != null ? base.copy() : new Position();

        if (args.has("x") && !args.get("x").isJsonNull())
        {
            pos.point.x = args.get("x").getAsDouble();
        }

        if (args.has("y") && !args.get("y").isJsonNull())
        {
            pos.point.y = args.get("y").getAsDouble();
        }

        if (args.has("z") && !args.get("z").isJsonNull())
        {
            pos.point.z = args.get("z").getAsDouble();
        }

        if (args.has("yaw") && !args.get("yaw").isJsonNull())
        {
            pos.angle.yaw = args.get("yaw").getAsFloat();
        }

        if (args.has("pitch") && !args.get("pitch").isJsonNull())
        {
            pos.angle.pitch = args.get("pitch").getAsFloat();
        }

        if (args.has("roll") && !args.get("roll").isJsonNull())
        {
            pos.angle.roll = args.get("roll").getAsFloat();
        }

        if (args.has("fov") && !args.get("fov").isJsonNull())
        {
            pos.angle.fov = args.get("fov").getAsFloat();
        }

        return pos;
    }


    private static JsonObject handleClipEnvelope(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Clip clip = requireCameraClip(film, clipIndex);
        Envelope env = clip.envelope;

        if ("set".equals(action))
        {
            applyEnvelopeArgs(env, args);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
        }
        else if (!"get".equals(action))
        {
            throw new IllegalArgumentException("Unsupported envelope action: " + action);
        }

        return serializeEnvelope(filmId, clipIndex, env);
    }


    public static void applyEnvelopeArgs(Envelope env, JsonObject args)
    {
        if (args.has("enabled") && !args.get("enabled").isJsonNull())
        {
            env.enabled.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("mode") && !args.get("mode").isJsonNull())
        {
            env.mode.set(args.get("mode").getAsInt());
        }

        if (args.has("fadeIn") && !args.get("fadeIn").isJsonNull())
        {
            env.fadeIn.set(args.get("fadeIn").getAsFloat());
        }

        if (args.has("fadeOut") && !args.get("fadeOut").isJsonNull())
        {
            env.fadeOut.set(args.get("fadeOut").getAsFloat());
        }

        if (args.has("pre") && !args.get("pre").isJsonNull())
        {
            env.pre.setInterp(Interpolations.get(args.get("pre").getAsString()));
        }

        if (args.has("post") && !args.get("post").isJsonNull())
        {
            env.post.setInterp(Interpolations.get(args.get("post").getAsString()));
        }

        if (args.has("keyframes") && !args.get("keyframes").isJsonNull())
        {
            env.keyframes.set(args.get("keyframes").getAsBoolean());
        }

        if (args.has("points") && args.get("points").isJsonArray())
        {
            env.channel.removeAll();

            for (JsonElement el : args.getAsJsonArray("points"))
            {
                JsonObject pt = el.getAsJsonObject();
                int idx = env.channel.insert(pt.get("tick").getAsFloat(), pt.get("value").getAsDouble());

                if (idx >= 0 && pt.has("interp") && !pt.get("interp").isJsonNull())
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


    private static JsonObject handleKeyframeCurve(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        String source = MinecraftServerTools.requireString(args, "source");
        String action = MinecraftServerTools.requireString(args, "action");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        KeyframeChannel<?> channel = resolveChannel(film, source, args);

        if ("set_interp".equals(action))
        {
            Keyframe<?> kf = findKeyframe(channel, args);
            applyCurveInterpArgs(kf, args);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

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

        if ("simplify".equals(action))
        {
            int before = channel.getKeyframes().size();
            channel.simplify();
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("before", before);
            out.addProperty("after", channel.getKeyframes().size());
            out.addProperty("saved", true);

            return out;
        }

        if ("shift".equals(action))
        {
            float offset = BbsAnimationMcpTools.requireFloat(args, "offset");
            channel.moveX(offset);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("offset", offset);
            out.addProperty("count", channel.getKeyframes().size());
            out.addProperty("saved", true);

            return out;
        }

        if ("insert_space".equals(action))
        {
            int where = MinecraftServerTools.requireInt(args, "where");
            int ticks = MinecraftServerTools.requireInt(args, "ticks");
            channel.insertSpace(where, ticks);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("where", where);
            out.addProperty("ticks", ticks);
            out.addProperty("saved", true);

            return out;
        }

        if ("copy_range".equals(action))
        {
            int destTick = MinecraftServerTools.requireInt(args, "destTick");
            int rangeStart = MinecraftServerTools.requireInt(args, "rangeStart");
            int rangeEnd = MinecraftServerTools.requireInt(args, "rangeEnd");
            channel.copyOverRange(channel, destTick, rangeStart, rangeEnd);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("destTick", destTick);
            out.addProperty("count", channel.getKeyframes().size());
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported keyframe_curve action: " + action);
    }


    public static void applyCurveInterpArgs(Keyframe<?> kf, JsonObject args)
    {
        kf.preNotify();

        if (BbsAnimationMcpTools.hasArg(args, "interp"))
        {
            kf.getInterpolation().setInterp(Interpolations.get(args.get("interp").getAsString()));
        }

        if (BbsAnimationMcpTools.hasArg(args, "v1"))
        {
            kf.getInterpolation().setV1(args.get("v1").getAsDouble());
        }

        if (BbsAnimationMcpTools.hasArg(args, "v2"))
        {
            kf.getInterpolation().setV2(args.get("v2").getAsDouble());
        }

        if (BbsAnimationMcpTools.hasArg(args, "v3"))
        {
            kf.getInterpolation().setV3(args.get("v3").getAsDouble());
        }

        if (BbsAnimationMcpTools.hasArg(args, "v4"))
        {
            kf.getInterpolation().setV4(args.get("v4").getAsDouble());
        }

        if (BbsAnimationMcpTools.hasArg(args, "lx"))
        {
            kf.lx = args.get("lx").getAsFloat();
        }

        if (BbsAnimationMcpTools.hasArg(args, "ly"))
        {
            kf.ly = args.get("ly").getAsFloat();
        }

        if (BbsAnimationMcpTools.hasArg(args, "rx"))
        {
            kf.rx = args.get("rx").getAsFloat();
        }

        if (BbsAnimationMcpTools.hasArg(args, "ry"))
        {
            kf.ry = args.get("ry").getAsFloat();
        }

        if (BbsAnimationMcpTools.hasArg(args, "duration"))
        {
            kf.setDuration(args.get("duration").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "motionShift"))
        {
            kf.setMotionShift(args.get("motionShift").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "shape"))
        {
            KeyframeStyle style = kf.getStyle().copy();
            style.setShape(KeyframeShape.valueOf(args.get("shape").getAsString().toUpperCase(Locale.ROOT)));
            kf.setStyle(style);
        }

        kf.postNotify();
    }


    private static KeyframeChannel<?> resolveChannel(Film film, String source, JsonObject args)
    {
        String channelName = MinecraftServerTools.requireString(args, "channel");

        if ("replay_entity".equals(source))
        {
            Replay replay = BbsAnimationMcpTools.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex"));
            BaseValue v = replay.keyframes.get(channelName);

            if (!(v instanceof KeyframeChannel<?> ch))
            {
                throw new IllegalArgumentException("Unknown replay entity channel: " + channelName);
            }

            return ch;
        }

        if ("replay_property".equals(source))
        {
            Replay replay = BbsAnimationMcpTools.requireReplay(film, MinecraftServerTools.requireInt(args, "replayIndex"));
            TrackId tid = TrackId.parse(channelName);
            KeyframeChannel<?> ch = replay.properties.get(tid);

            if (ch == null)
            {
                throw new IllegalArgumentException("Unknown replay property track: " + channelName);
            }

            return ch;
        }

        if ("camera_clip".equals(source))
        {
            Clip clip = requireCameraClip(film, MinecraftServerTools.requireInt(args, "clipIndex"));
            BaseValue v = clip.get(channelName);

            if (!(v instanceof KeyframeChannel<?> ch))
            {
                throw new IllegalArgumentException("Unknown camera clip channel: " + channelName);
            }

            return ch;
        }

        throw new IllegalArgumentException("Unsupported source (use replay_entity, replay_property, or camera_clip): " + source);
    }


    private static Keyframe<?> findKeyframe(KeyframeChannel<?> channel, JsonObject args)
    {
        if (args.has("index") && !args.get("index").isJsonNull())
        {
            int idx = args.get("index").getAsInt();

            if (idx < 0 || idx >= channel.getKeyframes().size())
            {
                throw new IllegalArgumentException("Invalid keyframe index: " + idx);
            }

            return channel.get(idx);
        }

        if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            float tick = args.get("tick").getAsFloat();

            for (Keyframe<?> kf : channel.getKeyframes())
            {
                if (Math.abs(kf.getTick() - tick) < 0.001F)
                {
                    return kf;
                }
            }

            throw new IllegalArgumentException("No keyframe found at tick: " + tick);
        }

        throw new IllegalArgumentException("Specify index or tick");
    }


    private static JsonObject handleScreenFx(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        String action = MinecraftServerTools.requireString(args, "action");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);

        if ("list".equals(action))
        {
            JsonArray arr = new JsonArray();
            int idx = 0;

            for (Clip clip : film.camera.get())
            {
                Link type = BBSMod.getFactoryCameraClips().getType(clip);

                if (type != null && SCREEN_FX_TYPES.contains(type.toString()))
                {
                    JsonObject c = new JsonObject();
                    c.addProperty("index", idx);
                    c.addProperty("type", type.toString());
                    c.addProperty("tick", clip.tick.get());
                    c.addProperty("duration", clip.duration.get());
                    c.addProperty("layer", clip.layer.get());
                    c.addProperty("enabled", clip.enabled.get());
                    c.addProperty("title", clip.title.get());
                    arr.add(c);
                }

                idx++;
            }

            JsonObject out = new JsonObject();
            out.addProperty("filmId", filmId);
            out.add("clips", arr);

            return out;
        }

        if ("add".equals(action))
        {
            String rawType = MinecraftServerTools.requireString(args, "type");
            Link link = rawType.contains(":") ? Link.create(rawType) : Link.bbs(rawType);

            if (!SCREEN_FX_TYPES.contains(link.toString()))
            {
                throw new IllegalArgumentException("Unsupported screen_fx type: " + link);
            }

            Clip clip = BBSMod.getFactoryCameraClips().create(link);
            ClipsPanelSettings.applyDefaults(clip);
            clip.tick.set(MinecraftServerTools.requireInt(args, "tick"));
            clip.duration.set(MinecraftServerTools.requireInt(args, "duration"));

            if (args.has("layer") && !args.get("layer").isJsonNull())
            {
                clip.layer.set(args.get("layer").getAsInt());
            }

            applyClipFieldsAndEnvelope(clip, args);
            film.camera.addClip(clip);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("index", film.camera.get().indexOf(clip));
            out.addProperty("type", link.toString());
            out.addProperty("tick", clip.tick.get());
            out.addProperty("duration", clip.duration.get());
            out.addProperty("saved", true);

            return out;
        }

        int clipIndex = MinecraftServerTools.requireInt(args, "clipIndex");
        Clip clip = requireCameraClip(film, clipIndex);

        if ("set".equals(action))
        {
            if (args.has("tick") && !args.get("tick").isJsonNull())
            {
                clip.tick.set(args.get("tick").getAsInt());
            }

            if (args.has("duration") && !args.get("duration").isJsonNull())
            {
                clip.duration.set(args.get("duration").getAsInt());
            }

            if (args.has("layer") && !args.get("layer").isJsonNull())
            {
                clip.layer.set(args.get("layer").getAsInt());
            }

            applyClipFieldsAndEnvelope(clip, args);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("index", clipIndex);
            out.addProperty("saved", true);

            return out;
        }

        if ("remove".equals(action))
        {
            film.camera.remove(clip);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("removedIndex", clipIndex);
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported screen_fx action: " + action);
    }


    private static void applyClipFieldsAndEnvelope(Clip clip, JsonObject args)
    {
        if (args.has("title") && !args.get("title").isJsonNull())
        {
            clip.title.set(args.get("title").getAsString());
        }

        BbsPovMcpTools.applyClipArgs(clip, args);

        if (args.has("envelope") && args.get("envelope").isJsonObject())
        {
            applyEnvelopeArgs(clip.envelope, args.getAsJsonObject("envelope"));
        }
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


    private static JsonObject cameraPathSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "clipIndex", "action"},
            "id", "string", "Film ID",
            "clipIndex", "integer", "Camera clip index of a PathClip",
            "action", "string", "list | add | set | remove | reorder | set_interp",
            "index", "integer", "Point index",
            "toIndex", "integer", "Target index for reorder",
            "x", "number", "Point X",
            "y", "number", "Point Y",
            "z", "number", "Point Z",
            "yaw", "number", "Yaw degrees",
            "pitch", "number", "Pitch degrees",
            "roll", "number", "Roll degrees",
            "fov", "number", "FOV degrees (default 50)",
            "pointInterp", "string", "Point interpolation key (e.g. hermite, cubic, linear)",
            "angleInterp", "string", "Angle interpolation key"
        );
    }


    private static JsonObject clipEnvelopeSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "clipIndex", "action"},
            "id", "string", "Film ID",
            "clipIndex", "integer", "Camera clip index",
            "action", "string", "get | set",
            "enabled", "boolean", "Enable envelope",
            "mode", "integer", "0=both, 1=fade_in only, 2=fade_out only",
            "fadeIn", "number", "Fade-in ticks",
            "fadeOut", "number", "Fade-out ticks",
            "pre", "string", "Fade-in interpolation key",
            "post", "string", "Fade-out interpolation key",
            "keyframes", "boolean", "Use custom keyframe curve instead of fadeIn/fadeOut",
            "points", "array", "Optional envelope curve points [{tick, value, interp?}]"
        );
    }


    private static JsonObject keyframeCurveSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "source", "channel", "action"},
            "id", "string", "Film ID",
            "source", "string", "replay_entity | replay_property | camera_clip",
            "replayIndex", "integer", "Replay index (for replay_entity / replay_property)",
            "clipIndex", "integer", "Camera clip index (for camera_clip)",
            "channel", "string", "Channel name or TrackId key (e.g. x, pose.bones.right_arm, fov)",
            "action", "string", "set_interp | simplify | shift | insert_space | copy_range",
            "index", "integer", "Keyframe index (for set_interp)",
            "tick", "number", "Keyframe tick (for set_interp)",
            "interp", "string", "Interpolation key (e.g. bezier, cubic_inout, back_out)",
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
            "offset", "number", "Tick offset for shift",
            "where", "integer", "Start tick for insert_space",
            "ticks", "integer", "Ticks to insert for insert_space",
            "destTick", "integer", "Destination tick for copy_range",
            "rangeStart", "integer", "Range start tick for copy_range",
            "rangeEnd", "integer", "Range end tick for copy_range"
        );
    }


    private static JsonObject screenFxSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "action"},
            "id", "string", "Film ID",
            "action", "string", "list | add | set | remove",
            "type", "string", "For add: color | letterbox | vignette | atmosphere | lens_optics | chromatic_aberration | radial_blur | halftone | retro | motion | subtitle | image | video | curve",
            "clipIndex", "integer", "Camera clip index (for set/remove)",
            "tick", "integer", "Start tick",
            "duration", "integer", "Duration in ticks",
            "layer", "integer", "Track layer",
            "title", "string", "Clip title (used as subtitle text for bbs:subtitle)",
            "enabled", "boolean", "Enabled flag",
            "properties", "object", "Key-value map of clip properties",
            "envelope", "object", "Optional envelope config {enabled, mode, fadeIn, fadeOut, pre, post}"
        );
    }
}
