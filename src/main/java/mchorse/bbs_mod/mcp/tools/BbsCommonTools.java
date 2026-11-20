package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Collection;
import java.util.Set;

/**
 * Common BBS MCP tools for films, replays, settings, and physics/LezyLight config.
 */
public class BbsCommonTools
{
    private static final Set<String> PROTECTED_MCP_PATHS = Set.of(
        "mcp",
        "mcp.token",
        "mcp.read_only",
        "mcp.enabled",
        "mcp.dedicated_server_enabled"
    );


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_list",
            "List all saved BBS film IDs.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(listFilms().toString())
        ));

        registry.register(new McpTool(
            "bbs_film_get",
            "Load a BBS film by ID and return its serialized data.",
            false,
            filmIdSchema(),
            (args) -> McpProtocol.textResult(getFilm(requireString(args, "id")).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_create",
            "Create a new empty BBS film with the given ID.",
            true,
            filmIdSchema(),
            (args) -> McpProtocol.textResult(createFilm(requireString(args, "id")).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_save",
            "Save a BBS film from serialized BBS data string (SNBT/JSON MapType).",
            true,
            filmSaveSchema(),
            (args) -> McpProtocol.textResult(saveFilm(requireString(args, "id"), requireString(args, "data")).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_list",
            "List replays in a BBS film.",
            false,
            filmIdSchema(),
            (args) -> McpProtocol.textResult(listReplays(requireString(args, "id")).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_add_keyframe",
            "Insert a keyframe value into a replay channel at a given tick and save the film.",
            true,
            addKeyframeSchema(),
            (args) -> McpProtocol.textResult(addReplayKeyframe(args).toString())
        ));

        registry.register(new McpTool(
            "bbs_settings_get",
            "Read a BBSSettings value by dot-separated path (or list top-level categories if path omitted). Redacts mcp.token.",
            false,
            settingsGetSchema(),
            (args) -> McpProtocol.textResult(getSettings(args).toString())
        ));

        registry.register(new McpTool(
            "bbs_settings_set",
            "Update a BBSSettings value by dot-separated path (rejects mcp.* security fields).",
            true,
            settingsSetSchema(),
            (args) -> McpProtocol.textResult(setSettings(args).toString())
        ));

        registry.register(new McpTool(
            "bbs_lezylight_list",
            "Inspect global LezyLight status and quality settings.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(getLezyLightStatus().toString())
        ));

        registry.register(new McpTool(
            "bbs_lezylight_set",
            "Update global LezyLight settings (enabled, quality_preset, fast_shadows, depth16).",
            true,
            lezyLightSetSchema(),
            (args) -> McpProtocol.textResult(setLezyLightSettings(args).toString())
        ));

        registry.register(new McpTool(
            "bbs_physics_action",
            "Inspect physics settings or perform a physics scene action.",
            true,
            physicsActionSchema(),
            (args) -> McpProtocol.textResult(handlePhysicsAction(args).toString())
        ));
    }


    private static JsonObject listFilms()
    {
        FilmManager films = BBSMod.getFilms();
        Collection<String> keys = films.getKeys();
        JsonArray arr = new JsonArray();

        for (String key : keys)
        {
            arr.add(key);
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("films", arr);

        return out;
    }


    private static JsonObject getFilm(String id)
    {
        Film film = BBSMod.getFilms().load(id);

        if (film == null)
        {
            throw new IllegalArgumentException("Film not found: " + id);
        }

        MapType data = film.toData().asMap();
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("replays", film.replays.getList().size());
        out.addProperty("clips", film.camera.getAll().size());
        out.addProperty("data", DataToString.toString(data, true));

        return out;
    }


    private static JsonObject createFilm(String id)
    {
        Film film = new Film();
        film.setId(id);
        boolean saved = BBSMod.getFilms().save(id, film.toData().asMap());

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject saveFilm(String id, String rawData)
    {
        MapType map = DataToString.mapFromString(rawData);

        if (map == null)
        {
            throw new IllegalArgumentException("Invalid BBS MapType data");
        }

        boolean saved = BBSMod.getFilms().save(id, map);

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listReplays(String filmId)
    {
        Film film = BBSMod.getFilms().load(filmId);

        if (film == null)
        {
            throw new IllegalArgumentException("Film not found: " + filmId);
        }

        JsonArray arr = new JsonArray();
        int i = 0;

        for (Replay replay : film.replays.getList())
        {
            JsonObject ro = new JsonObject();
            ro.addProperty("index", i++);
            ro.addProperty("label", replay.label.get());
            ro.addProperty("enabled", replay.enabled.get());
            ro.addProperty("formId", replay.form.get() != null ? replay.form.get().getFormId() : "");
            arr.add(ro);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.add("replays", arr);

        return out;
    }


    private static JsonObject addReplayKeyframe(JsonObject args)
    {
        String filmId = requireString(args, "id");
        int replayIndex = requireInt(args, "replayIndex");
        String channelName = requireString(args, "channel");
        float tick = requireFloat(args, "tick");
        double value = requireDouble(args, "value");

        Film film = BBSMod.getFilms().load(filmId);

        if (film == null)
        {
            throw new IllegalArgumentException("Film not found: " + filmId);
        }

        if (replayIndex < 0 || replayIndex >= film.replays.getList().size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Replay replay = film.replays.getList().get(replayIndex);
        BaseValue rawChannel = replay.keyframes.get(channelName);

        if (!(rawChannel instanceof KeyframeChannel channel))
        {
            throw new IllegalArgumentException("Unknown replay keyframe channel: " + channelName);
        }

        int index = channel.insert(tick, value);
        boolean saved = BBSMod.getFilms().save(filmId, film.toData().asMap());

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("channel", channelName);
        out.addProperty("keyframeIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject getSettings(JsonObject args)
    {
        Settings bbs = BBSMod.getSettings().modules.get("bbs");

        if (bbs == null)
        {
            throw new IllegalStateException("BBS settings not initialized");
        }

        String path = args.has("path") ? args.get("path").getAsString() : "";
        JsonObject out = new JsonObject();

        if (path.isEmpty())
        {
            JsonArray cats = new JsonArray();

            for (String cat : bbs.categories.keySet())
            {
                cats.add(cat);
            }

            out.add("categories", cats);

            return out;
        }

        if ("mcp.token".equals(path))
        {
            out.addProperty("path", path);
            out.addProperty("value", "[REDACTED]");

            return out;
        }

        BaseValue val = resolveSetting(bbs, path);

        if (val == null)
        {
            throw new IllegalArgumentException("Unknown setting path: " + path);
        }

        out.addProperty("path", path);
        BaseType data = val.toData();
        out.addProperty("value", data != null ? DataToString.toString(data, false) : "null");

        return out;
    }


    private static JsonObject setSettings(JsonObject args)
    {
        String path = requireString(args, "path");

        if (PROTECTED_MCP_PATHS.contains(path) || path.startsWith("mcp."))
        {
            throw new IllegalArgumentException("Cannot mutate protected MCP security setting: " + path);
        }

        Settings bbs = BBSMod.getSettings().modules.get("bbs");

        if (bbs == null)
        {
            throw new IllegalStateException("BBS settings not initialized");
        }

        BaseValue val = resolveSetting(bbs, path);

        if (val == null)
        {
            throw new IllegalArgumentException("Unknown setting path: " + path);
        }

        if (val instanceof ValueBoolean vb)
        {
            vb.set(args.get("value").getAsBoolean());
        }
        else if (val instanceof ValueInt vi)
        {
            vi.set(args.get("value").getAsInt());
        }
        else if (val instanceof ValueFloat vf)
        {
            vf.set(args.get("value").getAsFloat());
        }
        else if (val instanceof ValueDouble vd)
        {
            vd.set(args.get("value").getAsDouble());
        }
        else if (val instanceof ValueString vs)
        {
            vs.set(args.get("value").getAsString());
        }
        else if (val instanceof BaseValueBasic)
        {
            BaseType parsed = DataToString.fromString(args.get("value").getAsString());
            val.fromData(parsed);
        }
        else
        {
            throw new IllegalArgumentException("Unsupported setting type at path: " + path);
        }

        bbs.saveLater();

        JsonObject out = new JsonObject();
        out.addProperty("path", path);
        out.addProperty("updated", true);

        return out;
    }


    private static JsonObject getLezyLightStatus()
    {
        JsonObject out = new JsonObject();
        out.addProperty("enabled", LezyLightAPI.isEnabled());
        out.addProperty("qualityPreset", LezyLightAPI.qualityPreset());

        if (mchorse.bbs_mod.BBSSettings.lezyLightFastShadows != null)
        {
            out.addProperty("fastShadows", mchorse.bbs_mod.BBSSettings.lezyLightFastShadows.get());
        }

        if (mchorse.bbs_mod.BBSSettings.lezyLightDepth16 != null)
        {
            out.addProperty("depth16", mchorse.bbs_mod.BBSSettings.lezyLightDepth16.get());
        }

        return out;
    }


    private static JsonObject setLezyLightSettings(JsonObject args)
    {
        if (args.has("enabled") && mchorse.bbs_mod.BBSSettings.lezyLightEnabled != null)
        {
            mchorse.bbs_mod.BBSSettings.lezyLightEnabled.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("quality_preset") && mchorse.bbs_mod.BBSSettings.lezyLightQualityPreset != null)
        {
            mchorse.bbs_mod.BBSSettings.lezyLightQualityPreset.set(args.get("quality_preset").getAsInt());
        }

        if (args.has("fast_shadows") && mchorse.bbs_mod.BBSSettings.lezyLightFastShadows != null)
        {
            mchorse.bbs_mod.BBSSettings.lezyLightFastShadows.set(args.get("fast_shadows").getAsInt());
        }

        if (args.has("depth16") && mchorse.bbs_mod.BBSSettings.lezyLightDepth16 != null)
        {
            mchorse.bbs_mod.BBSSettings.lezyLightDepth16.set(args.get("depth16").getAsBoolean());
        }

        return getLezyLightStatus();
    }


    private static JsonObject handlePhysicsAction(JsonObject args)
    {
        String action = args.has("action") ? args.get("action").getAsString() : "status";
        JsonObject out = new JsonObject();
        out.addProperty("action", action);

        if ("status".equals(action))
        {
            out.addProperty("enabled", BBSPhysicsSettings.enabled.get());
            out.addProperty("gravity", BBSPhysicsSettings.gravity.get());
            out.addProperty("collisionSteps", BBSPhysicsSettings.collisionSteps.get());

            return out;
        }

        if ("toggle".equals(action))
        {
            boolean next = args.has("enabled") ? args.get("enabled").getAsBoolean() : !BBSPhysicsSettings.enabled.get();
            BBSPhysicsSettings.enabled.set(next);
            out.addProperty("enabled", next);

            return out;
        }

        throw new IllegalArgumentException("Unknown physics action: " + action);
    }


    private static BaseValue resolveSetting(Settings bbs, String path)
    {
        int dot = path.indexOf('.');

        if (dot <= 0)
        {
            return bbs.categories.get(path);
        }

        String category = path.substring(0, dot);
        String rest = path.substring(dot + 1);
        ValueGroup group = bbs.categories.get(category);

        if (group == null)
        {
            return null;
        }

        return group.getRecursively(new DataPath(rest));
    }


    private static String requireString(JsonObject args, String key)
    {
        if (!args.has(key) || !args.get(key).isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required parameter: " + key);
        }

        return args.get(key).getAsString();
    }


    private static int requireInt(JsonObject args, String key)
    {
        if (!args.has(key) || !args.get(key).isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required integer parameter: " + key);
        }

        return args.get(key).getAsInt();
    }


    private static float requireFloat(JsonObject args, String key)
    {
        if (!args.has(key) || !args.get(key).isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required number parameter: " + key);
        }

        return args.get(key).getAsFloat();
    }


    private static double requireDouble(JsonObject args, String key)
    {
        if (!args.has(key) || !args.get(key).isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required number parameter: " + key);
        }

        return args.get(key).getAsDouble();
    }


    private static JsonObject filmIdSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "id", "string", "Film ID");
        MinecraftServerTools.setRequired(schema, "id");

        return schema;
    }


    private static JsonObject filmSaveSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "data", "string", "Serialized BBS MapType string");
        MinecraftServerTools.setRequired(schema, "id", "data");

        return schema;
    }


    private static JsonObject addKeyframeSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "channel", "string", "Keyframe channel name (e.g. x, y, z, yaw, pitch)");
        MinecraftServerTools.addProp(props, "tick", "number", "Tick");
        MinecraftServerTools.addProp(props, "value", "number", "Keyframe value");
        MinecraftServerTools.setRequired(schema, "id", "replayIndex", "channel", "tick", "value");

        return schema;
    }


    private static JsonObject settingsGetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "path", "string", "Dot-separated setting path");

        return schema;
    }


    private static JsonObject settingsSetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "path", "string", "Dot-separated setting path");
        MinecraftServerTools.addProp(props, "value", "string", "New value");
        MinecraftServerTools.setRequired(schema, "path", "value");

        return schema;
    }


    private static JsonObject lezyLightSetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "enabled", "boolean", "Enable LezyLight");
        MinecraftServerTools.addProp(props, "quality_preset", "integer", "Quality preset (0-3)");
        MinecraftServerTools.addProp(props, "fast_shadows", "integer", "Fast shadows (0-2)");
        MinecraftServerTools.addProp(props, "depth16", "boolean", "16-bit shadow depth");

        return schema;
    }


    private static JsonObject physicsActionSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "action", "string", "Action: status | toggle");
        MinecraftServerTools.addProp(props, "enabled", "boolean", "For toggle action");

        return schema;
    }
}
