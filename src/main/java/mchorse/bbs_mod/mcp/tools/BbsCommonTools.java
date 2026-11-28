package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpGuide;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsManager;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Collection;

/**
 * Common BBS MCP tools for films, replays, settings, and physics/LezyLight config.
 */
public class BbsCommonTools
{
    private static volatile FilmBridge filmBridge;


    public static void setFilmBridge(FilmBridge bridge)
    {
        filmBridge = bridge;
    }


    public static Film loadFilmOrThrow(String id)
    {
        if (filmBridge != null)
        {
            Film open = filmBridge.getOpenFilm(id);

            if (open != null)
            {
                return open;
            }
        }

        Film film = BBSMod.getFilms().load(id);

        if (film == null)
        {
            throw new IllegalArgumentException("Film not found: " + id);
        }

        return film;
    }


    public static boolean saveFilmToDiskAndBridge(String id, Film film)
    {
        boolean saved = BBSMod.getFilms().save(id, film.toData().asMap());

        if (filmBridge != null)
        {
            filmBridge.onFilmMutated(id, film);
        }

        return saved;
    }


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_list",
            "List all saved BBS film IDs.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(BbsCommonTools::listFilms).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_get",
            "Load a BBS film by ID and return its serialized data.",
            false,
            filmIdSchema(),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> getFilm(id)).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_film_create",
            "Create a new empty BBS film with the given ID.",
            true,
            filmIdSchema(),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> createFilm(id)).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_film_save",
            "Save a BBS film from serialized BBS data string (SNBT/JSON MapType).",
            true,
            filmSaveSchema(),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");
                String data = MinecraftServerTools.requireString(args, "data");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> saveFilm(id, data)).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_replay_list",
            "List replays in a BBS film.",
            false,
            filmIdSchema(),
            (args) ->
            {
                String id = MinecraftServerTools.requireString(args, "id");

                return McpProtocol.textResult(McpDispatcher.runOnMain(() -> listReplays(id)).toString());
            }
        ));

        registry.register(new McpTool(
            "bbs_replay_add_keyframe",
            "Insert a keyframe value into a replay channel at a given tick and save the film.",
            true,
            addKeyframeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> addReplayKeyframe(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_settings_get",
            "Read a settings value by dot-separated path (supports modules like 'bbs', 'bbs_physics', 'keybinds', 'clips_panel'; lists categories/modules if path omitted). Redacts mcp.token.",
            false,
            settingsGetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> getSettings(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_settings_set",
            "Update a settings value by dot-separated path across SettingsManager modules (rejects bbs mcp.* security fields).",
            true,
            settingsSetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> setSettings(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_lezylight_list",
            "Inspect global LezyLight status and quality settings.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(BbsCommonTools::getLezyLightStatus).toString())
        ));

        registry.register(new McpTool(
            "bbs_lezylight_set",
            "Update global LezyLight settings (enabled, quality_preset, fast_shadows, depth16).",
            true,
            lezyLightSetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> setLezyLightSettings(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_physics_action",
            "Inspect physics settings or perform a physics scene action.",
            true,
            physicsActionSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handlePhysicsAction(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_guide",
            "Read the bundled BBS Orbit MCP filmmaking workflow, traps, and domain tool references (topics: overview, film-camera-export, actors-animation-pov, world-lights-physics, ai-player-workspace-vision).",
            false,
            guideSchema(),
            (args) ->
            {
                String topic = args.has("topic") && !args.get("topic").isJsonNull() ? args.get("topic").getAsString() : "overview";

                return McpProtocol.textResult(McpGuide.readTopic(topic));
            }
        ));

        BbsFilmExtraTools.register(registry);
        BbsAnimationMcpTools.register(registry);
        BbsCameraVfxMcpTools.register(registry);
        BbsSceneMcpTools.register(registry);
    }


    private static JsonObject guideSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "topic", "string", "Guide topic: overview (default), film-camera-export, actors-animation-pov, world-lights-physics, or ai-player-workspace-vision (short aliases like film, actors, world, ai also accepted)");

        return schema;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int insertKeyframeValue(KeyframeChannel channel, float tick, JsonElement valueEl)
    {
        if (valueEl == null || valueEl.isJsonNull() || !valueEl.isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing or invalid keyframe value");
        }

        IKeyframeFactory factory = channel.getFactory();

        if (factory == KeyframeFactories.DOUBLE)
        {
            return channel.insert(tick, valueEl.getAsDouble());
        }

        if (factory == KeyframeFactories.FLOAT)
        {
            return channel.insert(tick, valueEl.getAsFloat());
        }

        if (factory == KeyframeFactories.INTEGER)
        {
            return channel.insert(tick, valueEl.getAsInt());
        }

        if (factory == KeyframeFactories.LONG)
        {
            return channel.insert(tick, valueEl.getAsLong());
        }

        if (factory == KeyframeFactories.BOOLEAN)
        {
            return channel.insert(tick, valueEl.getAsBoolean());
        }

        if (factory == KeyframeFactories.STRING)
        {
            return channel.insert(tick, valueEl.getAsString());
        }

        throw new IllegalArgumentException("Unsupported keyframe channel type: " + channel.getId());
    }


    public static boolean isProtectedMcpPath(String rawPath)
    {
        String normalized = normalizePath(rawPath);

        return "mcp".equals(normalized)
            || "mcp.token".equals(normalized)
            || "mcp.read_only".equals(normalized)
            || "mcp.enabled".equals(normalized)
            || "mcp.dedicated_server_enabled".equals(normalized)
            || normalized.startsWith("mcp.");
    }


    private static String normalizePath(String rawPath)
    {
        if (rawPath == null)
        {
            return "";
        }

        String p = rawPath.trim().replace('/', '.');

        while (p.endsWith("."))
        {
            p = p.substring(0, p.length() - 1);
        }

        while (p.startsWith("."))
        {
            p = p.substring(1);
        }

        return p;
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
        Film film = loadFilmOrThrow(id);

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

        if (saved && filmBridge != null)
        {
            Film reloaded = BBSMod.getFilms().load(id);

            if (reloaded != null)
            {
                filmBridge.onFilmMutated(id, reloaded);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listReplays(String filmId)
    {
        Film film = loadFilmOrThrow(filmId);

        JsonArray arr = new JsonArray();
        int i = 0;

        for (Replay replay : film.replays.getList())
        {
            JsonObject ro = new JsonObject();
            ro.addProperty("index", i++);
            ro.addProperty("label", replay.label.get());
            ro.addProperty("nameTag", replay.nameTag.get());
            ro.addProperty("enabled", replay.enabled.get());
            ro.addProperty("actor", replay.actor.get());
            ro.addProperty("fp", replay.fp.get());
            ro.addProperty("povHandPhysics", replay.povHandPhysics.get());
            ro.addProperty("povEnabled", replay.povEnabled.get());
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
        String filmId = MinecraftServerTools.requireString(args, "id");
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String channelName = MinecraftServerTools.requireString(args, "channel");
        float tick = MinecraftServerTools.requireFloat(args, "tick");

        Film film = loadFilmOrThrow(filmId);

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

        int index = insertKeyframeValue(channel, tick, args.get("value"));

        if (args.has("interp") && !args.get("interp").isJsonNull())
        {
            ((Keyframe<?>) channel.get(index)).getInterpolation().setInterp(BbsFilmExtraTools.parseInterp(args.get("interp").getAsString()));
        }

        boolean saved = saveFilmToDiskAndBridge(filmId, film);

        JsonObject out = new JsonObject();
        out.addProperty("id", filmId);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("channel", channelName);
        out.addProperty("keyframeIndex", index);
        out.addProperty("saved", saved);

        return out;
    }


    public static JsonObject getSettings(JsonObject args)
    {
        return getSettings(BBSMod.getSettings(), args);
    }


    public static JsonObject getSettings(SettingsManager manager, JsonObject args)
    {
        String rawPath = args.has("path") && !args.get("path").isJsonNull() ? args.get("path").getAsString() : "";
        SettingsTarget target = resolveSettingsTarget(manager, args, rawPath);
        JsonObject out = new JsonObject();

        if (target.path.isEmpty())
        {
            JsonArray cats = new JsonArray();

            for (String cat : target.settings.categories.keySet())
            {
                cats.add(cat);
            }

            out.addProperty("module", target.moduleId);
            out.add("categories", cats);

            if ("bbs".equals(target.moduleId) && (!args.has("module") || args.get("module").isJsonNull()))
            {
                JsonArray modules = new JsonArray();

                for (String mod : manager.modules.keySet())
                {
                    modules.add(mod);
                }

                out.add("modules", modules);
            }

            return out;
        }

        BaseValue val = resolveSetting(target.settings, target.path);

        if (val == null)
        {
            throw new IllegalArgumentException("Unknown setting path: " + target.path);
        }

        out.addProperty("module", target.moduleId);
        out.addProperty("path", target.path);

        if ("bbs".equals(target.moduleId) && val == BBSSettings.mcpToken)
        {
            out.addProperty("value", "[REDACTED]");

            return out;
        }

        BaseType data = val.toData();

        if ("bbs".equals(target.moduleId) && val == target.settings.categories.get("mcp") && data != null && data.isMap())
        {
            MapType map = data.asMap();

            if (map.has("token"))
            {
                map.putString("token", "[REDACTED]");
            }

            out.addProperty("value", DataToString.toString(map, false));

            return out;
        }

        out.addProperty("value", data != null ? DataToString.toString(data, false) : "null");

        return out;
    }


    public static JsonObject setSettings(JsonObject args)
    {
        return setSettings(BBSMod.getSettings(), args);
    }


    public static JsonObject setSettings(SettingsManager manager, JsonObject args)
    {
        SettingsTarget target = resolveSettingsTarget(manager, args, MinecraftServerTools.requireString(args, "path"));

        if (target.path.isEmpty())
        {
            throw new IllegalArgumentException("Missing setting path within module: " + target.moduleId);
        }

        if ("bbs".equals(target.moduleId) && isProtectedMcpPath(target.path))
        {
            throw new IllegalArgumentException("Cannot mutate protected MCP security setting: " + target.path);
        }

        if (!args.has("value") || args.get("value").isJsonNull())
        {
            throw new IllegalArgumentException("Missing required parameter: value");
        }

        BaseValue val = resolveSetting(target.settings, target.path);

        if (val == null)
        {
            throw new IllegalArgumentException("Unknown setting path: " + target.path);
        }

        JsonElement valueEl = args.get("value");

        if (val instanceof ValueBoolean vb)
        {
            vb.set(valueEl.getAsBoolean());
        }
        else if (val instanceof ValueInt vi)
        {
            vi.set(valueEl.getAsInt());
        }
        else if (val instanceof ValueFloat vf)
        {
            vf.set(valueEl.getAsFloat());
        }
        else if (val instanceof ValueDouble vd)
        {
            vd.set(valueEl.getAsDouble());
        }
        else if (val instanceof ValueString vs)
        {
            vs.set(valueEl.getAsString());
        }
        else if (val instanceof BaseValueBasic)
        {
            BaseType parsed = DataToString.fromString(valueEl.getAsString());

            if (parsed == null)
            {
                throw new IllegalArgumentException("Invalid value syntax for setting: " + target.path);
            }

            val.fromData(parsed);
        }
        else
        {
            throw new IllegalArgumentException("Unsupported setting type at path: " + target.path);
        }

        target.settings.saveLater();

        JsonObject out = new JsonObject();
        out.addProperty("module", target.moduleId);
        out.addProperty("path", target.path);
        out.addProperty("updated", true);

        return out;
    }


    private static SettingsTarget resolveSettingsTarget(SettingsManager manager, JsonObject args, String rawPath)
    {
        String path = normalizePath(rawPath);
        String moduleId = args.has("module") && !args.get("module").isJsonNull() ? normalizePath(args.get("module").getAsString()) : "";

        if (moduleId.isEmpty())
        {
            moduleId = "bbs";

            if (!path.isEmpty())
            {
                int dot = path.indexOf('.');
                String head = dot > 0 ? path.substring(0, dot) : path;
                Settings bbs = manager.modules.get("bbs");

                if (manager.modules.containsKey(head) && (bbs == null || !bbs.categories.containsKey(head)))
                {
                    moduleId = head;
                    path = dot > 0 ? path.substring(dot + 1) : "";
                }
            }
        }

        Settings settings = manager.modules.get(moduleId);

        if (settings == null)
        {
            throw new IllegalArgumentException("bbs".equals(moduleId) ? "BBS settings not initialized" : "Unknown settings module: " + moduleId);
        }

        return new SettingsTarget(moduleId, settings, path);
    }


    private static JsonObject getLezyLightStatus()
    {
        JsonObject out = new JsonObject();
        out.addProperty("enabled", LezyLightAPI.isEnabled());
        out.addProperty("qualityPreset", LezyLightAPI.qualityPreset());

        if (BBSSettings.lezyLightFastShadows != null)
        {
            out.addProperty("fastShadows", BBSSettings.lezyLightFastShadows.get());
        }

        if (BBSSettings.lezyLightDepth16 != null)
        {
            out.addProperty("depth16", BBSSettings.lezyLightDepth16.get());
        }

        return out;
    }


    private static JsonObject setLezyLightSettings(JsonObject args)
    {
        if (args.has("enabled") && !args.get("enabled").isJsonNull() && BBSSettings.lezyLightEnabled != null)
        {
            BBSSettings.lezyLightEnabled.set(args.get("enabled").getAsBoolean());
        }

        if (args.has("quality_preset") && !args.get("quality_preset").isJsonNull() && BBSSettings.lezyLightQualityPreset != null)
        {
            BBSSettings.lezyLightQualityPreset.set(args.get("quality_preset").getAsInt());
        }

        if (args.has("fast_shadows") && !args.get("fast_shadows").isJsonNull() && BBSSettings.lezyLightFastShadows != null)
        {
            BBSSettings.lezyLightFastShadows.set(args.get("fast_shadows").getAsInt());
        }

        if (args.has("depth16") && !args.get("depth16").isJsonNull() && BBSSettings.lezyLightDepth16 != null)
        {
            BBSSettings.lezyLightDepth16.set(args.get("depth16").getAsBoolean());
        }

        return getLezyLightStatus();
    }


    private static JsonObject handlePhysicsAction(JsonObject args)
    {
        String action = args.has("action") && !args.get("action").isJsonNull() ? args.get("action").getAsString() : "status";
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
            boolean next = args.has("enabled") && !args.get("enabled").isJsonNull()
                ? args.get("enabled").getAsBoolean()
                : !BBSPhysicsSettings.enabled.get();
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

        return group.findRecursively(new DataPath(rest.replace('.', '/')));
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
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "module", "string", "Optional settings module ID (default 'bbs', e.g. 'clips_panel', 'bbs_physics', 'keybinds')");
        MinecraftServerTools.addProp(props, "path", "string", "Dot-separated setting path (or '<module>.<path>')");

        return schema;
    }


    private static JsonObject settingsSetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "module", "string", "Optional settings module ID (default 'bbs', e.g. 'clips_panel', 'bbs_physics', 'keybinds')");
        MinecraftServerTools.addProp(props, "path", "string", "Dot-separated setting path (or '<module>.<path>')");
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


    /**
     * Bridges common film tools with an open client UIFilmPanel session.
     */
    public interface FilmBridge
    {
        Film getOpenFilm(String id);

        void onFilmMutated(String id, Film film);
    }


    private record SettingsTarget(String moduleId, Settings settings, String path)
    {}
}
