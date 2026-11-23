package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;

/**
 * Common BBS MCP tools for film summaries, form schemas, skeleton posing,
 * form property keyframing, and hierarchical body-part management.
 */
public class BbsAnimationMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_summary",
            "Get a compact AI-friendly summary of a film (duration, camera clips, replays, tracks, physics) without dumping raw SNBT.",
            false,
            MinecraftServerTools.schema(new String[] {"id"},
                "id", "string", "Film ID"),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> buildFilmSummary(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_types",
            "List all registered BBS form types, or inspect the property schema and defaults of a specific form type.",
            false,
            MinecraftServerTools.schema(new String[] {},
                "type", "string", "Optional form type ID (e.g. bbs:model, bbs:point_light, bbs:particle) to inspect properties"),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> listFormTypes(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_pose",
            "Inspect, edit, reset, or keyframe limb poses and actions on a replay ModelForm/MobForm (get, set_bone, reset, keyframe_bone, keyframe_pose, list_tracks, actions_set).",
            true,
            poseSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handlePose(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_property_keyframe",
            "List, insert, bulk-insert, or delete keyframes on any replay form property track (transform, color, visible, intensity, air, etc.).",
            true,
            formPropertyKeyframeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleFormPropertyKeyframe(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_body_parts",
            "List, add, update, remove, or reorder child BodyParts (props, lights, items, particles, sub-models) on a replay form.",
            true,
            bodyPartsSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleBodyParts(args)).toString())
        ));
    }


    public static Replay requireReplay(Film film, int replayIndex)
    {
        List<Replay> list = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= list.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        return list.get(replayIndex);
    }


    public static Form resolveForm(Form root, String formPath)
    {
        if (root == null)
        {
            throw new IllegalStateException("Replay has no form");
        }

        if (formPath == null || formPath.isEmpty())
        {
            return root;
        }

        Form nested = FormUtils.getForm(root, formPath);

        if (nested == null)
        {
            throw new IllegalArgumentException("Form not found at path: " + formPath);
        }

        return nested;
    }


    public static void applyPropertyMap(Form form, JsonObject properties)
    {
        if (form == null || properties == null)
        {
            return;
        }

        for (Map.Entry<String, JsonElement> entry : properties.entrySet())
        {
            applySingleProperty(form, entry.getKey(), entry.getValue());
        }
    }


    public static void applySingleProperty(Form form, String key, JsonElement valueEl)
    {
        BaseValue prop = form.get(key);

        if (prop == null)
        {
            throw new IllegalArgumentException("Unknown form property: " + key + " on " + form.getFormId());
        }

        prop.preNotify();

        if (prop instanceof ValueString vs && valueEl != null && valueEl.isJsonPrimitive())
        {
            vs.set(valueEl.getAsString());
        }
        else
        {
            String raw = valueEl.isJsonPrimitive() && valueEl.getAsJsonPrimitive().isString()
                ? valueEl.getAsString()
                : valueEl.toString();
            BaseType parsed = DataToString.fromString(raw);

            if (parsed == null)
            {
                if (prop.toData() instanceof StringType)
                {
                    parsed = new StringType(raw);
                }
                else
                {
                    throw new IllegalArgumentException("Invalid value syntax for property: " + key);
                }
            }

            prop.fromData(parsed);
        }

        prop.postNotify();
    }


    public static void applyTransform(Transform transform, JsonObject obj, boolean degrees)
    {
        if (transform == null || obj == null)
        {
            return;
        }

        float scaleFactor = degrees ? (float) (Math.PI / 180D) : 1F;

        if (obj.has("t") && obj.get("t").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("t");

            if (arr.size() >= 3)
            {
                transform.translate.set(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
            }
        }

        if (obj.has("translate") && obj.get("translate").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("translate");

            if (arr.size() >= 3)
            {
                transform.translate.set(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
            }
        }

        if (obj.has("s") && obj.get("s").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("s");

            if (arr.size() >= 3)
            {
                transform.scale.set(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
            }
        }

        if (obj.has("scale") && obj.get("scale").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("scale");

            if (arr.size() >= 3)
            {
                transform.scale.set(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
            }
        }

        if (obj.has("r") && obj.get("r").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("r");

            if (arr.size() >= 3)
            {
                transform.rotate.set(
                    arr.get(0).getAsFloat() * scaleFactor,
                    arr.get(1).getAsFloat() * scaleFactor,
                    arr.get(2).getAsFloat() * scaleFactor
                );
            }
        }

        if (obj.has("rotate") && obj.get("rotate").isJsonArray())
        {
            JsonArray arr = obj.getAsJsonArray("rotate");

            if (arr.size() >= 3)
            {
                transform.rotate.set(
                    arr.get(0).getAsFloat() * scaleFactor,
                    arr.get(1).getAsFloat() * scaleFactor,
                    arr.get(2).getAsFloat() * scaleFactor
                );
            }
        }
    }


    public static void applyPoseTransform(PoseTransform pt, JsonObject obj, boolean degrees)
    {
        applyTransform(pt, obj, degrees);

        if (obj.has("fix") && !obj.get("fix").isJsonNull())
        {
            pt.fix = obj.get("fix").getAsFloat();
        }

        if (obj.has("visible") && !obj.get("visible").isJsonNull())
        {
            pt.visible = obj.get("visible").getAsBoolean();
        }

        if (obj.has("lighting") && !obj.get("lighting").isJsonNull())
        {
            pt.lighting = obj.get("lighting").getAsFloat();
        }

        if (obj.has("color") && !obj.get("color").isJsonNull())
        {
            pt.color.set(parseColorInt(obj.get("color")));
        }
    }


    public static JsonObject serializeTransform(Transform transform)
    {
        JsonObject out = new JsonObject();
        JsonArray t = new JsonArray();
        t.add(transform.translate.x);
        t.add(transform.translate.y);
        t.add(transform.translate.z);

        JsonArray s = new JsonArray();
        s.add(transform.scale.x);
        s.add(transform.scale.y);
        s.add(transform.scale.z);

        JsonArray r = new JsonArray();
        r.add(Math.toDegrees(transform.rotate.x));
        r.add(Math.toDegrees(transform.rotate.y));
        r.add(Math.toDegrees(transform.rotate.z));

        out.add("translate", t);
        out.add("scale", s);
        out.add("rotateDeg", r);

        return out;
    }


    public static int parseColorInt(JsonElement el)
    {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString())
        {
            String raw = el.getAsString().trim();

            if (raw.startsWith("#"))
            {
                raw = raw.substring(1);
            }
            else if (raw.startsWith("0x") || raw.startsWith("0X"))
            {
                raw = raw.substring(2);
            }

            long parsed = Long.parseLong(raw, 16);

            if (raw.length() <= 6)
            {
                parsed |= 0xFF000000L;
            }

            return (int) parsed;
        }

        return el.getAsInt();
    }


    public static JsonObject summarizeFilm(Film film)
    {
        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("duration", film.camera.calculateDuration());

        JsonObject dualPreview = new JsonObject();
        dualPreview.addProperty("enabled", film.dualPreview.get());
        dualPreview.addProperty("vertical", film.dualPreviewVertical.get());
        dualPreview.addProperty("split", film.dualPreviewSplit.get());
        dualPreview.addProperty("secondaryMode", film.dualPreviewSecondaryMode.get());
        out.add("dualPreview", dualPreview);

        JsonArray clipsArr = new JsonArray();
        int clipIdx = 0;

        for (Clip clip : film.camera.get())
        {
            JsonObject c = new JsonObject();
            c.addProperty("index", clipIdx++);
            c.addProperty("type", clip.getClass().getSimpleName());
            c.addProperty("tick", clip.tick.get());
            c.addProperty("duration", clip.duration.get());
            c.addProperty("layer", clip.layer.get());
            c.addProperty("enabled", clip.enabled.get());

            if (!clip.title.get().isEmpty())
            {
                c.addProperty("title", clip.title.get());
            }

            clipsArr.add(c);
        }

        out.add("cameraClips", clipsArr);

        JsonArray replaysArr = new JsonArray();
        int replayIdx = 0;

        for (Replay replay : film.replays.getList())
        {
            JsonObject r = new JsonObject();
            r.addProperty("index", replayIdx++);
            r.addProperty("id", replay.getId());
            r.addProperty("label", replay.label.get());
            r.addProperty("enabled", replay.enabled.get());
            r.addProperty("povHandPhysics", replay.povHandPhysics.get());
            r.addProperty("actionsCount", replay.actions.get().size());
            r.addProperty("povActionsCount", replay.povActions.get().size());

            Form form = replay.form.get();

            if (form != null)
            {
                r.addProperty("formType", form.getFormId());
                r.addProperty("bodyPartCount", form.parts.getAllTyped().size());
                r.addProperty("physicsSimulated", PhysicsForms.isSimulatedTree(form));

                if (form instanceof ModelForm mf)
                {
                    r.addProperty("model", mf.model.get());
                }
            }

            JsonArray entityChannels = new JsonArray();

            for (BaseValue v : replay.keyframes.getAll())
            {
                if (v instanceof KeyframeChannel<?> ch && !ch.isEmpty())
                {
                    entityChannels.add(ch.getId() + "(" + ch.getKeyframes().size() + ")");
                }
            }

            r.add("entityChannels", entityChannels);

            JsonArray propTracks = new JsonArray();

            for (Map.Entry<TrackId, KeyframeChannel> entry : replay.properties.tracks.entrySet())
            {
                if (!entry.getValue().isEmpty())
                {
                    propTracks.add(entry.getKey().toKey() + "(" + entry.getValue().getKeyframes().size() + ")");
                }
            }

            r.add("formTracks", propTracks);
            replaysArr.add(r);
        }

        out.add("replays", replaysArr);

        return out;
    }


    private static JsonObject buildFilmSummary(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);

        return summarizeFilm(film);
    }


    private static JsonObject listFormTypes(JsonObject args)
    {
        JsonObject out = new JsonObject();
        String requested = optionalString(args, "type");

        if (requested != null && !requested.isEmpty())
        {
            Link link = requested.contains(":") ? Link.create(requested) : Link.bbs(requested);
            Form sample = BBSMod.getForms().create(link);

            if (sample == null)
            {
                throw new IllegalArgumentException("Unknown form type: " + requested);
            }

            out.addProperty("type", link.toString());
            out.addProperty("class", sample.getClass().getSimpleName());

            JsonObject props = new JsonObject();

            for (BaseValue value : sample.getAll())
            {
                JsonObject p = new JsonObject();
                p.addProperty("valueClass", value.getClass().getSimpleName());
                p.addProperty("default", DataToString.toString(value.toData(), true));
                props.add(value.getId(), p);
            }

            out.add("properties", props);

            return out;
        }

        JsonArray types = new JsonArray();

        for (Link key : BBSMod.getForms().getKeys())
        {
            types.add(key.toString());
        }

        out.addProperty("count", types.size());
        out.add("types", types);

        return out;
    }


    private static JsonObject handlePose(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        String formPath = optionalString(args, "formPath");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Replay replay = requireReplay(film, replayIndex);
        Form root = replay.form.get();
        Form target = resolveForm(root, formPath);

        if ("list_tracks".equals(action))
        {
            return listFormTracks(filmId, replayIndex, replay);
        }

        if ("get".equals(action))
        {
            return getPoseResult(filmId, replayIndex, formPath, target);
        }

        if ("set_bone".equals(action))
        {
            return setBonePose(args, filmId, film, target);
        }

        if ("reset".equals(action))
        {
            return resetPose(args, filmId, film, target);
        }

        if ("keyframe_bone".equals(action))
        {
            return keyframeBone(args, filmId, film, replay, root, formPath);
        }

        if ("keyframe_pose".equals(action))
        {
            return keyframeFullPose(args, filmId, film, replay, root, target, formPath);
        }

        if ("actions_set".equals(action))
        {
            return setModelActions(args, filmId, film, target);
        }

        throw new IllegalArgumentException("Unsupported pose action: " + action);
    }


    private static ValuePose requireValuePose(Form form, boolean overlay)
    {
        if (form instanceof ModelForm mf)
        {
            return overlay ? mf.poseOverlay : mf.pose;
        }

        if (form instanceof MobForm mob)
        {
            return overlay ? mob.poseOverlay : mob.pose;
        }

        throw new IllegalArgumentException("Form does not support poses: " + form.getFormId());
    }


    private static JsonObject getPoseResult(String filmId, int replayIndex, String formPath, Form target)
    {
        ValuePose poseVal = requireValuePose(target, false);
        ValuePose overlayVal = requireValuePose(target, true);
        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("formPath", formPath == null ? "" : formPath);
        out.add("pose", serializePose(poseVal.get()));
        out.add("poseOverlay", serializePose(overlayVal.get()));

        if (target instanceof ModelForm mf)
        {
            JsonObject actionsObj = new JsonObject();

            for (Map.Entry<String, ActionConfig> e : mf.actions.get().actions.entrySet())
            {
                ActionConfig cfg = e.getValue();
                JsonObject ac = new JsonObject();
                ac.addProperty("name", cfg.name);
                ac.addProperty("loop", cfg.loop);
                ac.addProperty("speed", cfg.speed);
                ac.addProperty("fade", cfg.fade);
                ac.addProperty("tick", cfg.tick);
                actionsObj.add(e.getKey(), ac);
            }

            out.add("actions", actionsObj);
        }

        return out;
    }


    private static JsonObject serializePose(Pose pose)
    {
        JsonObject bones = new JsonObject();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform pt = entry.getValue();
            JsonObject b = serializeTransform(pt);
            b.addProperty("fix", pt.fix);
            b.addProperty("visible", pt.visible);
            b.addProperty("lighting", pt.lighting);
            bones.add(entry.getKey(), b);
        }

        return bones;
    }


    private static JsonObject setBonePose(JsonObject args, String filmId, Film film, Form target)
    {
        boolean overlay = optionalBool(args, "overlay", false);
        boolean degrees = !optionalBool(args, "radians", false);
        ValuePose poseVal = requireValuePose(target, overlay);
        Pose copy = poseVal.get().copy();
        int updated = 0;

        if (args.has("bones") && args.get("bones").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : args.getAsJsonObject("bones").entrySet())
            {
                if (entry.getValue().isJsonObject())
                {
                    PoseTransform pt = copy.getOrCreate(entry.getKey());
                    applyPoseTransform(pt, entry.getValue().getAsJsonObject(), degrees);
                    updated++;
                }
            }
        }
        else
        {
            String bone = MinecraftServerTools.requireString(args, "bone");
            PoseTransform pt = copy.getOrCreate(bone);
            applyPoseTransform(pt, args, degrees);
            updated++;
        }

        poseVal.set(copy);
        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("updatedBones", updated);
        out.addProperty("overlay", overlay);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject resetPose(JsonObject args, String filmId, Film film, Form target)
    {
        boolean overlay = optionalBool(args, "overlay", false);
        ValuePose poseVal = requireValuePose(target, overlay);
        Pose copy = poseVal.get().copy();

        if (args.has("bones") && args.get("bones").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("bones"))
            {
                copy.transforms.remove(el.getAsString());
            }
        }
        else if (args.has("bone") && !args.get("bone").isJsonNull())
        {
            copy.transforms.remove(args.get("bone").getAsString());
        }
        else
        {
            copy.transforms.clear();
        }

        poseVal.set(copy);
        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("reset", true);
        out.addProperty("remainingBones", copy.transforms.size());

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject keyframeBone(JsonObject args, String filmId, Film film, Replay replay, Form root, String formPath)
    {
        boolean degrees = !optionalBool(args, "radians", false);
        String cleanPath = formPath == null ? "" : formPath;
        int inserted = 0;

        if (args.has("entries") && args.get("entries").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("entries"))
            {
                JsonObject entry = el.getAsJsonObject();
                String bone = MinecraftServerTools.requireString(entry, "bone");
                float tick = entry.get("tick").getAsFloat();
                KeyframeChannel ch = replay.properties.getOrCreate(root, TrackId.bone(cleanPath, bone));

                if (ch == null)
                {
                    throw new IllegalArgumentException("Could not create bone track for: " + bone);
                }

                PoseTransform pt = new PoseTransform();
                applyPoseTransform(pt, entry, degrees);
                int idx = ch.insert(tick, pt);
                applyOptionalInterp(ch, idx, entry);
                inserted++;
            }
        }
        else
        {
            String bone = MinecraftServerTools.requireString(args, "bone");
            float tick = requireFloat(args, "tick");
            KeyframeChannel ch = replay.properties.getOrCreate(root, TrackId.bone(cleanPath, bone));

            if (ch == null)
            {
                throw new IllegalArgumentException("Could not create bone track for: " + bone);
            }

            PoseTransform pt = new PoseTransform();
            applyPoseTransform(pt, args, degrees);
            int idx = ch.insert(tick, pt);
            applyOptionalInterp(ch, idx, args);
            inserted++;
        }

        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("inserted", inserted);
        out.addProperty("saved", true);

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject keyframeFullPose(JsonObject args, String filmId, Film film, Replay replay, Form root, Form target, String formPath)
    {
        boolean degrees = !optionalBool(args, "radians", false);
        boolean overlay = optionalBool(args, "overlay", false);
        float tick = requireFloat(args, "tick");
        String cleanPath = formPath == null ? "" : formPath;
        String propName = overlay ? "pose_overlay" : "pose";
        KeyframeChannel ch = replay.properties.getOrCreate(root, TrackId.property(cleanPath, propName));

        if (ch == null)
        {
            throw new IllegalArgumentException("Could not create pose track: " + propName);
        }

        Pose pose = optionalBool(args, "fromCurrent", true)
            ? requireValuePose(target, overlay).get().copy()
            : new Pose();

        if (args.has("bones") && args.get("bones").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : args.getAsJsonObject("bones").entrySet())
            {
                if (entry.getValue().isJsonObject())
                {
                    applyPoseTransform(pose.getOrCreate(entry.getKey()), entry.getValue().getAsJsonObject(), degrees);
                }
            }
        }

        int idx = ch.insert(tick, pose);
        applyOptionalInterp(ch, idx, args);
        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("track", TrackId.property(cleanPath, propName).toKey());
        out.addProperty("tick", tick);
        out.addProperty("index", idx);
        out.addProperty("boneCount", pose.transforms.size());
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject setModelActions(JsonObject args, String filmId, Film film, Form target)
    {
        if (!(target instanceof ModelForm mf))
        {
            throw new IllegalArgumentException("actions_set requires a ModelForm");
        }

        String slot = MinecraftServerTools.requireString(args, "slot");
        ActionsConfig copy = new ActionsConfig();
        copy.copy(mf.actions.get());

        if (optionalBool(args, "remove", false))
        {
            copy.actions.remove(slot);
        }
        else
        {
            ActionConfig cfg = copy.actions.computeIfAbsent(slot, (k) -> new ActionConfig(slot));

            if (args.has("name") && !args.get("name").isJsonNull())
            {
                cfg.name = args.get("name").getAsString();
            }

            if (args.has("loop") && !args.get("loop").isJsonNull())
            {
                cfg.loop = args.get("loop").getAsBoolean();
            }

            if (args.has("speed") && !args.get("speed").isJsonNull())
            {
                cfg.speed = args.get("speed").getAsFloat();
            }

            if (args.has("fade") && !args.get("fade").isJsonNull())
            {
                cfg.fade = args.get("fade").getAsFloat();
            }

            if (args.has("tick") && !args.get("tick").isJsonNull())
            {
                cfg.tick = args.get("tick").getAsInt();
            }
        }

        mf.actions.set(copy);
        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("slot", slot);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject listFormTracks(String filmId, int replayIndex, Replay replay)
    {
        JsonArray tracks = new JsonArray();

        for (Map.Entry<TrackId, KeyframeChannel> entry : replay.properties.tracks.entrySet())
        {
            JsonObject t = new JsonObject();
            t.addProperty("track", entry.getKey().toKey());
            t.addProperty("factory", entry.getValue().getFactory().getClass().getSimpleName());
            t.addProperty("count", entry.getValue().getKeyframes().size());
            tracks.add(t);
        }

        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.add("tracks", tracks);

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject handleFormPropertyKeyframe(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        String formPath = optionalString(args, "formPath");
        String property = MinecraftServerTools.requireString(args, "property");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Replay replay = requireReplay(film, replayIndex);
        Form root = replay.form.get();

        if (root == null)
        {
            throw new IllegalStateException("Replay has no form");
        }

        TrackId trackId = TrackId.property(formPath == null ? "" : formPath, property);

        if ("list".equals(action))
        {
            KeyframeChannel ch = replay.properties.get(trackId);
            JsonArray arr = new JsonArray();

            if (ch != null)
            {
                int i = 0;

                for (Object kfObj : ch.getKeyframes())
                {
                    Keyframe<?> kf = (Keyframe<?>) kfObj;
                    JsonObject item = new JsonObject();
                    item.addProperty("index", i++);
                    item.addProperty("tick", kf.getTick());
                    item.addProperty("interp", kf.getInterpolation().getKey());
                    item.addProperty("value", DataToString.toString(ch.getFactory().toData(kf.getValue()), true));
                    arr.add(item);
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("track", trackId.toKey());
            out.add("keyframes", arr);

            return out;
        }

        if ("delete".equals(action))
        {
            KeyframeChannel existing = replay.properties.get(trackId);
            int removed = existing != null ? deleteFromChannel(existing, args) : 0;

            if (removed > 0)
            {
                BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);
            }

            JsonObject out = new JsonObject();
            out.addProperty("track", trackId.toKey());
            out.addProperty("removed", removed);
            out.addProperty("saved", removed > 0);

            return out;
        }

        KeyframeChannel ch = replay.properties.getOrCreate(root, trackId);

        if (ch == null)
        {
            throw new IllegalArgumentException("Property is not keyframeable: " + trackId.toKey());
        }

        if ("set".equals(action))
        {
            float tick = requireFloat(args, "tick");
            Object val = parseFactoryValue(ch.getFactory(), args.get("value"));
            int idx = ch.insert(tick, val);
            applyOptionalInterp(ch, idx, args);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("track", trackId.toKey());
            out.addProperty("index", idx);
            out.addProperty("tick", tick);
            out.addProperty("saved", true);

            return out;
        }

        if ("bulk".equals(action))
        {
            JsonArray entries = requireArray(args, "entries");
            int inserted = 0;

            for (JsonElement el : entries)
            {
                JsonObject e = el.getAsJsonObject();
                float tick = requireFloat(e, "tick");
                Object val = parseFactoryValue(ch.getFactory(), e.get("value"));
                int idx = ch.insert(tick, val);
                applyOptionalInterp(ch, idx, e);
                inserted++;
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("track", trackId.toKey());
            out.addProperty("inserted", inserted);
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported action: " + action);
    }


    private static Object parseFactoryValue(IKeyframeFactory<?> factory, JsonElement el)
    {
        if (el == null || el.isJsonNull())
        {
            throw new IllegalArgumentException("Missing keyframe value");
        }

        String raw = el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()
            ? el.getAsString()
            : el.toString();
        BaseType parsed = DataToString.fromString(raw);

        if (parsed == null)
        {
            parsed = new StringType(raw);
        }

        return factory.fromData(parsed);
    }


    private static int deleteFromChannel(KeyframeChannel<?> ch, JsonObject args)
    {
        if (args.has("index") && !args.get("index").isJsonNull())
        {
            int idx = args.get("index").getAsInt();

            if (idx >= 0 && idx < ch.getKeyframes().size())
            {
                ch.remove(idx);

                return 1;
            }

            return 0;
        }

        if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            float target = args.get("tick").getAsFloat();

            for (int i = 0; i < ch.getKeyframes().size(); i++)
            {
                if (Math.abs(ch.get(i).getTick() - target) < 0.001F)
                {
                    ch.remove(i);

                    return 1;
                }
            }

            return 0;
        }

        throw new IllegalArgumentException("Specify index or tick to delete");
    }


    private static JsonObject handleBodyParts(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        String parentPath = optionalString(args, "parentPath");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Replay replay = requireReplay(film, replayIndex);
        Form parent = resolveForm(replay.form.get(), parentPath);

        if ("list".equals(action))
        {
            JsonObject out = new JsonObject();
            out.addProperty("filmId", filmId);
            out.addProperty("replayIndex", replayIndex);
            out.add("parts", serializeBodyParts(parent));

            return out;
        }

        if ("add".equals(action))
        {
            String formType = MinecraftServerTools.requireString(args, "formType");
            Link link = formType.contains(":") ? Link.create(formType) : Link.bbs(formType);
            Form child = BBSMod.getForms().create(link);

            if (child == null)
            {
                throw new IllegalArgumentException("Unknown formType: " + formType);
            }

            if (args.has("properties") && args.get("properties").isJsonObject())
            {
                applyPropertyMap(child, args.getAsJsonObject("properties"));
            }

            BodyPart part = new BodyPart("");
            part.setForm(child);
            applyBodyPartArgs(part, args);
            parent.parts.addBodyPart(part);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("partId", part.getId());
            out.addProperty("formType", child.getFormId());
            out.addProperty("bone", part.bone.get());
            out.addProperty("saved", true);

            return out;
        }

        String partId = MinecraftServerTools.requireString(args, "partId");
        BaseValue rawPart = parent.parts.get(partId);
        BodyPart part = rawPart instanceof BodyPart bp ? bp : null;

        if (part == null)
        {
            throw new IllegalArgumentException("BodyPart not found: " + partId);
        }

        if ("set".equals(action))
        {
            applyBodyPartArgs(part, args);

            if (args.has("properties") && args.get("properties").isJsonObject() && part.getForm() != null)
            {
                applyPropertyMap(part.getForm(), args.getAsJsonObject("properties"));
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("partId", part.getId());
            out.addProperty("bone", part.bone.get());
            out.addProperty("saved", true);

            return out;
        }

        if ("remove".equals(action))
        {
            parent.parts.removeBodyPart(part);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("removed", partId);
            out.addProperty("saved", true);

            return out;
        }

        if ("reorder".equals(action))
        {
            int index = MinecraftServerTools.requireInt(args, "index");
            parent.parts.moveBodyPart(part, index);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("partId", partId);
            out.addProperty("index", index);
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported body_parts action: " + action);
    }


    private static void applyBodyPartArgs(BodyPart part, JsonObject args)
    {
        if (args.has("bone") && !args.get("bone").isJsonNull())
        {
            part.bone.set(args.get("bone").getAsString());
        }

        if (args.has("useTarget") && !args.get("useTarget").isJsonNull())
        {
            part.useTarget.set(args.get("useTarget").getAsBoolean());
        }

        if (args.has("inheritPosition") && !args.get("inheritPosition").isJsonNull())
        {
            part.inheritPosition.set(args.get("inheritPosition").getAsBoolean());
        }

        if (args.has("inheritRotation") && !args.get("inheritRotation").isJsonNull())
        {
            part.inheritRotation.set(args.get("inheritRotation").getAsBoolean());
        }

        if (args.has("inheritScale") && !args.get("inheritScale").isJsonNull())
        {
            part.inheritScale.set(args.get("inheritScale").getAsBoolean());
        }

        if (args.has("transform") && args.get("transform").isJsonObject())
        {
            Transform copy = part.transform.get().copy();
            applyTransform(copy, args.getAsJsonObject("transform"), !optionalBool(args, "radians", false));
            part.transform.set(copy);
        }
    }


    private static JsonArray serializeBodyParts(Form parent)
    {
        JsonArray arr = new JsonArray();

        for (BodyPart part : parent.parts.getAllTyped())
        {
            JsonObject p = new JsonObject();
            p.addProperty("partId", part.getId());
            p.addProperty("bone", part.bone.get());
            p.addProperty("useTarget", part.useTarget.get());
            p.addProperty("inheritPosition", part.inheritPosition.get());
            p.addProperty("inheritRotation", part.inheritRotation.get());
            p.addProperty("inheritScale", part.inheritScale.get());
            p.add("transform", serializeTransform(part.transform.get()));

            Form child = part.getForm();

            if (child != null)
            {
                p.addProperty("formType", child.getFormId());
                p.addProperty("visible", child.visible.get());
                p.addProperty("name", child.name.get());

                if (child instanceof ModelForm mf)
                {
                    p.addProperty("model", mf.model.get());
                }

                if (!child.parts.getAllTyped().isEmpty())
                {
                    p.add("parts", serializeBodyParts(child));
                }
            }

            arr.add(p);
        }

        return arr;
    }


    private static void applyOptionalInterp(KeyframeChannel<?> ch, int idx, JsonObject obj)
    {
        if (idx >= 0 && obj.has("interp") && !obj.get("interp").isJsonNull())
        {
            ch.get(idx).getInterpolation().setInterp(Interpolations.get(obj.get("interp").getAsString()));
        }
    }


    public static boolean hasArg(JsonObject args, String key)
    {
        return args != null && args.has(key) && !args.get(key).isJsonNull();
    }


    public static float requireFloat(JsonObject args, String key)
    {
        if (!hasArg(args, key))
        {
            throw new IllegalArgumentException("Missing required number parameter: " + key);
        }

        return args.get(key).getAsFloat();
    }


    public static JsonArray requireArray(JsonObject args, String key)
    {
        if (!hasArg(args, key) || !args.get(key).isJsonArray())
        {
            throw new IllegalArgumentException("Missing required array parameter: " + key);
        }

        return args.getAsJsonArray(key);
    }


    public static float optFloat(JsonObject args, String key, float fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsFloat() : fallback;
    }


    public static int optInt(JsonObject args, String key, int fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsInt() : fallback;
    }


    public static String optionalString(JsonObject args, String key)
    {
        return hasArg(args, key) ? args.get(key).getAsString() : null;
    }


    public static boolean optionalBool(JsonObject args, String key, boolean fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsBoolean() : fallback;
    }


    private static JsonObject poseSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "replayIndex", "action"},
            "id", "string", "Film ID",
            "replayIndex", "integer", "Replay index",
            "action", "string", "get | set_bone | reset | keyframe_bone | keyframe_pose | list_tracks | actions_set",
            "formPath", "string", "Optional nested body-part form path",
            "overlay", "boolean", "Target pose_overlay instead of pose (default false)",
            "radians", "boolean", "Interpret rotations as radians instead of degrees (default false)",
            "bone", "string", "Bone/limb name",
            "bones", "object", "Map of boneName -> {translate, rotate, scale, fix, visible, color, lighting} (or array of bone names for reset)",
            "translate", "array", "[x, y, z] translation",
            "rotate", "array", "[x, y, z] rotation in degrees (or radians if radians=true)",
            "scale", "array", "[x, y, z] scale",
            "tick", "number", "Keyframe tick (for keyframe_bone / keyframe_pose / actions_set)",
            "interp", "string", "Interpolation key (e.g. linear, cubic_inout, bezier)",
            "entries", "array", "Bulk array for keyframe_bone: [{bone, tick, translate?, rotate?, scale?, interp?}]",
            "fromCurrent", "boolean", "For keyframe_pose: start from current pose (default true)",
            "slot", "string", "For actions_set: action slot name (e.g. idle, running)",
            "name", "string", "For actions_set: animation name",
            "loop", "boolean", "For actions_set: loop flag",
            "speed", "number", "For actions_set: playback speed",
            "fade", "number", "For actions_set: fade ticks",
            "remove", "boolean", "For actions_set: remove slot override"
        );
    }


    private static JsonObject formPropertyKeyframeSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "replayIndex", "action", "property"},
            "id", "string", "Film ID",
            "replayIndex", "integer", "Replay index",
            "action", "string", "list | set | bulk | delete",
            "formPath", "string", "Optional nested body-part form path",
            "property", "string", "Form property name (e.g. transform, color, visible, intensity, air)",
            "tick", "number", "Keyframe tick",
            "value", "string", "Keyframe value (primitive, JSON, or BBS SNBT string)",
            "interp", "string", "Optional interpolation key",
            "entries", "array", "For bulk: [{tick, value, interp?}]",
            "index", "integer", "For delete: keyframe index"
        );
    }


    private static JsonObject bodyPartsSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "replayIndex", "action"},
            "id", "string", "Film ID",
            "replayIndex", "integer", "Replay index",
            "action", "string", "list | add | set | remove | reorder",
            "parentPath", "string", "Optional parent body-part path for nested hierarchies",
            "partId", "string", "Stable BodyPart ID (for set/remove/reorder)",
            "formType", "string", "For add: registered form type (e.g. bbs:item, bbs:point_light, bbs:model, bbs:particle)",
            "bone", "string", "Bone/limb name to attach to",
            "transform", "object", "{translate: [x,y,z], rotate: [x,y,z], scale: [x,y,z]}",
            "radians", "boolean", "Interpret transform rotate as radians (default false)",
            "useTarget", "boolean", "Use target transform flag",
            "inheritPosition", "boolean", "Inherit parent position (default true)",
            "inheritRotation", "boolean", "Inherit parent rotation (default true)",
            "inheritScale", "boolean", "Inherit parent scale (default true)",
            "properties", "object", "Initial or updated property map for the child form",
            "index", "integer", "For reorder: target index"
        );
    }
}
