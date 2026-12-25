package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskBlendMode;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.Project;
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
import java.util.Collections;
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
            "Unified timeline clip manager for camera, screen VFX, audio, replay actions, and POV actions (types, list, get, add, set, remove, duplicate, path, envelope, mask, clip_keyframe, audio_assets).",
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
            case "mask" -> handleColorMask(McpToolHelpers.resolveFilm(args), args);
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


    private static JsonObject listCameraClips(Project film, JsonObject args)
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


    private static JsonObject getCameraClip(Project film, JsonObject args)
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


    private static JsonObject addCameraClip(Project film, JsonObject args)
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


    private static JsonObject setCameraClip(Project film, JsonObject args)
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


    private static JsonObject removeCameraClip(Project film, JsonObject args)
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


    private static JsonObject duplicateCameraClip(Project film, JsonObject args)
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


    private static JsonObject handleCameraPath(Project film, JsonObject args)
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
                pathClip.interpolationPoint.setInterp(BbsProjectExtraTools.parseInterp(args.get("pointInterp").getAsString()));
            }

            if (McpToolHelpers.hasArg(args, "angleInterp"))
            {
                pathClip.interpolationAngle.setInterp(BbsProjectExtraTools.parseInterp(args.get("angleInterp").getAsString()));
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


    private static JsonObject handleClipEnvelope(Project film, JsonObject args)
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
        if (McpToolHelpers.hasArg(args, "pre")) env.pre.setInterp(BbsProjectExtraTools.parseInterp(args.get("pre").getAsString()));
        if (McpToolHelpers.hasArg(args, "post")) env.post.setInterp(BbsProjectExtraTools.parseInterp(args.get("post").getAsString()));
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
                    env.channel.get(idx).getInterpolation().setInterp(BbsProjectExtraTools.parseInterp(pt.get("interp").getAsString()));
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

        if (McpToolHelpers.hasArg(args, "interp")) kf.getInterpolation().setInterp(BbsProjectExtraTools.parseInterp(args.get("interp").getAsString()));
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


    public static Clip requireCameraClip(Project film, int index)
    {
        List<Clip> clips = film.camera.get();

        if (index < 0 || index >= clips.size())
        {
            throw new IllegalArgumentException("Invalid clipIndex: " + index);
        }

        return clips.get(index);
    }


    private static JsonObject handleColorMask(Project film, JsonObject args)
    {
        int clipIndex = resolveClipIndex(args);
        Clip clip = requireCameraClip(film, clipIndex);

        if (!(clip instanceof ColorClip colorClip))
        {
            throw new IllegalArgumentException("Clip at index " + clipIndex + " is not a ColorClip");
        }

        String sub = McpToolHelpers.optionalString(args, "subAction", "list").toLowerCase(Locale.ROOT);
        boolean hasTick = McpToolHelpers.hasArg(args, "tick");
        float relTick = hasTick ? args.get("tick").getAsFloat() : 0F;
        ColorMaskData current = (hasTick && !colorClip.masksChannel.isEmpty())
            ? colorClip.masksChannel.interpolate(relTick)
            : colorClip.masks.get();
        ColorMaskData data = current == null ? new ColorMaskData() : current.copy();

        if ("list".equals(sub))
        {
            return serializeColorMasks(film.getId(), clipIndex, data);
        }

        if ("add".equals(sub))
        {
            ColorMaskShape shape = ColorMaskShape.fromName(McpToolHelpers.optionalString(args, "shape", "ELLIPSE"));
            ColorMaskData.MaskEntry entry = new ColorMaskData.MaskEntry(
                shape == ColorMaskShape.NONE ? ColorMaskShape.ELLIPSE : shape,
                McpToolHelpers.optionalString(args, "title", "Mask " + (data.getMasks().size() + 1))
            );

            applyMaskArgs(entry, args);
            data.getMasks().add(entry);
        }
        else if ("set".equals(sub))
        {
            int maskIdx = MinecraftServerTools.requireInt(args, "index");

            if (maskIdx < 0 || maskIdx >= data.getMasks().size())
            {
                throw new IllegalArgumentException("Invalid mask index: " + maskIdx);
            }

            applyMaskArgs(data.getMasks().get(maskIdx), args);
        }
        else if ("remove".equals(sub))
        {
            int maskIdx = MinecraftServerTools.requireInt(args, "index");

            if (maskIdx < 0 || maskIdx >= data.getMasks().size())
            {
                throw new IllegalArgumentException("Invalid mask index: " + maskIdx);
            }

            data.getMasks().remove(maskIdx);
        }
        else if ("reorder".equals(sub))
        {
            int from = MinecraftServerTools.requireInt(args, "index");
            int to = MinecraftServerTools.requireInt(args, "toIndex");

            if (from < 0 || from >= data.getMasks().size() || to < 0 || to >= data.getMasks().size())
            {
                throw new IllegalArgumentException("Invalid reorder indices: " + from + " -> " + to);
            }

            Collections.swap(data.getMasks(), from, to);
        }
        else if ("smooth_path".equals(sub))
        {
            int maskIdx = MinecraftServerTools.requireInt(args, "index");

            if (maskIdx < 0 || maskIdx >= data.getMasks().size())
            {
                throw new IllegalArgumentException("Invalid mask index: " + maskIdx);
            }

            ColorMaskData.MaskEntry entry = data.getMasks().get(maskIdx);
            float smoothness = McpToolHelpers.hasArg(args, "smoothness") ? args.get("smoothness").getAsFloat() : 1F;

            if (McpToolHelpers.hasArg(args, "nodeIndex"))
            {
                ColorMaskData.applyNodeSmoothness(entry.nodes, args.get("nodeIndex").getAsInt(), entry.closed, smoothness);
            }
            else
            {
                for (int i = 0; i < entry.nodes.size(); i++)
                {
                    ColorMaskData.applyNodeSmoothness(entry.nodes, i, entry.closed, smoothness);
                }
            }
        }
        else if ("clear".equals(sub))
        {
            data.getMasks().clear();
        }
        else
        {
            throw new IllegalArgumentException("Unsupported mask subAction: " + sub);
        }

        if (hasTick)
        {
            colorClip.masksChannel.insert(relTick, data);
        }
        else
        {
            colorClip.masks.set(data);
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);
        JsonObject out = serializeColorMasks(film.getId(), clipIndex, data);

        out.addProperty("saved", saved);

        return out;
    }


    private static void applyMaskArgs(ColorMaskData.MaskEntry entry, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "shape"))
        {
            ColorMaskShape s = ColorMaskShape.fromName(args.get("shape").getAsString());

            if (s != ColorMaskShape.NONE)
            {
                entry.shape = s;
            }
        }

        if (McpToolHelpers.hasArg(args, "blendMode"))
        {
            entry.blendMode = ColorMaskBlendMode.fromName(args.get("blendMode").getAsString());
        }

        if (McpToolHelpers.hasArg(args, "enabled"))
        {
            entry.enabled = args.get("enabled").getAsBoolean();
        }

        if (McpToolHelpers.hasArg(args, "invert"))
        {
            entry.invert = args.get("invert").getAsBoolean();
        }

        if (McpToolHelpers.hasArg(args, "centerX"))
        {
            entry.centerX = args.get("centerX").getAsFloat();
        }

        if (McpToolHelpers.hasArg(args, "centerY"))
        {
            entry.centerY = args.get("centerY").getAsFloat();
        }

        if (McpToolHelpers.hasArg(args, "sizeX"))
        {
            entry.sizeX = Math.max(0F, args.get("sizeX").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "sizeY"))
        {
            entry.sizeY = Math.max(0F, args.get("sizeY").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "rotation"))
        {
            entry.rotation = args.get("rotation").getAsFloat();
        }

        if (McpToolHelpers.hasArg(args, "feather"))
        {
            entry.feather = Math.max(0F, args.get("feather").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "opacity"))
        {
            entry.opacity = Math.max(0F, Math.min(1F, args.get("opacity").getAsFloat()));
        }

        if (McpToolHelpers.hasArg(args, "closed"))
        {
            entry.closed = args.get("closed").getAsBoolean();
        }

        if (args.has("nodes") && args.get("nodes").isJsonArray())
        {
            entry.nodes.clear();

            for (JsonElement el : args.getAsJsonArray("nodes"))
            {
                if (!el.isJsonObject())
                {
                    continue;
                }

                JsonObject no = el.getAsJsonObject();
                ColorMaskData.BezierNode node = new ColorMaskData.BezierNode(
                    no.has("x") ? no.get("x").getAsFloat() : 0.5F,
                    no.has("y") ? no.get("y").getAsFloat() : 0.5F,
                    no.has("inX") ? no.get("inX").getAsFloat() : 0F,
                    no.has("inY") ? no.get("inY").getAsFloat() : 0F,
                    no.has("outX") ? no.get("outX").getAsFloat() : 0F,
                    no.has("outY") ? no.get("outY").getAsFloat() : 0F,
                    no.has("smooth") && no.get("smooth").getAsBoolean(),
                    no.has("smoothness") ? no.get("smoothness").getAsFloat() : (no.has("smooth") && no.get("smooth").getAsBoolean() ? 1F : 0F)
                );

                entry.nodes.add(node);
            }
        }
    }


    private static JsonObject serializeColorMasks(String filmId, int clipIndex, ColorMaskData data)
    {
        JsonArray arr = new JsonArray();

        for (int i = 0; i < data.getMasks().size(); i++)
        {
            ColorMaskData.MaskEntry e = data.getMasks().get(i);
            JsonObject mo = new JsonObject();

            mo.addProperty("index", i);
            mo.addProperty("name", e.name);
            mo.addProperty("enabled", e.enabled);
            mo.addProperty("shape", e.shape.name());
            mo.addProperty("blendMode", e.blendMode.name());
            mo.addProperty("invert", e.invert);
            mo.addProperty("centerX", e.centerX);
            mo.addProperty("centerY", e.centerY);
            mo.addProperty("sizeX", e.sizeX);
            mo.addProperty("sizeY", e.sizeY);
            mo.addProperty("rotation", e.rotation);
            mo.addProperty("feather", e.feather);
            mo.addProperty("opacity", e.opacity);
            mo.addProperty("nodeCount", e.nodes.size());
            arr.add(mo);
        }

        JsonObject out = new JsonObject();

        out.addProperty("id", filmId);
        out.addProperty("clipIndex", clipIndex);
        out.addProperty("count", arr.size());
        out.add("masks", arr);

        return out;
    }


    private static JsonObject clipSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "types | list | get | add | set | remove | duplicate | path | envelope | mask | clip_keyframe | audio_assets",
            "timeline", "string", "camera (default — camera/VFX/audio) | actions (replay actions) | pov_actions (replay POV actions)",
            "id", "string", "Film ID (falls back to open film)",
            "replayIndex", "integer", "Replay index (required for timeline='actions' or 'pov_actions')",
            "clipIndex", "integer", "Clip index on timeline (alias: index)",
            "index", "integer", "Point/mask index or clip index alias",
            "subAction", "string", "Sub-action for path (list|add|set|remove|reorder|set_interp), envelope (get|set), mask (list|add|set|remove|reorder|smooth_path|clear), clip_keyframe (list|add|delete)",
            "type", "string", "Clip type ID (e.g. bbs:path, bbs:idle, bbs:color, bbs:subtitle, bbs:audio, damage, chat)",
            "tick", "integer", "Start tick (or filter tick on list; relative tick on clip_keyframe/mask)",
            "duration", "integer", "Clip duration in ticks",
            "layer", "integer", "Timeline track layer",
            "enabled", "boolean", "Enabled flag",
            "title", "string", "Clip title or mask name",
            "audio", "string", "Audio asset Link for AudioClip (e.g. bbs:sounds/music.ogg)",
            "data", "string", "Optional SNBT/JSON clip data string",
            "includeData", "boolean", "Include serialized SNBT data in list (default false)",
            "toIndex", "integer", "Target index for path/mask reorder",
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
            "shape", "string", "ColorClip mask shape (ELLIPSE | RECTANGLE | LINEAR | PATH)",
            "blendMode", "string", "ColorClip mask blend mode (ADD | SUBTRACT | INTERSECT)",
            "invert", "boolean", "ColorClip mask invert flag",
            "centerX", "number", "ColorClip mask center X (0..1)",
            "centerY", "number", "ColorClip mask center Y (0..1)",
            "sizeX", "number", "ColorClip mask size X (0..4)",
            "sizeY", "number", "ColorClip mask size Y (0..4)",
            "rotation", "number", "ColorClip mask rotation in degrees",
            "feather", "number", "ColorClip mask feather (0..4)",
            "opacity", "number", "ColorClip mask opacity (0..1)",
            "closed", "boolean", "ColorClip Pen/Bezier mask closed flag",
            "nodeIndex", "integer", "Pen/Bezier pin index for smooth_path",
            "smoothness", "number", "Pen/Bezier pin smoothness (0..2)",
            "channel", "string", "Clip keyframe channel (e.g. masks, liftIntensity, executed_text, fov_keyframes)",
            "value", "string", "Keyframe value for clip_keyframe",
            "keyframeIndex", "integer", "Keyframe index for clip_keyframe delete"
        );
        McpToolHelpers.addObjectProp(schema.getAsJsonObject("properties"), "properties", "Key/value map of clip properties");
        McpToolHelpers.addObjectProp(schema.getAsJsonObject("properties"), "envelope", "Optional envelope settings object");
        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "nodes", "object", "Pen/Bezier mask nodes ([{x,y,inX,inY,outX,outY,smooth,smoothness}])");

        return schema;
    }
}
