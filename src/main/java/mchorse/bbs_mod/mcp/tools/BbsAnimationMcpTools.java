package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.values.ValueModelTransformationMode;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.render.model.json.ModelTransformationMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Common BBS MCP tools for unified form, model, body-part, morph, and pose management.
 */
public class BbsAnimationMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_form",
            "Unified form, model, body-part, preview, and morph manager: list/inspect form types and installed models, inspect/replace/edit/copy replay forms and properties, render isolated studio previews, manage BodyParts hierarchy, or control player morphs.",
            true,
            formSchema(),
            (args) ->
            {
                String action = McpToolHelpers.optionalString(args, "action", "").toLowerCase();

                if ("preview".equals(action))
                {
                    McpToolHelpers.ClientFormPreviewBridge preview = McpToolHelpers.getClientFormPreviewBridge();

                    if (preview == null)
                    {
                        throw new IllegalStateException("Form studio preview requires a running Minecraft client");
                    }

                    return preview.previewForm(args);
                }

                if (action.startsWith("morph_"))
                {
                    return McpProtocol.textResult(McpDispatcher.runOnServer(() -> BbsRigMorphMcpTools.handleMorph(MinecraftServerTools.requireServer(), args)).toString());
                }

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleForm(args)).toString());
            }
        ));
    }


    public static Character requireReplay(Project film, int replayIndex)
    {
        List<Character> list = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= list.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        return list.get(replayIndex);
    }


    public static Form resolveForm(Form root, String formPath)
    {
        return McpToolHelpers.resolveForm(root, formPath);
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

        List<String> validEnums = getValidEnumValues(prop);

        if (validEnums != null)
        {
            String rawEnum = valueEl != null && valueEl.isJsonPrimitive() ? valueEl.getAsString() : "";

            if (!validEnums.contains(rawEnum))
            {
                throw new IllegalArgumentException("Invalid value '" + rawEnum + "' for property '" + key + "'. Valid values: " + validEnums);
            }

            prop.fromData(new StringType(rawEnum));
        }
        else if (prop instanceof ValueString vs && valueEl != null && valueEl.isJsonPrimitive())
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


    public static List<String> getValidEnumValues(BaseValue prop)
    {
        if (prop instanceof ValueModelTransformationMode)
        {
            List<String> values = new ArrayList<>();

            for (ModelTransformationMode mode : ModelTransformationMode.values())
            {
                values.add(mode.asString());
            }

            return values;
        }

        if (prop instanceof BaseValueBasic<?> basic && basic.get() instanceof Enum<?> enumVal)
        {
            Object[] constants = enumVal.getDeclaringClass().getEnumConstants();

            if (constants != null)
            {
                List<String> values = new ArrayList<>();

                for (Object c : constants)
                {
                    values.add(((Enum<?>) c).name().toLowerCase());
                }

                return values;
            }
        }

        return null;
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


    public static JsonObject summarizeFilm(Project film)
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

        for (Character replay : film.replays.getList())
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


    private static JsonObject handleForm(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();

        switch (action)
        {
            case "types":
                return listFormTypes(args);
            case "models":
            {
                McpToolHelpers.ClientModelBridge bridge = requireClientModelBridge();
                String query = optionalString(args, "query");
                int limit = optInt(args, "limit", 100);

                return bridge.listOrSearchModels(query, limit);
            }
            case "model_inspect":
                return requireClientModelBridge().inspectModel(MinecraftServerTools.requireString(args, "model"));
            case "inspect":
                return inspectReplayForm(args);
            case "set":
                return setReplayForm(args);
            case "copy_to":
                return copyReplayForm(args);
            case "parts_list":
                return handleBodyPartsAction(args, "list");
            case "part_add":
                return handleBodyPartsAction(args, "add");
            case "part_set":
                return handleBodyPartsAction(args, "set");
            case "part_remove":
                return handleBodyPartsAction(args, "remove");
            case "part_reorder":
                return handleBodyPartsAction(args, "reorder");
            default:
                throw new IllegalArgumentException("Unsupported bbs_form action: " + action);
        }
    }


    private static McpToolHelpers.ClientModelBridge requireClientModelBridge()
    {
        McpToolHelpers.ClientModelBridge bridge = McpToolHelpers.getClientModelBridge();

        if (bridge == null)
        {
            throw new IllegalStateException("Client model inspection is not available in this runtime");
        }

        return bridge;
    }


    private static JsonObject inspectReplayForm(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        int replayIndex = optInt(args, "replayIndex", 0);
        String formPath = optionalString(args, "formPath");
        Character replay = requireReplay(film, replayIndex);
        Form target = resolveForm(replay.form.get(), formPath);

        JsonObject out = new JsonObject();
        out.addProperty("filmId", film.getId());
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("formPath", formPath == null ? "" : formPath);
        out.addProperty("formType", target.getFormId());
        out.addProperty("name", target.name.get());
        out.addProperty("visible", target.visible.get());

        JsonObject props = new JsonObject();

        for (BaseValue value : target.getAll())
        {
            props.addProperty(value.getId(), McpToolHelpers.dataToString(value.toData()));
        }

        out.add("properties", props);
        out.add("parts", serializeBodyParts(target));

        if (optionalBool(args, "includeRawData", false))
        {
            out.addProperty("data", DataToString.toString(FormUtils.toData(target), true));
        }

        return out;
    }


    private static JsonObject setReplayForm(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = optInt(args, "replayIndex", 0);
        String formPath = optionalString(args, "formPath");
        Character replay = requireReplay(film, replayIndex);

        if ((formPath == null || formPath.isEmpty()) && (hasArg(args, "formData") || hasArg(args, "type") || optionalBool(args, "replace", false)))
        {
            Form created = createFormFromArgs(args, replay.form.get());
            replay.form.set(created);
        }

        Form target = replay.form.get();

        if (target == null && hasArg(args, "model"))
        {
            ModelForm mf = new ModelForm();
            mf.model.set(args.get("model").getAsString());
            replay.form.set(mf);
            target = mf;
        }

        target = resolveForm(target, formPath);
        applyCommonFormArgs(target, args, true);

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            applyPropertyMap(target, args.getAsJsonObject("properties"));
        }

        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("formPath", formPath == null ? "" : formPath);
        out.addProperty("formType", target.getFormId());
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject copyReplayForm(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int sourceIndex = MinecraftServerTools.requireInt(args, "sourceReplayIndex");
        Character sourceReplay = requireReplay(film, sourceIndex);
        String sourceFormPath = optionalString(args, "sourceFormPath");
        String targetFormPath = optionalString(args, "targetFormPath");
        Form sourceForm = resolveForm(sourceReplay.form.get(), sourceFormPath);

        List<Integer> targets = new ArrayList<>();

        if (args.has("targetIndices") && args.get("targetIndices").isJsonArray())
        {
            for (JsonElement el : args.getAsJsonArray("targetIndices"))
            {
                targets.add(el.getAsInt());
            }
        }
        else if (hasArg(args, "category"))
        {
            String cat = Character.normalizeCategory(args.get("category").getAsString());
            List<Character> all = film.replays.getList();

            for (int i = 0; i < all.size(); i++)
            {
                if (i != sourceIndex && cat.equals(Character.normalizeCategory(all.get(i).category.get())))
                {
                    targets.add(i);
                }
            }
        }
        else
        {
            throw new IllegalArgumentException("Missing required targetIndices array or category filter");
        }

        JsonArray applied = new JsonArray();

        for (int idx : targets)
        {
            Character targetReplay = requireReplay(film, idx);
            Form copied = FormUtils.copy(sourceForm);

            if (targetFormPath == null || targetFormPath.isEmpty())
            {
                targetReplay.form.set(copied);
            }
            else
            {
                int slash = targetFormPath.lastIndexOf('/');
                Form parent = slash < 0 ? targetReplay.form.get() : resolveForm(targetReplay.form.get(), targetFormPath.substring(0, slash));
                String seg = slash < 0 ? targetFormPath : targetFormPath.substring(slash + 1);
                BodyPart part = McpToolHelpers.resolveBodyPart(parent, seg);

                if (part == null)
                {
                    throw new IllegalArgumentException("Target BodyPart not found at path: " + targetFormPath + " on replay " + idx);
                }

                part.setForm(copied);
            }

            applied.add(idx);
        }

        boolean saved = McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("sourceReplayIndex", sourceIndex);
        out.addProperty("copiedCount", applied.size());
        out.add("targetIndices", applied);
        out.addProperty("saved", saved);

        return out;
    }


    private static Form createFormFromArgs(JsonObject args, Form existing)
    {
        String rawData = optionalString(args, "formData");

        if (rawData != null && !rawData.isEmpty())
        {
            BaseType parsed = DataToString.fromString(rawData);

            if (!(parsed instanceof MapType map))
            {
                throw new IllegalArgumentException("Invalid SNBT formData");
            }

            Form parsedForm = FormUtils.fromData(map);

            if (parsedForm == null)
            {
                throw new IllegalArgumentException("Could not parse formData into a Form");
            }

            return parsedForm;
        }

        String requestedType = optionalString(args, "type");

        if (requestedType != null && !requestedType.isEmpty())
        {
            Link link = requestedType.contains(":") ? Link.create(requestedType) : Link.bbs(requestedType);
            Form created = BBSMod.getForms().create(link);

            if (created == null)
            {
                throw new IllegalArgumentException("Unknown form type: " + requestedType);
            }

            return created;
        }

        if (existing != null)
        {
            return existing;
        }

        return new ModelForm();
    }


    private static void applyCommonFormArgs(Form target, JsonObject args, boolean applyTransform)
    {
        if (target instanceof ModelForm mf)
        {
            String model = optionalString(args, "model");

            if (model != null)
            {
                mf.model.set(model);
            }

            String texture = optionalString(args, "texture");

            if (texture != null)
            {
                BaseValue texVal = mf.get("texture");

                if (texVal != null)
                {
                    applySingleProperty(mf, "texture", args.get("texture"));
                }
            }
        }

        if (hasArg(args, "visible"))
        {
            target.visible.set(args.get("visible").getAsBoolean());
        }

        if (hasArg(args, "name"))
        {
            target.name.set(args.get("name").getAsString());
        }

        if (hasArg(args, "color"))
        {
            BaseValue colorVal = target.get("color");

            if (colorVal != null)
            {
                applySingleProperty(target, "color", args.get("color"));
            }
        }

        if (applyTransform && hasArg(args, "scale"))
        {
            Transform copy = target.transform.get().copy();
            JsonElement s = args.get("scale");

            if (s.isJsonArray())
            {
                JsonArray arr = s.getAsJsonArray();
                copy.scale.set(
                    arr.size() > 0 ? arr.get(0).getAsFloat() : copy.scale.x,
                    arr.size() > 1 ? arr.get(1).getAsFloat() : copy.scale.y,
                    arr.size() > 2 ? arr.get(2).getAsFloat() : copy.scale.z
                );
            }
            else if (s.isJsonPrimitive())
            {
                float uniform = s.getAsFloat();
                copy.scale.set(uniform, uniform, uniform);
            }

            target.transform.set(copy);
        }

        if (applyTransform && args.has("transform") && args.get("transform").isJsonObject())
        {
            Transform copy = target.transform.get().copy();
            applyTransform(copy, args.getAsJsonObject("transform"), !optionalBool(args, "radians", false));
            target.transform.set(copy);
        }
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
                p.addProperty("default", McpToolHelpers.dataToString(value.toData()));
                List<String> validEnums = getValidEnumValues(value);

                if (validEnums != null)
                {
                    JsonArray enumArr = new JsonArray();

                    for (String valid : validEnums)
                    {
                        enumArr.add(valid);
                    }

                    p.add("validValues", enumArr);
                }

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


    public static JsonObject handlePose(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = optInt(args, "replayIndex", 0);
        String action = MinecraftServerTools.requireString(args, "action");
        String formPath = optionalString(args, "formPath");
        Character replay = requireReplay(film, replayIndex);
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


    private static JsonObject setBonePose(JsonObject args, String filmId, Project film, Form target)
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
        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("updatedBones", updated);
        out.addProperty("overlay", overlay);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject resetPose(JsonObject args, String filmId, Project film, Form target)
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
        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("reset", true);
        out.addProperty("remainingBones", copy.transforms.size());

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject keyframeBone(JsonObject args, String filmId, Project film, Character replay, Form root, String formPath)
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

        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("inserted", inserted);
        out.addProperty("saved", true);

        return out;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonObject keyframeFullPose(JsonObject args, String filmId, Project film, Character replay, Form root, Form target, String formPath)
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
        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("track", TrackId.property(cleanPath, propName).toKey());
        out.addProperty("tick", tick);
        out.addProperty("index", idx);
        out.addProperty("boneCount", pose.transforms.size());
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject setModelActions(JsonObject args, String filmId, Project film, Form target)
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
        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("slot", slot);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject listFormTracks(String filmId, int replayIndex, Character replay)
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


    public static Object parseFactoryValue(IKeyframeFactory<?> factory, JsonElement el)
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


    private static JsonObject handleBodyPartsAction(JsonObject args, String action)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = optInt(args, "replayIndex", 0);
        String parentPath = optionalString(args, "parentPath");
        Character replay = requireReplay(film, replayIndex);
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

            applyCommonFormArgs(child, args, false);

            if (args.has("properties") && args.get("properties").isJsonObject())
            {
                applyPropertyMap(child, args.getAsJsonObject("properties"));
            }

            BodyPart part = new BodyPart("");
            part.setForm(child);
            applyBodyPartArgs(part, args);
            parent.parts.addBodyPart(part);
            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("partId", part.getId());
            out.addProperty("formType", child.getFormId());
            out.addProperty("bone", part.bone.get());
            out.addProperty("saved", true);

            return out;
        }

        String partId = MinecraftServerTools.requireString(args, "partId");
        BodyPart part = McpToolHelpers.resolveBodyPart(parent, partId);

        if (part == null)
        {
            throw new IllegalArgumentException("BodyPart not found: " + partId);
        }

        if ("set".equals(action))
        {
            applyBodyPartArgs(part, args);

            if (part.getForm() != null)
            {
                applyCommonFormArgs(part.getForm(), args, false);

                if (args.has("properties") && args.get("properties").isJsonObject())
                {
                    applyPropertyMap(part.getForm(), args.getAsJsonObject("properties"));
                }
            }

            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("partId", part.getId());
            out.addProperty("bone", part.bone.get());
            out.addProperty("saved", true);

            return out;
        }

        if ("remove".equals(action))
        {
            parent.parts.removeBodyPart(part);
            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("removed", partId);
            out.addProperty("saved", true);

            return out;
        }

        if ("reorder".equals(action))
        {
            int index = MinecraftServerTools.requireInt(args, "index");
            parent.parts.moveBodyPart(part, index);
            McpToolHelpers.saveFilm(filmId, film);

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


    public static void applyOptionalInterp(KeyframeChannel<?> ch, int idx, JsonObject obj)
    {
        if (idx >= 0 && obj.has("interp") && !obj.get("interp").isJsonNull())
        {
            ch.get(idx).getInterpolation().setInterp(BbsProjectExtraTools.parseInterp(obj.get("interp").getAsString()));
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


    private static JsonObject formSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "types | models | model_inspect | inspect | set | copy_to | preview | parts_list | part_add | part_set | part_remove | part_reorder | morph_get | morph_set | morph_clear",
            "id", "string", "Film ID (optional if a film is currently open)",
            "replayIndex", "integer", "Replay index (default 0)",
            "sourceReplayIndex", "integer", "Source replay index for copy_to",
            "category", "string", "Optional target replay category for copy_to (when targetIndices omitted)",
            "formPath", "string", "Optional nested body-part form path (supports stable partId or 0-based numeric index, e.g. '0' or 'partId/0')",
            "sourceFormPath", "string", "Optional nested source form path for copy_to",
            "targetFormPath", "string", "Optional nested target form path for copy_to",
            "parentPath", "string", "Optional parent body-part path for parts_* actions",
            "partId", "string", "BodyPart stable ID or 0-based numeric index (part_set/part_remove/part_reorder)",
            "type", "string", "Form type ID (for types schema query, set replace, or formType alias)",
            "formType", "string", "Registered form type for part_add (e.g. bbs:item, bbs:point_light, bbs:model)",
            "query", "string", "Case-insensitive filter substring for models",
            "limit", "integer", "Max results for models (default 100)",
            "model", "string", "Model key (model_inspect, set, preview, or morph_set)",
            "texture", "string", "Model texture link path (set)",
            "visible", "boolean", "Form visibility (set / part_*)",
            "name", "string", "Form display name",
            "color", "string", "Color hex string or ARGB integer (set)",
            "replace", "boolean", "Force replacing existing form when setting (set)",
            "formData", "string", "Full serialized Form SNBT string (set or preview)",
            "form", "string", "Serialized Form SNBT string (morph_set)",
            "target", "string", "ai (default) | user (for morph_*)",
            "includeRawData", "boolean", "Include full SNBT dump in inspect (default false)",
            "bone", "string", "Parent bone/limb name for part_add/part_set",
            "useTarget", "boolean", "Use target transform flag (part_add/part_set)",
            "inheritPosition", "boolean", "Inherit parent position (default true)",
            "inheritRotation", "boolean", "Inherit parent rotation (default true)",
            "inheritScale", "boolean", "Inherit parent scale (default true)",
            "radians", "boolean", "Interpret transform rotate as radians (default false)",
            "index", "integer", "Target index (part_reorder)",
            "angle", "string", "Studio preview camera preset: three_quarter (default) | front | back | left | right | top | bottom | sheet",
            "focusBone", "string", "Optional bone name to center and frame in preview",
            "tick", "integer", "Optional film/animation tick to evaluate before preview",
            "showPivots", "boolean", "Render bone/pivot XYZ gizmo axes in preview (default false)",
            "showWireframe", "boolean", "Render cube wireframe outlines in preview (default false)",
            "showBounds", "boolean", "Render overall bounding box in preview (default false)",
            "width", "integer", "Preview image width in pixels (default 512)",
            "height", "integer", "Preview image height in pixels (default 512)",
            "savePath", "string", "Optional game-folder relative PNG output path for preview",
            "format", "string", "Preview output format: image (default PNG) | text | ascii | emoji | hybrid",
            "cols", "integer", "Text/ASCII/Emoji grid columns 16..96 (preview, default 40)",
            "rows", "integer", "Text/ASCII/Emoji grid rows 8..48 (preview, default 20)"
        );
        JsonObject props = schema.getAsJsonObject("properties");
        McpToolHelpers.addArrayProp(props, "ticks", "integer", "Optional array of ticks (max 16) for frame-by-frame animation preview in text/ascii/emoji/hybrid format");
        McpToolHelpers.addObjectProp(props, "properties", "Key->value property overrides applied via Form property system (e.g. {color: '#FFFFFFFF', intensity: 2.0})");
        McpToolHelpers.addObjectProp(props, "transform", "Form or BodyPart transform: {translate: [x,y,z], rotate: [x,y,z], scale: [x,y,z]} (in part_add/part_set applies to BodyPart only)");
        McpToolHelpers.addArrayProp(props, "targetIndices", "integer", "Target replay indices for copy_to");

        return schema;
    }
}
