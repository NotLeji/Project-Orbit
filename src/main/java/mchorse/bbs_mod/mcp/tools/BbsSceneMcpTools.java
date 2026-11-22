package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.forms.lights.values.LightBarn;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.physics.balloon.BalloonForm;
import mchorse.bbs_mod.physics.chain.FormChain;
import mchorse.bbs_mod.physics.chain.FormChains;
import mchorse.bbs_mod.physics.cloth.ClothForm;
import mchorse.bbs_mod.physics.collision.CollisionMode;
import mchorse.bbs_mod.physics.collision.CollisionSlot;
import mchorse.bbs_mod.physics.collision.FormCollision;
import mchorse.bbs_mod.physics.collision.FormCollisions;
import mchorse.bbs_mod.physics.forms.FormBody;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import mchorse.bbs_mod.physics.ragdoll.FormRagdolls;
import mchorse.bbs_mod.physics.structure.StructureDestruction;
import mchorse.bbs_mod.resources.Link;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Common BBS MCP tools for LezyLight scene control, physics form configuration,
 * ModelBlocks, structures, assets discovery, and video export settings.
 */
public class BbsSceneMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_light_scene",
            "Inspect live LezyLight registry or manage Point/Spot/Area/Ambient LightForms in a film (list_active, list_film, add, set, remove).",
            true,
            lightSceneSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleLightScene(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_physics_form",
            "Inspect or configure physics modifiers on a replay/body-part form (get, set_body, set_authority, set_collision, set_ragdoll, set_chain, set_destruction, clear).",
            true,
            physicsFormSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handlePhysicsForm(args)).toString())
        ));
    }


    private static JsonObject handleLightScene(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");

        if ("list_active".equals(action))
        {
            return listActiveLights();
        }

        String filmId = MinecraftServerTools.requireString(args, "id");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);

        if ("list_film".equals(action))
        {
            return listFilmLights(filmId, film);
        }

        if ("add".equals(action))
        {
            return addFilmLight(args, filmId, film);
        }

        if ("set".equals(action))
        {
            int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
            String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");
            Form form = BbsAnimationMcpTools.resolveForm(BbsAnimationMcpTools.requireReplay(film, replayIndex).form.get(), formPath);

            if (!(form instanceof LightForm lightForm))
            {
                throw new IllegalArgumentException("Target form is not a LightForm: " + form.getFormId());
            }

            applyLightFormArgs(lightForm, args);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = serializeLightForm(lightForm);
            out.addProperty("replayIndex", replayIndex);
            out.addProperty("saved", true);

            return out;
        }

        if ("remove".equals(action))
        {
            int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
            Replay replay = BbsAnimationMcpTools.requireReplay(film, replayIndex);
            String partId = BbsAnimationMcpTools.optionalString(args, "partId");

            if (partId != null && !partId.isEmpty() && replay.form.get() != null)
            {
                BodyPart part = replay.form.get().parts.get(partId) instanceof BodyPart bp ? bp : null;

                if (part == null)
                {
                    throw new IllegalArgumentException("BodyPart not found: " + partId);
                }

                replay.form.get().parts.removeBodyPart(part);
            }
            else
            {
                film.replays.remove(replay);
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("removed", true);
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported light_scene action: " + action);
    }


    private static JsonObject listActiveLights()
    {
        List<Light> lights = LightRegistry.getLights();
        JsonArray arr = new JsonArray();

        for (Light l : lights)
        {
            JsonObject o = new JsonObject();
            o.addProperty("type", String.valueOf(l.type));
            o.addProperty("x", l.x);
            o.addProperty("y", l.y);
            o.addProperty("z", l.z);
            o.addProperty("r", l.r);
            o.addProperty("g", l.g);
            o.addProperty("b", l.b);
            o.addProperty("intensity", l.intensity);
            o.addProperty("range", l.range);
            o.addProperty("shadows", l.shadows);
            o.addProperty("volumetric", l.volumetric);

            if (l.formId != null)
            {
                o.addProperty("formId", l.formId);
            }

            arr.add(o);
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", LightRegistry.getCount());
        out.addProperty("dropped", LightRegistry.getDropped());
        out.add("lights", arr);

        return out;
    }


    private static JsonObject listFilmLights(String filmId, Film film)
    {
        JsonArray arr = new JsonArray();
        List<Replay> replays = film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            Form root = replays.get(i).form.get();

            if (root != null)
            {
                collectLightsRecursive(arr, i, "", root);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("filmId", filmId);
        out.addProperty("count", arr.size());
        out.add("lights", arr);

        return out;
    }


    private static void collectLightsRecursive(JsonArray arr, int replayIndex, String path, Form form)
    {
        if (form instanceof LightForm lf)
        {
            JsonObject o = serializeLightForm(lf);
            o.addProperty("replayIndex", replayIndex);
            o.addProperty("formPath", path);
            arr.add(o);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                String childPath = path.isEmpty() ? part.getId() : path + "/" + part.getId();
                collectLightsRecursive(arr, replayIndex, childPath, part.getForm());
            }
        }
    }


    private static JsonObject addFilmLight(JsonObject args, String filmId, Film film)
    {
        String rawType = MinecraftServerTools.requireString(args, "lightType").toLowerCase(Locale.ROOT);
        Link link = rawType.contains(":") ? Link.create(rawType) : Link.bbs(rawType.endsWith("_light") ? rawType : rawType + "_light");
        Form created = BBSMod.getForms().create(link);

        if (!(created instanceof LightForm lightForm))
        {
            throw new IllegalArgumentException("Not a valid lightType (point_light, spot_light, area_light, ambient_light): " + rawType);
        }

        applyLightFormArgs(lightForm, args);

        if (args.has("replayIndex") && !args.get("replayIndex").isJsonNull())
        {
            int replayIndex = args.get("replayIndex").getAsInt();
            Replay replay = BbsAnimationMcpTools.requireReplay(film, replayIndex);
            Form parent = BbsAnimationMcpTools.resolveForm(replay.form.get(), BbsAnimationMcpTools.optionalString(args, "parentPath"));
            BodyPart part = new BodyPart("");
            part.setForm(lightForm);

            if (args.has("bone") && !args.get("bone").isJsonNull())
            {
                part.bone.set(args.get("bone").getAsString());
            }

            parent.parts.addBodyPart(part);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            JsonObject out = serializeLightForm(lightForm);
            out.addProperty("replayIndex", replayIndex);
            out.addProperty("partId", part.getId());
            out.addProperty("saved", true);

            return out;
        }

        Replay replay = new Replay("");
        replay.form.set(lightForm);
        String label = BbsAnimationMcpTools.optionalString(args, "label");
        replay.label.set(label != null ? label : lightForm.getFormId());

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

        film.replays.add(replay);
        BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = serializeLightForm(lightForm);
        out.addProperty("replayIndex", film.replays.getList().size() - 1);
        out.addProperty("saved", true);

        return out;
    }


    public static void applyLightFormArgs(LightForm lf, JsonObject args)
    {
        if (args.has("color") && !args.get("color").isJsonNull())
        {
            lf.color.get().set(BbsAnimationMcpTools.parseColorInt(args.get("color")));
        }

        if (args.has("intensity") && !args.get("intensity").isJsonNull())
        {
            lf.intensity.set(args.get("intensity").getAsFloat());
        }

        if (args.has("range") && !args.get("range").isJsonNull())
        {
            lf.range.set(args.get("range").getAsFloat());
        }

        if (args.has("useTemperature") && !args.get("useTemperature").isJsonNull())
        {
            lf.useTemperature.set(args.get("useTemperature").getAsBoolean());
        }

        if (args.has("temperature") && !args.get("temperature").isJsonNull())
        {
            lf.temperature.set(args.get("temperature").getAsFloat());
        }

        if (args.has("shadows") && !args.get("shadows").isJsonNull())
        {
            lf.shadows.set(args.get("shadows").getAsBoolean());
        }

        if (args.has("shadowSoftness") && !args.get("shadowSoftness").isJsonNull())
        {
            lf.shadowSoftness.set(args.get("shadowSoftness").getAsFloat());
        }

        if (lf instanceof PointLightForm pl && args.has("sourceRadius") && !args.get("sourceRadius").isJsonNull())
        {
            pl.sourceRadius.set(args.get("sourceRadius").getAsFloat());
        }

        if (lf instanceof SpotLightForm sl)
        {
            if (args.has("angle") && !args.get("angle").isJsonNull())
            {
                sl.angle.set(args.get("angle").getAsFloat());
            }

            if (args.has("innerAngle") && !args.get("innerAngle").isJsonNull())
            {
                sl.innerAngle.set(args.get("innerAngle").getAsFloat());
            }

            if (args.has("sourceRadius") && !args.get("sourceRadius").isJsonNull())
            {
                sl.sourceRadius.set(args.get("sourceRadius").getAsFloat());
            }
        }

        if (lf instanceof AreaLightForm al)
        {
            if (args.has("shape") && !args.get("shape").isJsonNull())
            {
                al.shape.set(args.get("shape").getAsInt());
            }

            if (args.has("width") && !args.get("width").isJsonNull())
            {
                al.width.set(args.get("width").getAsFloat());
            }

            if (args.has("height") && !args.get("height").isJsonNull())
            {
                al.height.set(args.get("height").getAsFloat());
            }

            if (args.has("twoSided") && !args.get("twoSided").isJsonNull())
            {
                al.twoSided.set(args.get("twoSided").getAsBoolean());
            }

            if (args.has("barn") && args.get("barn").isJsonObject())
            {
                JsonObject b = args.getAsJsonObject("barn");
                LightBarn barn = al.barn.get().copy();

                if (b.has("top"))
                {
                    barn.top = b.get("top").getAsFloat();
                }

                if (b.has("bottom"))
                {
                    barn.bottom = b.get("bottom").getAsFloat();
                }

                if (b.has("left"))
                {
                    barn.left = b.get("left").getAsFloat();
                }

                if (b.has("right"))
                {
                    barn.right = b.get("right").getAsFloat();
                }

                if (b.has("softness"))
                {
                    barn.softness = b.get("softness").getAsFloat();
                }

                al.barn.set(barn);
            }
        }

        if (lf instanceof AmbientLightForm am)
        {
            if (args.has("mode") && !args.get("mode").isJsonNull())
            {
                am.mode.set(args.get("mode").getAsInt());
            }

            if (args.has("volume") && !args.get("volume").isJsonNull())
            {
                am.volume.set(args.get("volume").getAsInt());
            }

            if (args.has("sizeX") && !args.get("sizeX").isJsonNull())
            {
                am.sizeX.set(args.get("sizeX").getAsFloat());
            }

            if (args.has("sizeY") && !args.get("sizeY").isJsonNull())
            {
                am.sizeY.set(args.get("sizeY").getAsFloat());
            }

            if (args.has("sizeZ") && !args.get("sizeZ").isJsonNull())
            {
                am.sizeZ.set(args.get("sizeZ").getAsFloat());
            }
        }

        if (args.has("air") && args.get("air").isJsonObject())
        {
            JsonObject a = args.getAsJsonObject("air");
            LightAir air = lf.air.get().copy();

            if (a.has("beam"))
            {
                air.beam = a.get("beam").getAsFloat();
            }

            if (a.has("haze"))
            {
                air.haze = a.get("haze").getAsFloat();
            }

            if (a.has("dust"))
            {
                air.dust = a.get("dust").getAsFloat();
            }

            if (a.has("prism"))
            {
                air.prism = a.get("prism").getAsFloat();
            }

            if (a.has("bounce"))
            {
                air.bounce = a.get("bounce").getAsFloat();
            }

            lf.air.set(air);
        }

        if (args.has("style") && args.get("style").isJsonObject())
        {
            JsonObject s = args.getAsJsonObject("style");
            LightStyle style = lf.style.get().copy();

            if (s.has("rim"))
            {
                style.rim = s.get("rim").getAsFloat();
            }

            if (s.has("sheen"))
            {
                style.sheen = s.get("sheen").getAsFloat();
            }

            if (s.has("outline"))
            {
                style.outline = s.get("outline").getAsFloat();
            }

            lf.style.set(style);
        }

        if (args.has("toon") && args.get("toon").isJsonObject())
        {
            JsonObject t = args.getAsJsonObject("toon");
            LightToon toon = lf.toon.get().copy();

            if (t.has("enabled"))
            {
                toon.enabled = t.get("enabled").getAsBoolean();
            }

            if (t.has("softness"))
            {
                toon.softness = t.get("softness").getAsFloat();
            }

            if (t.has("shadowTint"))
            {
                toon.shadowTint = t.get("shadowTint").getAsFloat();
            }

            if (t.has("shadowLevel"))
            {
                toon.shadowLevel = t.get("shadowLevel").getAsFloat();
            }

            lf.toon.set(toon);
        }

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            BbsAnimationMcpTools.applyPropertyMap(lf, args.getAsJsonObject("properties"));
        }
    }


    private static JsonObject serializeLightForm(LightForm lf)
    {
        JsonObject o = new JsonObject();
        o.addProperty("formType", lf.getFormId());
        o.addProperty("intensity", lf.intensity.get());
        o.addProperty("range", lf.range.get());
        o.addProperty("shadows", lf.shadows.get());
        o.addProperty("useTemperature", lf.useTemperature.get());
        o.addProperty("temperature", lf.temperature.get());
        o.addProperty("color", String.format("#%08X", lf.color.get().getARGBColor()));

        return o;
    }


    private static JsonObject handlePhysicsForm(JsonObject args)
    {
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String action = MinecraftServerTools.requireString(args, "action");
        String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");
        Film film = BbsCommonTools.loadFilmOrThrow(filmId);
        Replay replay = BbsAnimationMcpTools.requireReplay(film, replayIndex);
        Form form = BbsAnimationMcpTools.resolveForm(replay.form.get(), formPath);

        if ("get".equals(action))
        {
            return serializePhysicsForm(form);
        }

        if ("set_body".equals(action))
        {
            FormBody cur = PhysicsForms.getBody(form);
            FormBody updated = new FormBody(
                BbsAnimationMcpTools.optionalBool(args, "enabled", true),
                BbsAnimationMcpTools.optionalBool(args, "passive", cur.passive()),
                optFloat(args, "mass", cur.mass() > 0F ? cur.mass() : 1F),
                optFloat(args, "friction", cur.friction()),
                optFloat(args, "restitution", cur.restitution()),
                optFloat(args, "linearDamping", cur.linearDamping()),
                optFloat(args, "angularDamping", cur.angularDamping()),
                optFloat(args, "gravity", cur.gravity()),
                BbsAnimationMcpTools.optionalBool(args, "asleep", cur.asleep()),
                optInt(args, "lockMove", cur.lockMove()),
                optInt(args, "lockSpin", cur.lockSpin())
            );
            PhysicsForms.setBody(form, updated);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_authority".equals(action))
        {
            float auth = args.get("authority").getAsFloat();
            PhysicsForms.setAuthority(form, auth);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_collision".equals(action))
        {
            String slotName = BbsAnimationMcpTools.optionalString(args, "slot");
            String key = slotName == null ? FormCollision.SELF : slotName;
            CollisionMode mode = CollisionMode.valueOf(MinecraftServerTools.requireString(args, "mode").toUpperCase(Locale.ROOT));
            FormCollision cur = FormCollisions.get(form);
            CollisionSlot slot = new CollisionSlot(mode, Collections.emptyList());
            FormCollisions.set(form, cur.with(key, slot));
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_ragdoll".equals(action))
        {
            if (!(form instanceof ModelForm))
            {
                throw new IllegalArgumentException("set_ragdoll requires a ModelForm");
            }

            FormRagdoll cur = FormRagdolls.get(form);
            Set<String> excluded = args.has("excluded") && args.get("excluded").isJsonArray()
                ? toStringSet(args.getAsJsonArray("excluded"))
                : cur.excluded();
            FormRagdoll updated = new FormRagdoll(
                BbsAnimationMcpTools.optionalBool(args, "enabled", true),
                excluded,
                cur.joints(),
                optFloat(args, "mass", cur.mass()),
                optFloat(args, "damping", cur.damping()),
                optFloat(args, "friction", cur.friction()),
                optFloat(args, "gravity", cur.gravity()),
                BbsAnimationMcpTools.optionalBool(args, "selfCollide", cur.selfCollide()),
                optFloat(args, "muscles", cur.muscles()),
                optFloat(args, "muscleDamping", cur.muscleDamping())
            );
            FormRagdolls.set(form, updated);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_chain".equals(action))
        {
            if (!(form instanceof ModelForm))
            {
                throw new IllegalArgumentException("set_chain requires a ModelForm");
            }

            FormChain cur = FormChains.get(form);
            Set<String> bones = args.has("bones") && args.get("bones").isJsonArray()
                ? toStringSet(args.getAsJsonArray("bones"))
                : cur.bones();
            FormChain updated = new FormChain(
                BbsAnimationMcpTools.optionalBool(args, "enabled", true),
                bones,
                optFloat(args, "stiffness", cur.stiffness()),
                optFloat(args, "damping", cur.damping()),
                optFloat(args, "gravity", cur.gravity()),
                optFloat(args, "mass", cur.mass()),
                BbsAnimationMcpTools.optionalBool(args, "selfCollision", cur.selfCollision()),
                optFloat(args, "falloff", cur.falloff()),
                optFloat(args, "bend", cur.bend())
            );
            FormChains.set(form, updated);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_destruction".equals(action))
        {
            if (!(form instanceof StructureForm))
            {
                throw new IllegalArgumentException("set_destruction requires a StructureForm");
            }

            float strength = args.get("strength").getAsFloat();
            StructureDestruction.setStrength(form, strength);
            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("clear".equals(action))
        {
            PhysicsForms.setBody(form, FormBody.EMPTY);
            FormRagdolls.set(form, FormRagdoll.EMPTY);
            FormChains.set(form, FormChain.EMPTY);

            if (form instanceof StructureForm)
            {
                StructureDestruction.setStrength(form, 0F);
            }

            BbsCommonTools.saveFilmToDiskAndBridge(filmId, film);

            return serializePhysicsForm(form);
        }

        throw new IllegalArgumentException("Unsupported physics_form action: " + action);
    }


    public static JsonObject serializePhysicsForm(Form form)
    {
        JsonObject out = new JsonObject();
        out.addProperty("formType", form.getFormId());
        out.addProperty("simulated", PhysicsForms.isSimulated(form));
        out.addProperty("authority", PhysicsForms.getAuthority(form));

        FormBody body = PhysicsForms.getBody(form);
        JsonObject bo = new JsonObject();
        bo.addProperty("enabled", body.enabled());
        bo.addProperty("passive", body.passive());
        bo.addProperty("mass", body.mass());
        bo.addProperty("friction", body.friction());
        bo.addProperty("restitution", body.restitution());
        bo.addProperty("gravity", body.gravity());
        out.add("body", bo);

        if (form instanceof ModelForm)
        {
            FormRagdoll rag = FormRagdolls.get(form);
            JsonObject ro = new JsonObject();
            ro.addProperty("enabled", rag.enabled());
            ro.addProperty("mass", rag.mass());
            ro.addProperty("muscles", rag.muscles());
            out.add("ragdoll", ro);

            FormChain ch = FormChains.get(form);
            JsonObject co = new JsonObject();
            co.addProperty("enabled", ch.enabled());
            co.addProperty("boneCount", ch.bones().size());
            co.addProperty("stiffness", ch.stiffness());
            out.add("chain", co);
        }

        if (form instanceof StructureForm)
        {
            out.addProperty("destructionStrength", StructureDestruction.strength(form));
        }

        if (form instanceof ClothForm cf)
        {
            out.addProperty("clothMass", cf.mass.get());
            out.addProperty("clothStiffness", cf.stiffness.get());
        }

        if (form instanceof BalloonForm bf)
        {
            out.addProperty("balloonRadius", bf.radius.get());
            out.addProperty("balloonInflation", bf.inflation.get());
        }

        return out;
    }


    private static Set<String> toStringSet(JsonArray arr)
    {
        Set<String> set = new LinkedHashSet<>();

        for (JsonElement el : arr)
        {
            set.add(el.getAsString());
        }

        return set;
    }


    private static float optFloat(JsonObject args, String key, float fallback)
    {
        return args.has(key) && !args.get(key).isJsonNull() ? args.get(key).getAsFloat() : fallback;
    }


    private static int optInt(JsonObject args, String key, int fallback)
    {
        return args.has(key) && !args.get(key).isJsonNull() ? args.get(key).getAsInt() : fallback;
    }


    private static JsonObject lightSceneSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "list_active | list_film | add | set | remove",
            "id", "string", "Film ID (required for list_film, add, set, remove)",
            "lightType", "string", "For add: point_light | spot_light | area_light | ambient_light",
            "replayIndex", "integer", "Target replay index (optional for add to attach as BodyPart)",
            "parentPath", "string", "Optional nested parent body-part path",
            "formPath", "string", "Optional nested light form path for set",
            "partId", "string", "Optional BodyPart ID for remove",
            "bone", "string", "Bone name when attaching light as BodyPart",
            "label", "string", "Label for newly created light replay",
            "x", "number", "Initial X when adding light replay",
            "y", "number", "Initial Y when adding light replay",
            "z", "number", "Initial Z when adding light replay",
            "color", "string", "Hex color (#RRGGBB or #AARRGGBB)",
            "intensity", "number", "Light intensity (0..50)",
            "range", "number", "Light range (0.1..256)",
            "useTemperature", "boolean", "Use Kelvin temperature instead of RGB color",
            "temperature", "number", "Color temperature in Kelvin (1000..15000)",
            "shadows", "boolean", "Enable shadows",
            "shadowSoftness", "number", "Shadow softness (0..2)",
            "sourceRadius", "number", "Point/Spot source radius",
            "angle", "number", "Spot outer cone angle (1..179)",
            "innerAngle", "number", "Spot inner cone angle (0..179)",
            "shape", "integer", "Area shape: 0=RECT, 1=DISC, 2=TUBE, 3=SPHERE",
            "width", "number", "Area light width",
            "height", "number", "Area light height",
            "twoSided", "boolean", "Area light two-sided flag",
            "air", "object", "Volumetric struct {beam, haze, dust, prism, bounce}",
            "barn", "object", "Area barn doors {top, bottom, left, right, softness}",
            "style", "object", "Style struct {rim, sheen, outline}",
            "toon", "object", "Toon struct {enabled, softness, shadowTint, shadowLevel}",
            "properties", "object", "Additional raw LightForm properties"
        );
    }


    private static JsonObject physicsFormSchema()
    {
        return MinecraftServerTools.schema(new String[] {"id", "replayIndex", "action"},
            "id", "string", "Film ID",
            "replayIndex", "integer", "Replay index",
            "action", "string", "get | set_body | set_authority | set_collision | set_ragdoll | set_chain | set_destruction | clear",
            "formPath", "string", "Optional nested body-part form path",
            "enabled", "boolean", "Enable modifier",
            "passive", "boolean", "For set_body: passive collider flag",
            "mass", "number", "Mass",
            "friction", "number", "Friction",
            "restitution", "number", "Bounciness / restitution",
            "linearDamping", "number", "Linear damping",
            "angularDamping", "number", "Angular damping",
            "gravity", "number", "Gravity multiplier",
            "authority", "number", "For set_authority: kinematic authority (0..1)",
            "slot", "string", "For set_collision: slot name (default empty = self)",
            "mode", "string", "For set_collision: NONE | AUTO | PIXELS | CUSTOM",
            "excluded", "array", "For set_ragdoll: excluded bone names",
            "bones", "array", "For set_chain: simulated bone names",
            "stiffness", "number", "For set_chain: stiffness",
            "damping", "number", "Damping",
            "muscles", "number", "For set_ragdoll: muscle strength",
            "muscleDamping", "number", "For set_ragdoll: muscle damping",
            "strength", "number", "For set_destruction: structure strength"
        );
    }
}
