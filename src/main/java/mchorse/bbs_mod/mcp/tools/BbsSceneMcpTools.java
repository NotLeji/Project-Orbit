package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.blocks.ModelBlockSound;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.settings.Settings;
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
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.physics.balloon.BalloonForm;
import mchorse.bbs_mod.physics.chain.FormChain;
import mchorse.bbs_mod.physics.chain.FormChains;
import mchorse.bbs_mod.physics.cloth.ClothForm;
import mchorse.bbs_mod.physics.collision.CollisionMode;
import mchorse.bbs_mod.physics.collision.CollisionSlot;
import mchorse.bbs_mod.physics.collision.FormCollision;
import mchorse.bbs_mod.utils.SystemFonts;
import mchorse.bbs_mod.physics.collision.FormCollisions;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.forms.FormBody;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.destruction.FormDestructionConfig;
import mchorse.bbs_mod.physics.destruction.FormDestructions;
import mchorse.bbs_mod.physics.forms.PhysicsType;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import mchorse.bbs_mod.physics.ragdoll.FormRagdolls;
import mchorse.bbs_mod.physics.structure.StructureDestruction;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StructureSaver;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import mchorse.bbs_mod.vfx.forms.WindForm;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Unified common BBS MCP tools for LezyLight scene & settings, physics forms/world/scene,
 * ModelBlocks, structures, assets discovery, and video export settings helpers.
 */
public class BbsSceneMcpTools
{
    public static void setClientAssetSupplier(ClientAssetSupplier supplier)
    {
        McpToolHelpers.setClientAssetSupplier(supplier == null ? null : supplier::listAssets);
    }


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_light",
            "Unified LezyLight and scene lighting controller: read/write LezyLight quality/shadow settings, inspect active lights, and add/edit/remove Point/Spot/Area/Ambient LightForms in a film.",
            true,
            lightSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleLightScene(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_physics",
            "Unified physics controller: configure replay form rigid bodies/authority/collision/ragdoll/chain/destruction, inspect/toggle world physics settings, and control/bake the live client Jolt physics scene.",
            true,
            physicsSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handlePhysics(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_scene",
            "Unified scene assets & world props manager: browse/search assets (textures, skins, particles, audio, structures, models, fonts), manage placed ModelBlocks, and list/save/clear structures.",
            true,
            sceneSchema(),
            (args) -> McpProtocol.textResult(handleSceneDispatch(args).toString())
        ));
    }


    private static JsonObject handleLightScene(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("config_get".equals(action))
        {
            return getLightConfig();
        }

        if ("config_set".equals(action))
        {
            return setLightConfig(args);
        }

        if ("list_active".equals(action))
        {
            return listActiveLights();
        }

        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();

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
            int replayIndex = optInt(args, "replayIndex", 0);
            String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");
            Form form = McpToolHelpers.resolveForm(McpToolHelpers.requireReplay(film, replayIndex).form.get(), formPath);

            if (!(form instanceof LightForm lightForm))
            {
                throw new IllegalArgumentException("Target form is not a LightForm: " + form.getFormId());
            }

            applyLightFormArgs(lightForm, args);
            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = serializeLightForm(lightForm);
            out.addProperty("replayIndex", replayIndex);
            out.addProperty("saved", true);

            return out;
        }

        if ("remove".equals(action))
        {
            int replayIndex = optInt(args, "replayIndex", 0);
            Character replay = McpToolHelpers.requireReplay(film, replayIndex);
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

            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = new JsonObject();
            out.addProperty("removed", true);
            out.addProperty("saved", true);

            return out;
        }

        throw new IllegalArgumentException("Unsupported bbs_light action: " + action);
    }


    private static JsonObject getLightConfig()
    {
        JsonObject out = new JsonObject();
        out.addProperty("enabled", BBSSettings.lezyLightEnabled != null && BBSSettings.lezyLightEnabled.get());
        out.addProperty("qualityPreset", BBSSettings.lezyLightQualityPreset != null ? BBSSettings.lezyLightQualityPreset.get() : 0);
        out.addProperty("exportQualityPreset", BBSSettings.lezyLightExportQualityPreset != null ? BBSSettings.lezyLightExportQualityPreset.get() : 0);
        out.addProperty("actorPreset", BBSSettings.lezyLightActorPreset != null ? BBSSettings.lezyLightActorPreset.get() : 0);
        out.addProperty("depth16", BBSSettings.lezyLightDepth16 != null && BBSSettings.lezyLightDepth16.get());
        out.addProperty("fastShadows", BBSSettings.lezyLightFastShadows != null ? BBSSettings.lezyLightFastShadows.get() : 0);

        return out;
    }


    private static JsonObject setLightConfig(JsonObject args)
    {
        if (BbsAnimationMcpTools.hasArg(args, "enabled") && BBSSettings.lezyLightEnabled != null)
        {
            BBSSettings.lezyLightEnabled.set(args.get("enabled").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "qualityPreset") && BBSSettings.lezyLightQualityPreset != null)
        {
            BBSSettings.lezyLightQualityPreset.set(args.get("qualityPreset").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "exportQualityPreset") && BBSSettings.lezyLightExportQualityPreset != null)
        {
            BBSSettings.lezyLightExportQualityPreset.set(args.get("exportQualityPreset").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "actorPreset") && BBSSettings.lezyLightActorPreset != null)
        {
            BBSSettings.lezyLightActorPreset.set(args.get("actorPreset").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "depth16") && BBSSettings.lezyLightDepth16 != null)
        {
            BBSSettings.lezyLightDepth16.set(args.get("depth16").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "fastShadows") && BBSSettings.lezyLightFastShadows != null)
        {
            BBSSettings.lezyLightFastShadows.set(args.get("fastShadows").getAsInt());
        }

        Settings bbs = BBSMod.getSettings() != null ? BBSMod.getSettings().modules.get("bbs") : null;

        if (bbs != null)
        {
            bbs.saveLater();
        }

        return getLightConfig();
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
            o.addProperty("dirX", l.dirX);
            o.addProperty("dirY", l.dirY);
            o.addProperty("dirZ", l.dirZ);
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

            if (l.groups != null && !l.groups.isEmpty())
            {
                JsonArray grp = new JsonArray();

                for (String g : l.groups)
                {
                    grp.add(g);
                }

                o.add("groups", grp);
            }

            arr.add(o);
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", LightRegistry.getCount());
        out.addProperty("dropped", LightRegistry.getDropped());
        out.add("lights", arr);

        return out;
    }


    private static JsonObject listFilmLights(String filmId, Project film)
    {
        JsonArray arr = new JsonArray();
        List<Character> replays = film.replays.getList();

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


    private static JsonObject addFilmLight(JsonObject args, String filmId, Project film)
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
            Character replay = BbsAnimationMcpTools.requireReplay(film, replayIndex);
            Form parent = BbsAnimationMcpTools.resolveForm(replay.form.get(), BbsAnimationMcpTools.optionalString(args, "parentPath"));
            BodyPart part = new BodyPart("");
            part.setForm(lightForm);

            if (args.has("bone") && !args.get("bone").isJsonNull())
            {
                part.bone.set(args.get("bone").getAsString());
            }

            parent.parts.addBodyPart(part);
            McpToolHelpers.saveFilm(filmId, film);

            JsonObject out = serializeLightForm(lightForm);
            out.addProperty("replayIndex", replayIndex);
            out.addProperty("partId", part.getId());
            out.addProperty("saved", true);

            return out;
        }

        Character replay = new Character("");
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
        McpToolHelpers.saveFilm(filmId, film);

        JsonObject out = serializeLightForm(lightForm);
        out.addProperty("replayIndex", film.replays.getList().size() - 1);
        out.addProperty("saved", true);

        return out;
    }


    public static void applyLightFormArgs(LightForm lf, JsonObject args)
    {
        if (BbsAnimationMcpTools.hasArg(args, "color"))
        {
            lf.color.preNotify();
            lf.color.get().set(BbsAnimationMcpTools.parseColorInt(args.get("color")));
            lf.color.postNotify();
        }

        if (BbsAnimationMcpTools.hasArg(args, "intensity"))
        {
            lf.intensity.set(args.get("intensity").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "range"))
        {
            lf.range.set(args.get("range").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "useTemperature"))
        {
            lf.useTemperature.set(args.get("useTemperature").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "temperature"))
        {
            lf.temperature.set(args.get("temperature").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "shadows"))
        {
            lf.shadows.set(args.get("shadows").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "shadowSoftness"))
        {
            lf.shadowSoftness.set(args.get("shadowSoftness").getAsFloat());
        }

        if (args.has("groups") && args.get("groups").isJsonArray())
        {
            lf.groups.set(toStringSet(args.getAsJsonArray("groups")));
        }

        applySubtypeLightArgs(lf, args);
        applyLightStructs(lf, args);

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            BbsAnimationMcpTools.applyPropertyMap(lf, args.getAsJsonObject("properties"));
        }
    }


    private static void applySubtypeLightArgs(LightForm lf, JsonObject args)
    {
        if (lf instanceof PointLightForm pl && BbsAnimationMcpTools.hasArg(args, "sourceRadius"))
        {
            pl.sourceRadius.set(args.get("sourceRadius").getAsFloat());
        }

        if (lf instanceof SpotLightForm sl)
        {
            if (BbsAnimationMcpTools.hasArg(args, "angle"))
            {
                sl.angle.set(args.get("angle").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "innerAngle"))
            {
                sl.innerAngle.set(args.get("innerAngle").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "sourceRadius"))
            {
                sl.sourceRadius.set(args.get("sourceRadius").getAsFloat());
            }
        }

        if (lf instanceof AreaLightForm al)
        {
            if (BbsAnimationMcpTools.hasArg(args, "shape"))
            {
                al.shape.set(args.get("shape").getAsInt());
            }

            if (BbsAnimationMcpTools.hasArg(args, "width"))
            {
                al.width.set(args.get("width").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "height"))
            {
                al.height.set(args.get("height").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "twoSided"))
            {
                al.twoSided.set(args.get("twoSided").getAsBoolean());
            }

            if (args.has("barn") && args.get("barn").isJsonObject())
            {
                JsonObject b = args.getAsJsonObject("barn");
                LightBarn barn = al.barn.get().copy();
                barn.top = BbsAnimationMcpTools.optFloat(b, "top", barn.top);
                barn.bottom = BbsAnimationMcpTools.optFloat(b, "bottom", barn.bottom);
                barn.left = BbsAnimationMcpTools.optFloat(b, "left", barn.left);
                barn.right = BbsAnimationMcpTools.optFloat(b, "right", barn.right);
                barn.softness = BbsAnimationMcpTools.optFloat(b, "softness", barn.softness);
                al.barn.set(barn);
            }
        }

        if (lf instanceof AmbientLightForm am)
        {
            if (BbsAnimationMcpTools.hasArg(args, "mode"))
            {
                am.mode.set(args.get("mode").getAsInt());
            }

            if (BbsAnimationMcpTools.hasArg(args, "volume"))
            {
                am.volume.set(args.get("volume").getAsInt());
            }

            if (BbsAnimationMcpTools.hasArg(args, "sizeX"))
            {
                am.sizeX.set(args.get("sizeX").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "sizeY"))
            {
                am.sizeY.set(args.get("sizeY").getAsFloat());
            }

            if (BbsAnimationMcpTools.hasArg(args, "sizeZ"))
            {
                am.sizeZ.set(args.get("sizeZ").getAsFloat());
            }
        }
    }


    private static void applyLightStructs(LightForm lf, JsonObject args)
    {
        if (args.has("air") && args.get("air").isJsonObject())
        {
            JsonObject a = args.getAsJsonObject("air");
            LightAir air = lf.air.get().copy();
            air.beam = BbsAnimationMcpTools.optFloat(a, "beam", air.beam);
            air.haze = BbsAnimationMcpTools.optFloat(a, "haze", air.haze);
            air.dust = BbsAnimationMcpTools.optFloat(a, "dust", air.dust);
            air.prism = BbsAnimationMcpTools.optFloat(a, "prism", air.prism);
            air.bounce = BbsAnimationMcpTools.optFloat(a, "bounce", air.bounce);
            lf.air.set(air);
        }

        if (args.has("style") && args.get("style").isJsonObject())
        {
            JsonObject s = args.getAsJsonObject("style");
            LightStyle style = lf.style.get().copy();
            style.rim = BbsAnimationMcpTools.optFloat(s, "rim", style.rim);
            style.sheen = BbsAnimationMcpTools.optFloat(s, "sheen", style.sheen);
            style.outline = BbsAnimationMcpTools.optFloat(s, "outline", style.outline);
            lf.style.set(style);
        }

        if (args.has("toon") && args.get("toon").isJsonObject())
        {
            JsonObject t = args.getAsJsonObject("toon");
            LightToon toon = lf.toon.get().copy();
            toon.enabled = BbsAnimationMcpTools.optionalBool(t, "enabled", toon.enabled);
            toon.softness = BbsAnimationMcpTools.optFloat(t, "softness", toon.softness);
            toon.shadowTint = BbsAnimationMcpTools.optFloat(t, "shadowTint", toon.shadowTint);
            toon.shadowLevel = BbsAnimationMcpTools.optFloat(t, "shadowLevel", toon.shadowLevel);
            lf.toon.set(toon);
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


    private static JsonObject handlePhysics(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("world_status".equals(action))
        {
            return getPhysicsWorldStatus();
        }

        if ("world_toggle".equals(action))
        {
            return updatePhysicsWorldSettings(args);
        }

        if (action.startsWith("scene_"))
        {
            McpToolHelpers.ClientPhysicsBridge bridge = McpToolHelpers.getClientPhysicsBridge();

            if (bridge == null)
            {
                throw new IllegalStateException("Client physics scene control is not available in this runtime");
            }

            Project film = McpToolHelpers.resolveFilm(args);
            String sceneAction = "scene_step".equals(action) ? "step_to" : action.substring("scene_".length());

            return bridge.handlePhysicsScene(sceneAction, film, args);
        }

        String formAction = action.startsWith("form_") ? action.substring("form_".length()) : action;

        return handlePhysicsForm(formAction, args);
    }


    private static JsonObject getPhysicsWorldStatus()
    {
        JsonObject out = new JsonObject();
        out.addProperty("joltAvailable", JoltEngine.available());
        out.addProperty("enabled", BBSPhysicsSettings.enabled != null && BBSPhysicsSettings.enabled.get());
        out.addProperty("debug", BBSPhysicsSettings.debug != null && BBSPhysicsSettings.debug.get());
        out.addProperty("collisionPreview", BBSPhysicsSettings.collisionPreview != null && BBSPhysicsSettings.collisionPreview.get());
        out.addProperty("gravity", BBSPhysicsSettings.gravity != null ? BBSPhysicsSettings.gravity.get() : 9.81F);
        out.addProperty("speed", BBSPhysicsSettings.speed != null ? BBSPhysicsSettings.speed.get() : 1F);
        out.addProperty("collisionSteps", BBSPhysicsSettings.collisionSteps != null ? BBSPhysicsSettings.collisionSteps.get() : 1);
        out.addProperty("worldRadius", BBSPhysicsSettings.worldRadius != null ? BBSPhysicsSettings.worldRadius.get() : 32);
        out.addProperty("worldBelow", BBSPhysicsSettings.worldBelow != null ? BBSPhysicsSettings.worldBelow.get() : 32);
        out.addProperty("worldAbove", BBSPhysicsSettings.worldAbove != null ? BBSPhysicsSettings.worldAbove.get() : 24);

        return out;
    }


    private static JsonObject updatePhysicsWorldSettings(JsonObject args)
    {
        if (BbsAnimationMcpTools.hasArg(args, "enabled") && BBSPhysicsSettings.enabled != null)
        {
            BBSPhysicsSettings.enabled.set(args.get("enabled").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "debug") && BBSPhysicsSettings.debug != null)
        {
            BBSPhysicsSettings.debug.set(args.get("debug").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "collisionPreview") && BBSPhysicsSettings.collisionPreview != null)
        {
            BBSPhysicsSettings.collisionPreview.set(args.get("collisionPreview").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "gravity") && BBSPhysicsSettings.gravity != null)
        {
            BBSPhysicsSettings.gravity.set(args.get("gravity").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "speed") && BBSPhysicsSettings.speed != null)
        {
            BBSPhysicsSettings.speed.set(args.get("speed").getAsFloat());
        }

        if (BbsAnimationMcpTools.hasArg(args, "collisionSteps") && BBSPhysicsSettings.collisionSteps != null)
        {
            BBSPhysicsSettings.collisionSteps.set(args.get("collisionSteps").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "worldRadius") && BBSPhysicsSettings.worldRadius != null)
        {
            BBSPhysicsSettings.worldRadius.set(args.get("worldRadius").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "worldBelow") && BBSPhysicsSettings.worldBelow != null)
        {
            BBSPhysicsSettings.worldBelow.set(args.get("worldBelow").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "worldAbove") && BBSPhysicsSettings.worldAbove != null)
        {
            BBSPhysicsSettings.worldAbove.set(args.get("worldAbove").getAsInt());
        }

        Settings physicsSettings = BBSMod.getSettings() != null ? BBSMod.getSettings().modules.get("bbs_physics") : null;

        if (physicsSettings != null)
        {
            physicsSettings.saveLater();
        }

        return getPhysicsWorldStatus();
    }


    private static JsonObject handlePhysicsForm(String action, JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = optInt(args, "replayIndex", 0);
        String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        Form form = McpToolHelpers.resolveForm(replay.form.get(), formPath);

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
            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_authority".equals(action))
        {
            float auth = BbsAnimationMcpTools.requireFloat(args, "authority");
            PhysicsForms.setAuthority(form, auth);
            McpToolHelpers.saveFilm(filmId, film);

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
            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        if ("set_ragdoll".equals(action))
        {
            return handlePhysicsSetRagdoll(filmId, film, form, args);
        }

        if ("set_chain".equals(action))
        {
            return handlePhysicsSetChain(filmId, film, form, args);
        }

        if ("set_destruction".equals(action))
        {
            return handlePhysicsSetDestruction(filmId, film, form, args);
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

            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        throw new IllegalArgumentException("Unsupported bbs_physics action: " + action);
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

        if (form instanceof DestructionBoxForm dbf)
        {
            JsonObject db = new JsonObject();
            db.addProperty("preset", dbf.preset.get());
            db.addProperty("destruction", dbf.destruction.get());
            db.addProperty("physicsMode", dbf.physicsMode.get());
            db.addProperty("physExplosionEnabled", dbf.physExplosionEnabled.get());
            db.addProperty("physExplosionStrength", dbf.physExplosionStrength.get());
            db.addProperty("physExplosionRadius", dbf.physExplosionRadius.get());
            db.addProperty("fractureStyle", dbf.fractureStyle.get());
            db.addProperty("shatterFade", dbf.shatterFade.get());
            db.addProperty("shatterJitter", dbf.shatterJitter.get());
            db.addProperty("shatterParticles", dbf.shatterParticles.get());
            db.addProperty("shatterParticleCount", dbf.shatterParticleCount.get());
            db.addProperty("blockCount", dbf.blocks.getList().size());
            db.addProperty("affectPhysics", dbf.affectPhysics.get());
            db.addProperty("physicsForceScale", dbf.physicsForceScale.get());
            db.addProperty("debrisCollidePhysics", dbf.debrisCollidePhysics.get());
            db.addProperty("debrisPhysicsCap", dbf.debrisPhysicsCap.get());
            out.add("destructionBox", db);
        }

        if (form instanceof WindForm wf)
        {
            JsonObject vp = new JsonObject();

            vp.addProperty("affectPhysics", wf.affectPhysics.get());
            vp.addProperty("physicsForceScale", wf.physicsForceScale.get());
            out.add("vfxPhysics", vp);
        }
        else if (form instanceof BeamForm bf)
        {
            JsonObject vp = new JsonObject();

            vp.addProperty("affectPhysics", bf.affectPhysics.get());
            vp.addProperty("physicsForceScale", bf.physicsForceScale.get());
            out.add("vfxPhysics", vp);
        }
        else if (form instanceof DomeForm df)
        {
            JsonObject vp = new JsonObject();

            vp.addProperty("affectPhysics", df.affectPhysics.get());
            vp.addProperty("physicsForceScale", df.physicsForceScale.get());
            out.add("vfxPhysics", vp);
        }

        if (FormDestructionProperties.supportsFormDestruction(form))
        {
            FormDestructionProperties fd = form.vfxDestruction();
            JsonObject fdo = new JsonObject();

            fdo.addProperty("enabled", fd.enabled.get());
            fdo.addProperty("preset", fd.preset.get());
            fdo.addProperty("destruction", fd.destruction.get());
            fdo.addProperty("fractureStyle", fd.fractureStyle.get());
            fdo.addProperty("pieceCount", fd.pieceCount.get());
            fdo.addProperty("includeBodyParts", fd.includeBodyParts.get());
            fdo.addProperty("physicsMode", fd.physicsMode.get());
            fdo.addProperty("pointMode", fd.pointMode.get());
            fdo.addProperty("customInnerColor", fd.customInnerColor.get());
            fdo.addProperty("innerColor", String.format(Locale.ROOT, "#%06X", fd.innerColor.get().getRGBColor() & 0xFFFFFF));
            fdo.addProperty("physicsDestruction", FormDestructions.isEnabled(form));

            FormDestructionConfig cfg = FormDestructions.get(form);

            fdo.addProperty("subMode", cfg.subMode().id);
            fdo.addProperty("breakStrength", cfg.breakStrength());
            fdo.addProperty("shatterStrength", cfg.shatterStrength());
            fdo.addProperty("limbSubShatter", cfg.limbSubShatter());
            out.add("formDestruction", fdo);
        }

        return out;
    }


    private static void applyDestructionBoxArgs(DestructionBoxForm dbf, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "preset"))
        {
            JsonElement pe = args.get("preset");
            DestructionBoxForm.Preset[] presets = DestructionBoxForm.Preset.values();

            if (pe.isJsonPrimitive() && pe.getAsJsonPrimitive().isNumber())
            {
                int idx = Math.max(0, Math.min(presets.length - 1, pe.getAsInt()));
                dbf.applyPreset(presets[idx]);
            }
            else
            {
                String name = pe.getAsString().trim();

                for (DestructionBoxForm.Preset p : presets)
                {
                    if (p.name().equalsIgnoreCase(name) || p.label.equalsIgnoreCase(name))
                    {
                        dbf.applyPreset(p);
                        break;
                    }
                }
            }
        }

        if (McpToolHelpers.hasArg(args, "destruction"))
        {
            dbf.destruction.set(args.get("destruction").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "enabled"))
        {
            dbf.physicsMode.set(args.get("enabled").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "explosionEnabled"))
        {
            dbf.physExplosionEnabled.set(args.get("explosionEnabled").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "strength"))
        {
            dbf.physExplosionStrength.set(args.get("strength").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "radius"))
        {
            dbf.physExplosionRadius.set(args.get("radius").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "fractureStyle"))
        {
            dbf.fractureStyle.set(args.get("fractureStyle").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "shatterFade"))
        {
            dbf.shatterFade.set(args.get("shatterFade").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "shatterJitter"))
        {
            dbf.shatterJitter.set(args.get("shatterJitter").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "shatterParticles"))
        {
            dbf.shatterParticles.set(args.get("shatterParticles").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "shatterParticleCount"))
        {
            dbf.shatterParticleCount.set(args.get("shatterParticleCount").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "affectPhysics"))
        {
            dbf.affectPhysics.set(args.get("affectPhysics").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "physicsForceScale"))
        {
            dbf.physicsForceScale.set(args.get("physicsForceScale").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "debrisCollidePhysics"))
        {
            dbf.debrisCollidePhysics.set(args.get("debrisCollidePhysics").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "debrisPhysicsCap"))
        {
            dbf.debrisPhysicsCap.set(args.get("debrisPhysicsCap").getAsInt());
        }
    }


    private static void applyVfxPhysicsArgs(Form form, JsonObject args)
    {
        if (form instanceof WindForm wf)
        {
            if (McpToolHelpers.hasArg(args, "affectPhysics"))
            {
                wf.affectPhysics.set(args.get("affectPhysics").getAsBoolean());
            }

            if (McpToolHelpers.hasArg(args, "physicsForceScale"))
            {
                wf.physicsForceScale.set(args.get("physicsForceScale").getAsFloat());
            }
        }
        else if (form instanceof BeamForm bf)
        {
            if (McpToolHelpers.hasArg(args, "affectPhysics"))
            {
                bf.affectPhysics.set(args.get("affectPhysics").getAsBoolean());
            }

            if (McpToolHelpers.hasArg(args, "physicsForceScale"))
            {
                bf.physicsForceScale.set(args.get("physicsForceScale").getAsFloat());
            }
        }
        else if (form instanceof DomeForm df)
        {
            if (McpToolHelpers.hasArg(args, "affectPhysics"))
            {
                df.affectPhysics.set(args.get("affectPhysics").getAsBoolean());
            }

            if (McpToolHelpers.hasArg(args, "physicsForceScale"))
            {
                df.physicsForceScale.set(args.get("physicsForceScale").getAsFloat());
            }
        }
    }


    private static JsonObject handlePhysicsSetRagdoll(String filmId, Project film, Form form, JsonObject args)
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
        McpToolHelpers.saveFilm(filmId, film);

        return serializePhysicsForm(form);
    }


    private static JsonObject handlePhysicsSetChain(String filmId, Project film, Form form, JsonObject args)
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
        McpToolHelpers.saveFilm(filmId, film);

        return serializePhysicsForm(form);
    }


    private static JsonObject handlePhysicsSetDestruction(String filmId, Project film, Form form, JsonObject args)
    {
        if (form instanceof DestructionBoxForm dbf)
        {
            applyDestructionBoxArgs(dbf, args);
            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        if (form instanceof WindForm || form instanceof BeamForm || form instanceof DomeForm)
        {
            applyVfxPhysicsArgs(form, args);
            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        if (form instanceof StructureForm && McpToolHelpers.hasArg(args, "strength")
            && !McpToolHelpers.hasArg(args, "preset") && !McpToolHelpers.hasArg(args, "destruction"))
        {
            float strength = BbsAnimationMcpTools.requireFloat(args, "strength");

            StructureDestruction.setStrength(form, strength);
            McpToolHelpers.saveFilm(filmId, film);

            return serializePhysicsForm(form);
        }

        if (!FormDestructionProperties.supportsFormDestruction(form))
        {
            throw new IllegalArgumentException("set_destruction requires a geometry or VFX form");
        }

        applyFormDestructionArgs(form, args);
        McpToolHelpers.saveFilm(filmId, film);

        return serializePhysicsForm(form);
    }


    private static void applyFormDestructionArgs(Form form, JsonObject args)
    {
        applyVfxDestructionProps(form.vfxDestruction(), args);

        if (!(form instanceof StructureForm))
        {
            applyLiveDestructionConfig(form, args);
        }
    }


    private static void applyVfxDestructionProps(FormDestructionProperties fd, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "preset"))
        {
            JsonElement pe = args.get("preset");
            FormDestructionProperties.Preset[] presets = FormDestructionProperties.Preset.values();

            if (pe.isJsonPrimitive() && pe.getAsJsonPrimitive().isNumber())
            {
                int idx = Math.max(0, Math.min(presets.length - 1, pe.getAsInt()));

                fd.applyPreset(presets[idx]);
            }
            else
            {
                String name = pe.getAsString().trim();

                for (FormDestructionProperties.Preset p : presets)
                {
                    if (p.name().equalsIgnoreCase(name) || p.label.equalsIgnoreCase(name))
                    {
                        fd.applyPreset(p);
                        break;
                    }
                }
            }
        }

        if (McpToolHelpers.hasArg(args, "enabled"))
        {
            fd.enabled.set(args.get("enabled").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "destruction"))
        {
            fd.destruction.set(args.get("destruction").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "fractureStyle"))
        {
            fd.fractureStyle.set(args.get("fractureStyle").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "pieceCount"))
        {
            fd.pieceCount.set(args.get("pieceCount").getAsInt());
        }

        if (McpToolHelpers.hasArg(args, "includeBodyParts"))
        {
            fd.includeBodyParts.set(args.get("includeBodyParts").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "physicsMode"))
        {
            fd.physicsMode.set(args.get("physicsMode").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "pointMode"))
        {
            fd.pointMode.set(args.get("pointMode").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "customInnerColor"))
        {
            fd.customInnerColor.set(args.get("customInnerColor").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "innerColor"))
        {
            JsonElement elem = args.get("innerColor");
            int rgb;

            if (elem.isJsonPrimitive() && elem.getAsJsonPrimitive().isNumber())
            {
                rgb = elem.getAsInt() & 0xFFFFFF;
            }
            else
            {
                String hex = elem.getAsString().trim();

                if (hex.startsWith("#"))
                {
                    hex = hex.substring(1);
                }

                rgb = Integer.parseInt(hex, 16) & 0xFFFFFF;
            }

            fd.innerColor.set(Color.rgb(rgb));
        }

        if (McpToolHelpers.hasArg(args, "shatterFade"))
        {
            fd.shatterFade.set(args.get("shatterFade").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "shatterJitter"))
        {
            fd.shatterJitter.set(args.get("shatterJitter").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "shatterParticles"))
        {
            fd.shatterParticles.set(args.get("shatterParticles").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "shatterParticleCount"))
        {
            fd.shatterParticleCount.set(args.get("shatterParticleCount").getAsInt());
        }
    }


    private static void applyLiveDestructionConfig(Form form, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "physicsDestruction"))
        {
            boolean enable = args.get("physicsDestruction").getAsBoolean();

            PhysicsForms.setType(form, enable ? PhysicsType.DESTRUCTION : PhysicsType.NONE);
        }

        FormDestructionConfig cfg = FormDestructions.get(form);
        boolean changed = false;

        if (McpToolHelpers.hasArg(args, "subMode"))
        {
            cfg = cfg.withSubMode(FormDestructionConfig.SubMode.fromId(args.get("subMode").getAsString()));
            changed = true;
        }

        if (McpToolHelpers.hasArg(args, "breakStrength"))
        {
            cfg = cfg.withBreakStrength(args.get("breakStrength").getAsFloat());
            changed = true;
        }

        if (McpToolHelpers.hasArg(args, "shatterStrength"))
        {
            cfg = cfg.withShatterStrength(args.get("shatterStrength").getAsFloat());
            changed = true;
        }

        if (McpToolHelpers.hasArg(args, "fractureStyle"))
        {
            cfg = cfg.withFractureStyle(args.get("fractureStyle").getAsInt());
            changed = true;
        }

        if (McpToolHelpers.hasArg(args, "pieceCount"))
        {
            cfg = cfg.withPieceCount(args.get("pieceCount").getAsInt());
            changed = true;
        }

        if (McpToolHelpers.hasArg(args, "limbSubShatter"))
        {
            cfg = cfg.withLimbSubShatter(args.get("limbSubShatter").getAsBoolean());
            changed = true;
        }

        if (changed)
        {
            FormDestructions.set(form, cfg);
        }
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


    private static JsonObject handleSceneDispatch(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("assets".equals(action))
        {
            return McpDispatcher.runOnMain(() -> handleAssetsList(args));
        }

        if (action.startsWith("model_block_"))
        {
            String subAction = action.substring("model_block_".length());

            return McpDispatcher.runOnServer(() -> handleModelBlock(MinecraftServerTools.requireServer(), subAction, args));
        }

        if (action.startsWith("structure_"))
        {
            String subAction = action.substring("structure_".length());

            return handleStructureDispatch(subAction, args);
        }

        throw new IllegalArgumentException("Unsupported bbs_scene action: " + action);
    }


    private static JsonObject handleModelBlock(MinecraftServer server, String action, JsonObject args)
    {
        ServerWorld world = MinecraftServerTools.resolveWorld(server, args);

        if ("list".equals(action))
        {
            return listModelBlocks(server, world, args);
        }

        BlockPos pos = new BlockPos(
            MinecraftServerTools.requireInt(args, "x"),
            MinecraftServerTools.requireInt(args, "y"),
            MinecraftServerTools.requireInt(args, "z")
        );

        if ("remove".equals(action))
        {
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            JsonObject out = new JsonObject();
            out.addProperty("removed", true);

            return out;
        }

        if ("place".equals(action))
        {
            world.setBlockState(pos, BBSMod.MODEL_BLOCK.getDefaultState(), Block.NOTIFY_ALL);
        }

        BlockEntity be = world.getBlockEntity(pos);

        if (!(be instanceof ModelBlockEntity mb))
        {
            throw new IllegalArgumentException("No ModelBlockEntity at " + pos.toShortString());
        }

        if ("get".equals(action))
        {
            JsonObject out = serializeModelBlock(mb);
            out.addProperty("data", DataToString.toString(mb.getProperties().toData(), true));

            return out;
        }

        if ("place".equals(action) || "set".equals(action))
        {
            return updateModelBlock(world, pos, mb, args);
        }

        throw new IllegalArgumentException("Unsupported model_block action: " + action);
    }


    private static JsonObject listModelBlocks(MinecraftServer server, ServerWorld world, JsonObject args)
    {
        Vec3d center = MinecraftServerTools.resolveCenter(server, args);
        int radius = Math.min(128, Math.max(1, BbsAnimationMcpTools.optInt(args, "radius", 64)));
        int minCx = ((int) Math.floor(center.x) - radius) >> 4;
        int maxCx = ((int) Math.floor(center.x) + radius) >> 4;
        int minCz = ((int) Math.floor(center.z) - radius) >> 4;
        int maxCz = ((int) Math.floor(center.z) + radius) >> 4;
        double r2 = (double) radius * radius;
        JsonArray arr = new JsonArray();

        for (int cx = minCx; cx <= maxCx; cx++)
        {
            for (int cz = minCz; cz <= maxCz; cz++)
            {
                if (!world.isChunkLoaded(cx, cz))
                {
                    continue;
                }

                WorldChunk chunk = world.getChunk(cx, cz);

                for (BlockEntity be : chunk.getBlockEntities().values())
                {
                    if (be instanceof ModelBlockEntity mb && mb.getPos().getSquaredDistance(center.x, center.y, center.z) <= r2)
                    {
                        arr.add(serializeModelBlock(mb));
                    }
                }
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("modelBlocks", arr);

        return out;
    }


    private static JsonObject updateModelBlock(ServerWorld world, BlockPos pos, ModelBlockEntity mb, JsonObject args)
    {
        ModelProperties props = mb.getProperties();

        if (BbsAnimationMcpTools.hasArg(args, "formType"))
        {
            String raw = args.get("formType").getAsString();
            Link link = raw.contains(":") ? Link.create(raw) : Link.bbs(raw);
            Form form = BBSMod.getForms().create(link);

            if (form == null)
            {
                throw new IllegalArgumentException("Unknown formType: " + raw);
            }

            props.setForm(form);
        }
        else if (BbsAnimationMcpTools.hasArg(args, "formData"))
        {
            MapType map = DataToString.mapFromString(args.get("formData").getAsString());

            if (map != null)
            {
                props.setForm(FormUtils.fromData(map));
            }
        }

        if (args.has("properties") && args.get("properties").isJsonObject() && props.getForm() != null)
        {
            BbsAnimationMcpTools.applyPropertyMap(props.getForm(), args.getAsJsonObject("properties"));
        }

        if (args.has("transform") && args.get("transform").isJsonObject())
        {
            BbsAnimationMcpTools.applyTransform(props.getTransform(), args.getAsJsonObject("transform"), !BbsAnimationMcpTools.optionalBool(args, "radians", false));
        }

        if (BbsAnimationMcpTools.hasArg(args, "enabled"))
        {
            props.setEnabled(args.get("enabled").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "global"))
        {
            props.setGlobal(args.get("global").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "shadow"))
        {
            props.setShadow(args.get("shadow").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "lookAt"))
        {
            props.setLookAt(args.get("lookAt").getAsBoolean());
        }

        if (BbsAnimationMcpTools.hasArg(args, "lightLevel"))
        {
            props.getBody().setLightLevel(args.get("lightLevel").getAsInt());
        }

        if (BbsAnimationMcpTools.hasArg(args, "sound"))
        {
            props.getBody().setSound(ModelBlockSound.byId(args.get("sound").getAsString()));
        }

        ModelBlock.mirrorBlockState(world, pos);
        BlockState st = world.getBlockState(pos);
        world.updateListeners(pos, st, st, Block.NOTIFY_LISTENERS);
        world.markDirty(pos);

        return serializeModelBlock(mb);
    }


    private static JsonObject serializeModelBlock(ModelBlockEntity mb)
    {
        ModelProperties props = mb.getProperties();
        BlockPos pos = mb.getPos();
        JsonObject o = new JsonObject();
        o.addProperty("x", pos.getX());
        o.addProperty("y", pos.getY());
        o.addProperty("z", pos.getZ());
        o.addProperty("enabled", props.isEnabled());
        o.addProperty("global", props.isGlobal());
        o.addProperty("shadow", props.isShadow());
        o.addProperty("lookAt", props.isLookAt());
        o.addProperty("lightLevel", props.getBody().getLightLevel());
        o.addProperty("sound", props.getBody().getSound().asString());

        if (props.getForm() != null)
        {
            o.addProperty("formType", props.getForm().getFormId());

            if (props.getForm() instanceof ModelForm mf)
            {
                o.addProperty("model", mf.model.get());
            }
        }

        return o;
    }


    private static JsonObject handleStructureDispatch(String action, JsonObject args)
    {
        if ("list".equals(action))
        {
            return McpDispatcher.runOnMain(() ->
            {
                JsonArray arr = new JsonArray();

                for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(StructureSaver.ASSETS_FOLDER), true))
                {
                    if (link.path.endsWith(".nbt"))
                    {
                        arr.add(link.toString());
                    }
                }

                JsonObject out = new JsonObject();
                out.addProperty("count", arr.size());
                out.add("structures", arr);

                return out;
            });
        }

        return McpDispatcher.runOnServer(() ->
        {
            ServerWorld world = MinecraftServerTools.resolveWorld(MinecraftServerTools.requireServer(), args);
            BlockPos from = new BlockPos(
                MinecraftServerTools.requireInt(args, "x1"),
                MinecraftServerTools.requireInt(args, "y1"),
                MinecraftServerTools.requireInt(args, "z1")
            );
            BlockPos to = new BlockPos(
                MinecraftServerTools.requireInt(args, "x2"),
                MinecraftServerTools.requireInt(args, "y2"),
                MinecraftServerTools.requireInt(args, "z2")
            );

            if ("save".equals(action))
            {
                String name = MinecraftServerTools.requireString(args, "name");
                boolean ok = StructureSaver.save(world, name, from, to);
                JsonObject out = new JsonObject();
                out.addProperty("saved", ok);
                out.addProperty("assetId", "assets:" + StructureSaver.ASSETS_FOLDER + "/" + name + ".nbt");

                return out;
            }

            if ("clear".equals(action))
            {
                MinecraftWorldMcpTools.validateBoxVolume(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), MinecraftWorldMcpTools.MAX_BUILD_BLOCKS);
                int cleared = StructureSaver.clear(world, from, to);
                JsonObject out = new JsonObject();
                out.addProperty("cleared", cleared);

                return out;
            }

            throw new IllegalArgumentException("Unsupported structure action: " + action);
        });
    }


    private static JsonObject handleAssetsList(JsonObject args)
    {
        String type = MinecraftServerTools.requireString(args, "type").toLowerCase(Locale.ROOT);
        String query = BbsAnimationMcpTools.optionalString(args, "query");
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        int limit = args.has("limit") && !args.get("limit").isJsonNull() ? Math.max(1, Math.min(500, args.get("limit").getAsInt())) : 100;
        int offset = args.has("offset") && !args.get("offset").isJsonNull() ? Math.max(0, args.get("offset").getAsInt()) : 0;

        List<String> all = new ArrayList<>();
        List<String> supplied = McpToolHelpers.supplyClientAssets(type);

        if (supplied != null)
        {
            all.addAll(supplied);
        }
        else if ("textures".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("textures"), true))
            {
                String lp = link.path.toLowerCase(Locale.ROOT);

                if (lp.endsWith(".png") || lp.endsWith(".jpg") || lp.endsWith(".jpeg") || lp.endsWith(".gif") || lp.endsWith(".webp"))
                {
                    all.add(link.toString());
                }
            }
        }
        else if ("skins".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("models"), true))
            {
                if (link.path.toLowerCase(Locale.ROOT).endsWith(".png"))
                {
                    all.add(link.toString());
                }
            }
        }
        else if ("particles".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("particles"), true))
            {
                if (link.path.toLowerCase(Locale.ROOT).endsWith(".json"))
                {
                    all.add(link.toString());
                }
            }
        }
        else if ("audio".equals(type))
        {
            Set<String> seen = new LinkedHashSet<>();

            for (String folder : new String[] {"audio", "sounds"})
            {
                for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(folder), true))
                {
                    String lp = link.path.toLowerCase(Locale.ROOT);

                    if (AudioReader.isSupported(lp))
                    {
                        seen.add(link.toString());
                    }
                }
            }

            all.addAll(seen);
        }
        else if ("structures".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(StructureSaver.ASSETS_FOLDER), true))
            {
                if (link.path.toLowerCase(Locale.ROOT).endsWith(".nbt"))
                {
                    all.add(link.toString());
                }
            }
        }
        else if ("fonts".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("fonts"), true))
            {
                if (SystemFonts.isFont(link.path))
                {
                    all.add(link.toString());
                }
            }

            for (Link link : SystemFonts.getSystemFontLinks())
            {
                all.add(link.toString());
            }
        }
        else if ("models".equals(type))
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("models"), false))
            {
                all.add(link.toString());
            }
        }
        else
        {
            throw new IllegalArgumentException("Unsupported asset type: " + type);
        }

        List<String> filtered = new ArrayList<>();

        for (String item : all)
        {
            if (q.isEmpty() || item.toLowerCase(Locale.ROOT).contains(q))
            {
                filtered.add(item);
            }
        }

        JsonArray page = new JsonArray();
        int end = Math.min(filtered.size(), offset + limit);

        for (int i = offset; i < end; i++)
        {
            page.add(filtered.get(i));
        }

        JsonObject out = new JsonObject();
        out.addProperty("type", type);
        out.addProperty("total", filtered.size());
        out.addProperty("offset", offset);
        out.addProperty("count", page.size());
        out.add("assets", page);

        return out;
    }


    public static JsonObject handleVideoSettings(JsonObject args, String action)
    {
        if ("set".equals(action))
        {
            if (args.has("width") && !args.get("width").isJsonNull())
            {
                BBSSettings.videoWidth.set(args.get("width").getAsInt());
            }

            if (args.has("height") && !args.get("height").isJsonNull())
            {
                BBSSettings.videoHeight.set(args.get("height").getAsInt());
            }

            if (args.has("fps") && !args.get("fps").isJsonNull())
            {
                BBSSettings.videoFrameRate.set(args.get("fps").getAsInt());
            }

            if (args.has("codec") && !args.get("codec").isJsonNull())
            {
                BBSSettings.videoCodec.set(parseVideoCodec(args.get("codec")));
            }

            if (args.has("cqp") && !args.get("cqp").isJsonNull())
            {
                BBSSettings.videoCqp.set(args.get("cqp").getAsInt());
            }

            if (args.has("motionBlur") && !args.get("motionBlur").isJsonNull())
            {
                BBSSettings.videoMotionBlur.set(args.get("motionBlur").getAsInt());
            }

            if (args.has("heldFrames") && !args.get("heldFrames").isJsonNull())
            {
                BBSSettings.videoHeldFrames.set(args.get("heldFrames").getAsInt());
            }

            if (args.has("delay") && !args.get("delay").isJsonNull())
            {
                BBSSettings.videoDelay.set(args.get("delay").getAsFloat());
            }

            if (args.has("exportAudio") && !args.get("exportAudio").isJsonNull())
            {
                BBSSettings.videoExportAudio.set(args.get("exportAudio").getAsBoolean());
            }

            if (args.has("exportMinecraftSounds") && !args.get("exportMinecraftSounds").isJsonNull())
            {
                BBSSettings.videoExportMinecraftSounds.set(args.get("exportMinecraftSounds").getAsBoolean());
            }

            if (args.has("separateAudioTracks") && !args.get("separateAudioTracks").isJsonNull())
            {
                BBSSettings.separateAudioTracks.set(args.get("separateAudioTracks").getAsBoolean());
            }

            if (args.has("muteAudioWhileRender") && !args.get("muteAudioWhileRender").isJsonNull())
            {
                BBSSettings.videoMuteAudioWhileRender.set(args.get("muteAudioWhileRender").getAsBoolean());
            }

            if (args.has("exportPath") && !args.get("exportPath").isJsonNull())
            {
                BBSSettings.videoExportPath.set(args.get("exportPath").getAsString());
            }

            if (args.has("filenameFormat") && !args.get("filenameFormat").isJsonNull())
            {
                BBSSettings.videoExportFilenameFormat.set(args.get("filenameFormat").getAsString());
            }

            if (args.has("hardwareAcceleration") && !args.get("hardwareAcceleration").isJsonNull())
            {
                BBSSettings.hardwareAcceleration.set(args.get("hardwareAcceleration").getAsBoolean());
            }

            if (args.has("gpuVendor") && !args.get("gpuVendor").isJsonNull())
            {
                BBSSettings.gpuVendor.set(args.get("gpuVendor").getAsInt());
            }

            Settings bbs = BBSMod.getSettings() != null ? BBSMod.getSettings().modules.get("bbs") : null;

            if (bbs != null)
            {
                bbs.saveLater();
            }
        }
        else if (!"get".equals(action))
        {
            throw new IllegalArgumentException("Unsupported video_settings action: " + action);
        }

        JsonObject out = new JsonObject();
        out.addProperty("width", BBSSettings.videoWidth.get());
        out.addProperty("height", BBSSettings.videoHeight.get());
        out.addProperty("fps", BBSSettings.videoFrameRate.get());
        out.addProperty("codec", codecName(BBSSettings.videoCodec.get()));
        out.addProperty("codecIndex", BBSSettings.videoCodec.get());
        out.addProperty("cqp", BBSSettings.videoCqp.get());
        out.addProperty("motionBlur", BBSSettings.videoMotionBlur.get());
        out.addProperty("heldFrames", BBSSettings.videoHeldFrames.get());
        out.addProperty("delay", BBSSettings.videoDelay.get());
        out.addProperty("exportAudio", BBSSettings.videoExportAudio.get());
        out.addProperty("exportMinecraftSounds", BBSSettings.videoExportMinecraftSounds.get());
        out.addProperty("separateAudioTracks", BBSSettings.separateAudioTracks.get());
        out.addProperty("muteAudioWhileRender", BBSSettings.videoMuteAudioWhileRender.get());
        out.addProperty("exportPath", BBSSettings.videoExportPath.get());
        out.addProperty("filenameFormat", BBSSettings.videoExportFilenameFormat.get());
        out.addProperty("hardwareAcceleration", BBSSettings.hardwareAcceleration.get());
        out.addProperty("gpuVendor", BBSSettings.gpuVendor.get());

        return out;
    }


    private static int parseVideoCodec(JsonElement el)
    {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber())
        {
            return el.getAsInt();
        }

        String raw = el.getAsString().toLowerCase(Locale.ROOT);

        if ("h264".equals(raw) || "avc".equals(raw))
        {
            return 0;
        }

        if ("hevc".equals(raw) || "h265".equals(raw))
        {
            return 1;
        }

        if ("av1".equals(raw))
        {
            return 2;
        }

        if ("vp9".equals(raw))
        {
            return 3;
        }

        throw new IllegalArgumentException("Unknown video codec (h264, hevc, av1, vp9 or 0..3): " + raw);
    }


    private static String codecName(int idx)
    {
        return switch (idx)
        {
            case 1 -> "hevc";
            case 2 -> "av1";
            case 3 -> "vp9";
            default -> "h264";
        };
    }


    private static JsonObject lightSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "config_get | config_set | list_active | list_film | add | set | remove",
            "enabled", "boolean", "Enable/disable LezyLight globally (config_set)",
            "qualityPreset", "integer", "Preview quality preset index 0..3 (config_set)",
            "exportQualityPreset", "integer", "Export quality preset index 0..4 (config_set)",
            "actorPreset", "integer", "Actor dynamic light preset 0..3 (config_set)",
            "depth16", "boolean", "Use 16-bit shadow depth format (config_set)",
            "fastShadows", "integer", "Fast shadows mode 0=Off, 1=Auto, 2=On (config_set)",
            "id", "string", "Film ID (optional if a film is currently open)",
            "lightType", "string", "For add: point_light | spot_light | area_light | ambient_light",
            "replayIndex", "integer", "Target replay index (default 0 for set/remove; optional on add to attach as BodyPart)",
            "parentPath", "string", "Optional nested parent body-part path",
            "formPath", "string", "Optional nested light form path (set)",
            "partId", "string", "Optional BodyPart ID (remove)",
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
            "mode", "integer", "Ambient mode: 0=ZONE, 1=HEMISPHERE",
            "volume", "integer", "Ambient volume: 0=SPHERE, 1=BOX",
            "sizeX", "number", "Ambient volume size X",
            "sizeY", "number", "Ambient volume size Y",
            "sizeZ", "number", "Ambient volume size Z",
            "groups", "array", "Optional light group names array",
            "air", "object", "Volumetric struct {beam, haze, dust, prism, bounce}",
            "barn", "object", "Area barn doors {top, bottom, left, right, softness}",
            "style", "object", "Style struct {rim, sheen, outline}",
            "toon", "object", "Toon struct {enabled, softness, shadowTint, shadowLevel}",
            "properties", "object", "Additional raw LightForm properties"
        );
    }


    private static JsonObject physicsSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "form_get | form_set_body | form_set_authority | form_set_collision | form_set_ragdoll | form_set_chain | form_set_destruction | form_clear | world_status | world_toggle | scene_status | scene_invalidate | scene_rebuild | scene_step | scene_bake",
            "id", "string", "Film ID (optional if a film is currently open)",
            "replayIndex", "integer", "Replay index (default 0)",
            "formPath", "string", "Optional nested body-part form path",
            "enabled", "boolean", "Enable modifier or world physics",
            "debug", "boolean", "Toggle physics debug overlay (world_toggle)",
            "collisionPreview", "boolean", "Toggle collision authoring preview (world_toggle)",
            "passive", "boolean", "For form_set_body: passive collider flag",
            "mass", "number", "Mass",
            "friction", "number", "Friction",
            "restitution", "number", "Bounciness / restitution",
            "linearDamping", "number", "Linear damping",
            "angularDamping", "number", "Angular damping",
            "gravity", "number", "Gravity multiplier or world gravity",
            "speed", "number", "World physical simulation speed multiplier (world_toggle)",
            "collisionSteps", "integer", "Jolt collision solver steps 1..8 (world_toggle)",
            "worldRadius", "integer", "World collider radius (world_toggle)",
            "worldBelow", "integer", "World collider depth below (world_toggle)",
            "worldAbove", "integer", "World collider height above (world_toggle)",
            "authority", "number", "For form_set_authority: kinematic authority (0..1)",
            "slot", "string", "For form_set_collision: slot name (default empty = self)",
            "mode", "string", "For form_set_collision: NONE | AUTO | PIXELS | CUSTOM",
            "excluded", "array", "For form_set_ragdoll: excluded bone names",
            "bones", "array", "For form_set_chain: simulated bone names",
            "stiffness", "number", "For form_set_chain: stiffness",
            "damping", "number", "Damping",
            "muscles", "number", "For form_set_ragdoll: muscle strength",
            "muscleDamping", "number", "For form_set_ragdoll: muscle damping",
            "strength", "number", "For form_set_destruction: structure strength or DestructionBox explosion strength",
            "preset", "string", "For form_set_destruction (DestructionBoxForm): preset name/label or index (0..6)",
            "destruction", "number", "For form_set_destruction (DestructionBoxForm): scrub progress 0..1",
            "explosionEnabled", "boolean", "For form_set_destruction (DestructionBoxForm): toggle radial blast impulse",
            "radius", "number", "For form_set_destruction (DestructionBoxForm): explosion radius",
            "fractureStyle", "integer", "For form_set_destruction: DestructionBoxForm (0=Octant, 1=Voronoi, 2=Voxel, 3=Particles); generic forms (0=Voronoi, 1=Voxel, 2=Polygon, 3=Particles, 4=Limb)",
            "shatterFade", "boolean", "For form_set_destruction (DestructionBoxForm): fade/shrink pieces near destruction=1",
            "shatterJitter", "number", "For form_set_destruction (DestructionBoxForm): shard jitter 0..1",
            "shatterParticles", "boolean", "For form_set_destruction (DestructionBoxForm): extra dust burst toggle",
            "shatterParticleCount", "integer", "For form_set_destruction: dust burst count 1..32",
            "pieceCount", "integer", "For form_set_destruction (Issue #138): shard/piece count 4..512 (<=128 live physics)",
            "includeBodyParts", "boolean", "For form_set_destruction (Issue #138): capture attached BodyParts",
            "physicsMode", "boolean", "For form_set_destruction (Issue #138): Jolt bake mode vs parametric",
            "pointMode", "boolean", "For form_set_destruction (Issue #138): point wave mode",
            "customInnerColor", "boolean", "For form_set_destruction (Issue #138): use custom cut-face color",
            "innerColor", "string", "For form_set_destruction (Issue #138): custom cut-face hex color #RRGGBB (e.g. #B81D24 flesh red, #22CC44 alien green)",
            "physicsDestruction", "boolean", "For form_set_destruction (Issue #138): enable live ProjectScene PhysicsType.DESTRUCTION",
            "subMode", "string", "For form_set_destruction (Issue #138): intact_shatter | limb_dismember | ragdoll_shatter",
            "breakStrength", "number", "For form_set_destruction (Issue #138): impulse break threshold",
            "shatterStrength", "number", "For form_set_destruction (Issue #138): secondary shatter threshold",
            "limbSubShatter", "boolean", "For form_set_destruction (Issue #138): allow detached limbs to shatter",
            "affectPhysics", "boolean", "For form_set_destruction (Issue #117): VFX form affects BBS Physics rigs",
            "physicsForceScale", "number", "For form_set_destruction (Issue #117): VFX force multiplier 0..10",
            "debrisCollidePhysics", "boolean", "For form_set_destruction (Issue #117): DestructionBox/Explosion kinematic rubble colliders",
            "debrisPhysicsCap", "integer", "For form_set_destruction (Issue #117): max rubble colliders 8..128",
            "tick", "number", "Target tick for scene_step",
            "start", "number", "Bake start tick (scene_bake)",
            "end", "number", "Bake end tick (scene_bake)"
        );
    }


    private static JsonObject sceneSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "assets | model_block_list | model_block_get | model_block_place | model_block_set | model_block_remove | structure_list | structure_save | structure_clear",
            "type", "string", "For assets: textures | skins | particles | audio | structures | models | fonts",
            "query", "string", "Optional substring filter (assets)",
            "limit", "integer", "Max results per page 1..500 (assets, default 100)",
            "offset", "integer", "Pagination offset (assets, default 0)",
            "dimension", "string", "Optional dimension ID (model_block_* / structure_*)",
            "x", "integer", "Block X (or list search center X)",
            "y", "integer", "Block Y",
            "z", "integer", "Block Z",
            "radius", "integer", "Search radius 1..128 (model_block_list, default 64)",
            "formType", "string", "Registered form type for ModelBlock",
            "formData", "string", "Serialized Form SNBT/JSON for ModelBlock",
            "properties", "object", "Form property overrides for ModelBlock",
            "transform", "object", "{translate: [x,y,z], rotate: [x,y,z], scale: [x,y,z]}",
            "radians", "boolean", "Interpret transform rotate as radians",
            "enabled", "boolean", "ModelBlock enabled flag",
            "global", "boolean", "Render ModelBlock globally",
            "shadow", "boolean", "Cast shadow flag",
            "lookAt", "boolean", "Look-at camera flag",
            "lightLevel", "integer", "Emitted block light level 0..15",
            "sound", "string", "Block sound group ID",
            "name", "string", "Structure relative name under assets/structures/ (structure_save)",
            "x1", "integer", "Corner 1 X (structure_save / structure_clear)",
            "y1", "integer", "Corner 1 Y (structure_save / structure_clear)",
            "z1", "integer", "Corner 1 Z (structure_save / structure_clear)",
            "x2", "integer", "Corner 2 X (structure_save / structure_clear)",
            "y2", "integer", "Corner 2 Y (structure_save / structure_clear)",
            "z2", "integer", "Corner 2 Z (structure_save / structure_clear)"
        );
    }


    @FunctionalInterface
    public interface ClientAssetSupplier
    {
        List<String> listAssets(String type);
    }
}
