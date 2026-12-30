package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.values.ValuePosition;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.ProjectManager;
import mchorse.bbs_mod.film.markers.ProjectMarker;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpGuide;
import mchorse.bbs_mod.mcp.McpManager;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsManager;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.categories.Category;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Consolidated common BBS MCP tools: bbs_film, bbs_session, bbs_batch, and common bbs_ui settings.
 */
public class BbsCommonTools
{
    private static final Set<String> BATCH_SERVER_OR_ASYNC_TOOLS = Set.of(
        "mc_world", "mc_entity", "mc_command", "mc_ai", "mc_interact", "mc_inventory", "mc_record",
        "bbs_render", "bbs_export"
    );

    private static volatile Supplier<JsonObject> clientSessionSupplier;


    public static void setClientSessionSupplier(Supplier<JsonObject> supplier)
    {
        clientSessionSupplier = supplier;
    }


    public static void setFilmBridge(McpToolHelpers.FilmBridge bridge)
    {
        McpToolHelpers.setFilmBridge(bridge);
    }


    public static Project loadFilmOrThrow(String id)
    {
        return McpToolHelpers.loadFilmOrThrow(id);
    }


    public static boolean saveFilmToDiskAndBridge(String id, Project film)
    {
        return McpToolHelpers.saveFilm(id, film);
    }


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film",
            "Manage BBS projects (legacy alias: film), project lifecycle, timeline markers, character categories, and per-project external media links (list, get, summary, create, save, duplicate, rename, delete, open, close, markers_list, marker_set, marker_remove, categories_list, category_set, media_list, media_add).",
            true,
            filmSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleFilm(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_session",
            "Inspect combined BBS/Minecraft/workspace session status, read bundled filmmaking guides, export diagnostic logs, or bracket unified Ctrl+Z undo tasks (status, guide, diag_log, task_begin, task_end).",
            false,
            sessionSchema(),
            (args) -> handleSession(args)
        ));

        registry.register(new McpTool(
            "bbs_batch",
            "Execute a sequence of MCP tool calls in one request with $prev.<key> and $step[i].<key> variable substitution.",
            true,
            batchSchema(),
            (args) -> McpProtocol.textResult(runBatch(registry, args).toString())
        ));

        registry.register(new McpTool(
            "bbs_ui",
            "Inspect/open BBS dashboard UI and read/write settings (settings_get, settings_set; client adds state, open_dashboard, sync).",
            true,
            settingsUiSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handleCommonUi(args)).toString())
        ));

        BbsProjectExtraTools.register(registry);
        BbsAnimationMcpTools.register(registry);
        BbsCameraVfxMcpTools.register(registry);
        BbsSceneMcpTools.register(registry);
    }


    private static JsonObject handleSession(JsonObject args)
    {
        String action = McpToolHelpers.optionalString(args, "action", "status").toLowerCase();

        if ("guide".equals(action) || McpToolHelpers.hasArg(args, "topic"))
        {
            return McpProtocol.textResult(McpGuide.readTopic(McpToolHelpers.optionalString(args, "topic")));
        }

        if ("task_begin".equals(action))
        {
            String label = McpToolHelpers.optionalString(args, "label", "MCP Task");

            McpDispatcher.runOnMain(() ->
            {
                if (McpToolHelpers.getFilmBridge() != null)
                {
                    McpToolHelpers.getFilmBridge().beginUndoTask(label);
                }

                return Boolean.TRUE;
            });

            JsonObject out = new JsonObject();
            out.addProperty("taskActive", true);
            out.addProperty("label", label);

            return McpProtocol.textResult(out.toString());
        }

        if ("task_end".equals(action))
        {
            McpDispatcher.runOnMain(() ->
            {
                McpToolHelpers.flushBatchSaves();

                if (McpToolHelpers.getFilmBridge() != null)
                {
                    McpToolHelpers.getFilmBridge().endUndoTask();
                }

                return Boolean.TRUE;
            });

            JsonObject out = new JsonObject();
            out.addProperty("taskActive", false);

            return McpProtocol.textResult(out.toString());
        }

        if ("diag_log".equals(action))
        {
            String report = BBSLog.dumpRecent();
            boolean writeFile = McpToolHelpers.optionalBool(args, "write_file", false);

            if (writeFile)
            {
                File baseDir = BBSMod.getGameFolder() != null ? BBSMod.getGameFolder() : new File(".");
                File outFile = new File(baseDir, "config/bbs/diag-latest.log");

                try
                {
                    BBSLog.writeReport(outFile);
                    report = report + "\n[written: config/bbs/diag-latest.log]";
                }
                catch (IOException ex)
                {
                    BBSLog.error("MCP", "DIAG_WRITE_FAIL", ex, "path", "config/bbs/diag-latest.log");
                    report = report + "\n[write_failed: " + ex.getMessage() + "]";
                }
            }

            return McpProtocol.textResult(report);
        }

        if (!"status".equals(action))
        {
            throw new IllegalArgumentException("Unknown bbs_session action: " + action);
        }

        if (clientSessionSupplier != null)
        {
            return McpProtocol.textResult(McpDispatcher.runOnClient(clientSessionSupplier).toString());
        }

        JsonObject out = McpDispatcher.runOnMain(() ->
        {
            JsonObject res = new JsonObject();
            res.add("films", listFilms().getAsJsonArray("films"));

            if (McpDispatcher.getServer() != null)
            {
                res.add("server", MinecraftServerTools.getStatusJson(McpDispatcher.getServer()));
            }

            return res;
        });

        return McpProtocol.textResult(out.toString());
    }


    private static JsonObject handleCommonUi(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();

        return switch (action)
        {
            case "settings_get" -> getSettings(args);
            case "settings_set" -> setSettings(args);
            default -> throw new IllegalArgumentException("Unknown bbs_ui action on dedicated server: " + action);
        };
    }


    private static JsonObject handleFilm(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();

        return switch (action)
        {
            case "list" -> listFilms();
            case "get" -> getFilm(McpToolHelpers.resolveFilm(args));
            case "summary" -> BbsAnimationMcpTools.summarizeFilm(McpToolHelpers.resolveFilm(args));
            case "create" -> createFilm(MinecraftServerTools.requireString(args, "id"), McpToolHelpers.optionalBool(args, "openUi", false));
            case "save" -> saveFilm(McpToolHelpers.optionalString(args, "id"), MinecraftServerTools.requireString(args, "data"));
            case "duplicate" -> duplicateFilm(MinecraftServerTools.requireString(args, "id"), MinecraftServerTools.requireString(args, "newId"));
            case "rename" -> renameFilm(MinecraftServerTools.requireString(args, "id"), MinecraftServerTools.requireString(args, "newId"));
            case "delete" -> deleteFilm(MinecraftServerTools.requireString(args, "id"));
            case "open" -> handleOpenFilm(args);
            case "close" -> closeFilm(McpToolHelpers.optionalString(args, "id", ""));
            case "markers_list" -> listMarkers(McpToolHelpers.resolveFilm(args));
            case "marker_set" -> setMarker(McpToolHelpers.resolveFilm(args), args);
            case "marker_remove" -> removeMarker(McpToolHelpers.resolveFilm(args), args);
            case "categories_list" -> listCategories(McpToolHelpers.resolveFilm(args));
            case "category_set" -> setCategory(McpToolHelpers.resolveFilm(args), args);
            case "media_list" -> listMedia(McpToolHelpers.resolveFilm(args));
            case "media_add" -> addMedia(McpToolHelpers.resolveFilm(args), args);
            default -> throw new IllegalArgumentException("Unknown bbs_film action: " + action);
        };
    }


    private static JsonObject listFilms()
    {
        ProjectManager films = BBSMod.getFilms();
        Collection<String> keys = films.getKeys();
        JsonArray arr = new JsonArray();

        for (String key : keys)
        {
            arr.add(key);
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());

        if (McpToolHelpers.getFilmBridge() != null)
        {
            String active = McpToolHelpers.getFilmBridge().getActiveFilmId();

            if (active != null && !active.isEmpty())
            {
                out.addProperty("activeFilmId", active);
            }
        }

        out.add("films", arr);

        return out;
    }


    private static JsonObject getFilm(Project film)
    {
        MapType data = film.toData().asMap();
        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.addProperty("replays", film.replays.getList().size());
        out.addProperty("clips", film.camera.getAll().size());
        out.addProperty("data", DataToString.toString(data, true));

        return out;
    }


    private static JsonObject createFilm(String id, boolean openUi)
    {
        Project film = new Project();
        film.setId(id);
        film.stampCreationTimeNow();

        boolean saved = McpToolHelpers.saveFilm(id, film);

        if (McpToolHelpers.getFilmBridge() != null)
        {
            McpToolHelpers.getFilmBridge().onFilmOpened(id, film, openUi);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("saved", saved);
        out.addProperty("opened", McpToolHelpers.getFilmBridge() != null);

        return out;
    }


    private static JsonObject saveFilm(String explicitId, String rawData)
    {
        MapType map = DataToString.mapFromString(rawData);

        if (map == null)
        {
            throw new IllegalArgumentException("Invalid BBS MapType data");
        }

        String id = (explicitId != null && !explicitId.isEmpty())
            ? explicitId
            : (McpToolHelpers.getFilmBridge() != null ? McpToolHelpers.getFilmBridge().getActiveFilmId() : "");

        if (id == null || id.isEmpty())
        {
            throw new IllegalArgumentException("Missing film id");
        }

        McpToolHelpers.FilmBridge bridge = McpToolHelpers.getFilmBridge();
        Project open = bridge != null ? bridge.getOpenFilm(id) : null;

        if (open != null)
        {
            open.preNotify();
            open.fromData(map);
            open.setId(id);
            open.postNotify();

            boolean saved = McpToolHelpers.saveFilm(id, open);

            JsonObject out = new JsonObject();
            out.addProperty("id", id);
            out.addProperty("saved", saved);

            return out;
        }

        McpToolHelpers.dropPendingBatchSave(id);

        boolean saved = McpToolHelpers.writeFilmData(id, map);

        if (saved && bridge != null)
        {
            Project reloaded = BBSMod.getFilms().load(id);

            if (reloaded != null)
            {
                bridge.onFilmMutated(id, reloaded);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject duplicateFilm(String id, String newId)
    {
        McpToolHelpers.flushBatchSaves();

        Project film = McpToolHelpers.loadFilmOrThrow(id);
        boolean saved = McpToolHelpers.writeFilmData(newId, film.toData().asMap());

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("newId", newId);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject renameFilm(String id, String newId)
    {
        McpToolHelpers.flushBatchSaves();

        boolean renamed = BBSMod.getFilms().rename(id, newId);

        if (renamed && McpToolHelpers.getFilmBridge() != null)
        {
            McpToolHelpers.getFilmBridge().onFilmRenamed(id, newId);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("newId", newId);
        out.addProperty("renamed", renamed);

        return out;
    }


    private static JsonObject deleteFilm(String id)
    {
        McpToolHelpers.dropPendingBatchSave(id);

        boolean deleted = BBSMod.getFilms().delete(id);

        if (deleted && McpToolHelpers.getFilmBridge() != null)
        {
            McpToolHelpers.getFilmBridge().onFilmDeleted(id);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("deleted", deleted);

        return out;
    }


    private static JsonObject handleOpenFilm(JsonObject args)
    {
        if (args.has("ids") && !args.get("ids").isJsonNull())
        {
            if (!args.get("ids").isJsonArray())
            {
                throw new IllegalArgumentException("ids must be a JSON array of film IDs");
            }

            List<String> ids = parseUniqueFilmIds(args.getAsJsonArray("ids"));

            if (ids.isEmpty())
            {
                throw new IllegalArgumentException("ids must contain at least one non-empty film ID");
            }

            /* Validate every project atomically upfront before mutating tabs or workspace. */
            List<Project> loaded = new ArrayList<>(ids.size());

            for (String filmId : ids)
            {
                loaded.add(McpToolHelpers.loadFilmOrThrow(filmId));
            }

            String activeId = McpToolHelpers.optionalString(args, "activeId", "");

            if (!activeId.isEmpty() && !ids.contains(activeId))
            {
                throw new IllegalArgumentException("activeId must be included in ids: " + activeId);
            }

            String targetActiveId = activeId.isEmpty() ? ids.get(0) : activeId;
            Project activeFilm = loaded.get(ids.indexOf(targetActiveId));
            boolean openUi = McpToolHelpers.optionalBool(args, "openUi", true);
            boolean replaceTabs = McpToolHelpers.optionalBool(args, "replaceTabs", false);
            JsonObject out = new JsonObject();
            JsonArray openedArr = new JsonArray();

            for (String filmId : ids)
            {
                openedArr.add(filmId);
            }

            McpToolHelpers.FilmBridge bridge = McpToolHelpers.getFilmBridge();

            if (bridge != null)
            {
                if (openUi)
                {
                    JsonObject uiResult = bridge.openFilmsInUi(ids, targetActiveId, replaceTabs);

                    if (uiResult != null)
                    {
                        if (uiResult.has("openTabs"))
                        {
                            out.add("openTabs", uiResult.get("openTabs"));
                        }

                        if (uiResult.has("activeTabIndex"))
                        {
                            out.add("activeTabIndex", uiResult.get("activeTabIndex"));
                        }
                    }
                }

                bridge.onFilmOpened(targetActiveId, activeFilm, false, false);
            }

            out.add("openedIds", openedArr);
            out.addProperty("activeId", targetActiveId);
            out.addProperty("opened", true);
            out.addProperty("uiOpened", openUi);
            out.addProperty("duration", activeFilm.calculateDuration());
            out.addProperty("replays", activeFilm.replays.getList().size());

            return out;
        }

        return openFilm(
            MinecraftServerTools.requireString(args, "id"),
            McpToolHelpers.optionalBool(args, "openUi", false),
            McpToolHelpers.optionalBool(args, "newTab", false)
        );
    }


    private static List<String> parseUniqueFilmIds(JsonArray arr)
    {
        Set<String> unique = new LinkedHashSet<>();

        for (JsonElement element : arr)
        {
            if (element == null || element.isJsonNull() || !element.isJsonPrimitive())
            {
                throw new IllegalArgumentException("Every entry in ids must be a non-empty string");
            }

            String id = element.getAsString();

            if (id.isBlank())
            {
                throw new IllegalArgumentException("Every entry in ids must be a non-empty string");
            }

            unique.add(id);
        }

        return new ArrayList<>(unique);
    }


    private static JsonObject openFilm(String id, boolean openUi)
    {
        return openFilm(id, openUi, false);
    }


    private static JsonObject openFilm(String id, boolean openUi, boolean newTab)
    {
        Project film = McpToolHelpers.loadFilmOrThrow(id);

        if (McpToolHelpers.getFilmBridge() != null)
        {
            McpToolHelpers.getFilmBridge().onFilmOpened(id, film, openUi, newTab);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("opened", true);
        out.addProperty("duration", film.calculateDuration());
        out.addProperty("replays", film.replays.getList().size());

        return out;
    }


    private static JsonObject closeFilm(String id)
    {
        if (McpToolHelpers.getFilmBridge() != null)
        {
            McpToolHelpers.getFilmBridge().onFilmClosed(id);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("closed", true);

        return out;
    }


    private static JsonObject listMarkers(Project film)
    {
        JsonArray arr = new JsonArray();

        for (ProjectMarker marker : film.markers.getSorted())
        {
            JsonObject mo = new JsonObject();
            mo.addProperty("id", marker.getId());
            mo.addProperty("tick", marker.tick.get());
            mo.addProperty("title", marker.title.get());
            mo.addProperty("color", String.format("#%06X", marker.color.get() & 0xFFFFFF));
            arr.add(mo);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.add("markers", arr);

        return out;
    }


    private static JsonObject setMarker(Project film, JsonObject args)
    {
        int tick = MinecraftServerTools.requireInt(args, "tick");
        ProjectMarker marker = McpToolHelpers.hasArg(args, "markerId")
            ? film.markers.getById(args.get("markerId").getAsString())
            : film.markers.getAt(tick);

        if (marker == null)
        {
            marker = film.markers.addMarker(tick);
        }
        else
        {
            marker.tick.set(Math.max(0, tick));
        }

        if (McpToolHelpers.hasArg(args, "title"))
        {
            marker.title.set(args.get("title").getAsString());
        }

        if (McpToolHelpers.hasArg(args, "color"))
        {
            marker.color.set(BbsAnimationMcpTools.parseColorInt(args.get("color")) & 0xFFFFFF);
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("markerId", marker.getId());
        out.addProperty("tick", marker.tick.get());
        out.addProperty("title", marker.title.get());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject removeMarker(Project film, JsonObject args)
    {
        ProjectMarker marker = McpToolHelpers.hasArg(args, "markerId")
            ? film.markers.getById(args.get("markerId").getAsString())
            : film.markers.getAt(MinecraftServerTools.requireInt(args, "tick"));

        if (marker == null)
        {
            throw new IllegalArgumentException("Marker not found");
        }

        film.markers.remove(marker);
        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("removed", true);
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listCategories(Project film)
    {
        JsonArray arr = new JsonArray();

        for (String path : film.replayCategories.getPaths())
        {
            Category cat = film.replayCategories.getByPath(path);
            JsonObject co = new JsonObject();
            co.addProperty("path", path);
            co.addProperty("color", cat != null ? String.format("#%06X", cat.color.get() & 0xFFFFFF) : "#000000");
            co.addProperty("expanded", cat != null && cat.expanded.get());
            arr.add(co);
        }

        JsonObject out = new JsonObject();
        out.addProperty("id", film.getId());
        out.add("categories", arr);

        return out;
    }


    private static JsonObject setCategory(Project film, JsonObject args)
    {
        String path = MinecraftServerTools.requireString(args, "category");
        Category category = film.replayCategories.ensure(path);

        if (category == null)
        {
            throw new IllegalArgumentException("Invalid category path: " + path);
        }

        if (McpToolHelpers.hasArg(args, "color"))
        {
            category.color.set(BbsAnimationMcpTools.parseColorInt(args.get("color")) & 0xFFFFFF);
        }

        if (McpToolHelpers.hasArg(args, "expanded"))
        {
            category.expanded.set(args.get("expanded").getAsBoolean());
        }

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("path", category.path.get());
        out.addProperty("saved", saved);

        return out;
    }


    private static JsonObject listMedia(Project film)
    {
        List<Link> links = film.getMediaLinks();
        JsonArray arr = new JsonArray();

        for (Link link : links)
        {
            arr.add(link.toString());
        }

        JsonObject out = new JsonObject();

        out.addProperty("id", film.getId());
        out.addProperty("count", links.size());
        out.add("media", arr);

        return out;
    }


    private static JsonObject addMedia(Project film, JsonObject args)
    {
        String raw = MinecraftServerTools.requireString(args, "link").trim();
        Link link = raw.contains(":") ? Link.create(raw) : Link.file(new File(raw));

        if (link == null)
        {
            throw new IllegalArgumentException("Invalid media link: " + raw);
        }

        film.addMediaLink(link);

        boolean saved = McpToolHelpers.saveFilm(film.getId(), film);
        JsonObject out = new JsonObject();

        out.addProperty("id", film.getId());
        out.addProperty("link", link.toString());
        out.addProperty("count", film.getMediaLinks().size());
        out.addProperty("saved", saved);

        return out;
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


    public static JsonObject getSettings(JsonObject args)
    {
        return getSettings(BBSMod.getSettings(), args);
    }


    public static JsonObject getSettings(SettingsManager manager, JsonObject args)
    {
        String rawPath = McpToolHelpers.optionalString(args, "path", "");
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

            if ("bbs".equals(target.moduleId) && !McpToolHelpers.hasArg(args, "module"))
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

        if (!McpToolHelpers.hasArg(args, "value"))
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
        else if (val instanceof ValueLink vl)
        {
            String raw = valueEl.isJsonNull() ? "" : valueEl.getAsString().trim();

            if (raw.isEmpty() || "null".equalsIgnoreCase(raw) || "\"\"".equals(raw))
            {
                vl.set(null);
            }
            else
            {
                BaseType parsed = DataToString.fromString(raw);

                if (parsed != null && parsed.isString())
                {
                    vl.fromData(parsed);
                }
                else
                {
                    vl.set(Link.create(raw));
                }
            }
        }
        else if (val instanceof BaseValueBasic || val instanceof ValuePosition)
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


    private static JsonObject runBatch(McpToolRegistry registry, JsonObject args) throws Exception
    {
        if (!args.has("steps") || !args.get("steps").isJsonArray())
        {
            throw new IllegalArgumentException("Missing required array parameter: steps");
        }

        boolean readOnly = McpManager.getInstance().getServer().isReadOnly();
        JsonArray steps = args.getAsJsonArray("steps");

        if (canRunBatchInlineOnMain(steps))
        {
            return McpDispatcher.runOnMain(() ->
            {
                try
                {
                    return executeBatchSteps(registry, steps, readOnly);
                }
                catch (RuntimeException e)
                {
                    throw e;
                }
                catch (Exception e)
                {
                    throw new RuntimeException(e.getMessage(), e);
                }
            });
        }

        return executeBatchSteps(registry, steps, readOnly);
    }


    private static boolean canRunBatchInlineOnMain(JsonArray steps)
    {
        for (JsonElement el : steps)
        {
            if (!el.isJsonObject())
            {
                return false;
            }

            JsonObject step = el.getAsJsonObject();
            String toolName = McpToolHelpers.optionalString(step, "tool", "");

            if (BATCH_SERVER_OR_ASYNC_TOOLS.contains(toolName))
            {
                return false;
            }

            JsonObject stepArgs = step.has("arguments") && step.get("arguments").isJsonObject()
                ? step.getAsJsonObject("arguments")
                : null;
            String action = McpToolHelpers.optionalString(stepArgs, "action", "").toLowerCase();

            if ("bbs_form".equals(toolName) && (action.startsWith("morph_") || "preview".equals(action)))
            {
                return false;
            }

            if ("bbs_model".equals(toolName) && "preview".equals(action))
            {
                return false;
            }

            if ("bbs_scene".equals(toolName) && !"assets".equals(action))
            {
                return false;
            }

            if ("bbs_actor".equals(toolName) && "bake".equals(action))
            {
                return false;
            }
        }

        return true;
    }


    private static JsonObject executeBatchSteps(McpToolRegistry registry, JsonArray steps, boolean readOnly) throws Exception
    {
        JsonArray results = new JsonArray();
        List<JsonObject> stepOutputs = new ArrayList<>();

        McpToolHelpers.beginBatch();
        McpToolHelpers.beginMcpMutation();

        try
        {
            for (JsonElement el : steps)
            {
                if (!el.isJsonObject())
                {
                    throw new IllegalArgumentException("Each batch step must be an object");
                }

                JsonObject step = el.getAsJsonObject();
                String toolName = MinecraftServerTools.requireString(step, "tool");

                if ("bbs_batch".equals(toolName))
                {
                    throw new IllegalArgumentException("Recursive bbs_batch call is not allowed");
                }

                if ("bbs_render".equals(toolName) || "bbs_export".equals(toolName))
                {
                    McpToolHelpers.flushBatchSaves();
                }

                McpTool tool = registry.get(toolName);

                if (tool == null)
                {
                    throw new IllegalArgumentException("Unknown tool in batch: " + toolName);
                }

                if (readOnly && tool.isMutating())
                {
                    throw new IllegalStateException("Read-only mode blocks mutating tool in batch: " + toolName);
                }

                JsonObject stepArgs = step.has("arguments") && step.get("arguments").isJsonObject()
                    ? resolveVars(step.getAsJsonObject("arguments"), stepOutputs).getAsJsonObject()
                    : new JsonObject();
                JsonObject res = tool.getHandler().handle(stepArgs);
                stepOutputs.add(extractJsonOutput(res));

                JsonObject item = new JsonObject();
                item.addProperty("tool", toolName);
                item.add("result", res);
                results.add(item);
            }
        }
        finally
        {
            McpToolHelpers.endBatch();
            McpToolHelpers.endMcpMutation();
        }

        JsonObject out = new JsonObject();
        out.addProperty("executed", results.size());
        out.add("results", results);

        return out;
    }


    private static JsonObject extractJsonOutput(JsonObject toolResult)
    {
        try
        {
            if (toolResult != null && toolResult.has("content") && toolResult.get("content").isJsonArray())
            {
                JsonArray arr = toolResult.getAsJsonArray("content");

                if (!arr.isEmpty() && arr.get(0).isJsonObject() && arr.get(0).getAsJsonObject().has("text"))
                {
                    JsonElement parsed = JsonParser.parseString(arr.get(0).getAsJsonObject().get("text").getAsString());

                    if (parsed != null && parsed.isJsonObject())
                    {
                        return parsed.getAsJsonObject();
                    }
                }
            }
        }
        catch (Exception ignored)
        {
        }

        return new JsonObject();
    }


    private static JsonElement resolveVars(JsonElement el, List<JsonObject> outputs)
    {
        if (el.isJsonObject())
        {
            JsonObject copy = new JsonObject();

            for (Map.Entry<String, JsonElement> entry : el.getAsJsonObject().entrySet())
            {
                copy.add(entry.getKey(), resolveVars(entry.getValue(), outputs));
            }

            return copy;
        }

        if (el.isJsonArray())
        {
            JsonArray copy = new JsonArray();

            for (JsonElement item : el.getAsJsonArray())
            {
                copy.add(resolveVars(item, outputs));
            }

            return copy;
        }

        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString())
        {
            String s = el.getAsString();

            if (s.startsWith("$prev.") && !outputs.isEmpty())
            {
                String key = s.substring(6);
                JsonObject prev = outputs.get(outputs.size() - 1);

                if (prev.has(key))
                {
                    return prev.get(key);
                }
            }
            else if (s.startsWith("$step["))
            {
                int close = s.indexOf("].");

                if (close > 6)
                {
                    int idx = Integer.parseInt(s.substring(6, close));
                    String key = s.substring(close + 2);

                    if (idx >= 0 && idx < outputs.size() && outputs.get(idx).has(key))
                    {
                        return outputs.get(idx).get(key);
                    }
                }
            }
        }

        return el;
    }


    private static SettingsTarget resolveSettingsTarget(SettingsManager manager, JsonObject args, String rawPath)
    {
        String path = normalizePath(rawPath);
        String moduleId = McpToolHelpers.hasArg(args, "module") ? normalizePath(args.get("module").getAsString()) : "";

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


    private static JsonObject filmSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "list | get | summary | create | save | duplicate | rename | delete | open | close | markers_list | marker_set | marker_remove | categories_list | category_set | media_list | media_add",
            "id", "string", "Film ID (falls back to open film for get/summary/markers/categories/media)",
            "newId", "string", "Target ID (duplicate/rename)",
            "data", "string", "Serialized BBS MapType SNBT/JSON string (save)",
            "openUi", "boolean", "Also open in client dashboard UI if mcpAllowUserControl=true (create/open)",
            "newTab", "boolean", "Open single film in a new tab instead of replacing the current tab (open)",
            "activeId", "string", "Tab ID to focus after opening multiple films (open with ids; defaults to first ID)",
            "replaceTabs", "boolean", "Close existing tabs before opening ids (open with ids; default false)",
            "markerId", "string", "Marker ID (marker_set/marker_remove)",
            "tick", "integer", "Marker tick (marker_set/marker_remove)",
            "title", "string", "Marker title (marker_set)",
            "color", "string", "Hex #RRGGBB color (marker_set/category_set)",
            "category", "string", "Replay category folder path (category_set)",
            "expanded", "boolean", "Category expanded state (category_set)",
            "link", "string", "External file: link or file path to register on the project (media_add)"
        );

        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "ids", "string", "Open multiple films as deduplicated tabs in UIProjectPanel (open)");

        return schema;
    }


    private static JsonObject sessionSchema()
    {
        return MinecraftServerTools.schema(new String[0],
            "action", "string", "status (default) | guide | diag_log | task_begin | task_end",
            "topic", "string", "Guide topic: overview | film-camera-export | actors-animation-pov | world-lights-physics | ai-player-workspace-vision",
            "label", "string", "Optional task label for unified Ctrl+Z undo grouping (task_begin)",
            "write_file", "boolean", "When true with diag_log, also write report to config/bbs/diag-latest.log"
        );
    }


    private static JsonObject batchSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject stepProps = new JsonObject();
        MinecraftServerTools.addProp(stepProps, "tool", "string", "MCP tool name");
        McpToolHelpers.addObjectProp(stepProps, "arguments", "Tool arguments (supports $prev.<key> and $step[i].<key>)");

        JsonObject stepSchema = MinecraftServerTools.objectSchema();
        stepSchema.add("properties", stepProps);
        MinecraftServerTools.setRequired(stepSchema, "tool");

        JsonObject stepsArr = new JsonObject();
        stepsArr.addProperty("type", "array");
        stepsArr.add("items", stepSchema);
        stepsArr.addProperty("description", "Ordered array of {tool, arguments} steps");

        schema.getAsJsonObject("properties").add("steps", stepsArr);
        MinecraftServerTools.setRequired(schema, "steps");

        return schema;
    }


    public static JsonObject settingsUiSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "state | open_dashboard | sync | settings_get | settings_set",
            "panel", "string", "film | morphing | model_blocks | particles | model_editor | textures | audio (open_dashboard)",
            "id", "string", "Film ID to load or sync (open_dashboard/sync)",
            "module", "string", "Settings module ID (default 'bbs')",
            "path", "string", "Dot-separated setting path (settings_get/settings_set)",
            "value", "string", "New value (settings_set)"
        );
    }


    /**
     * Kept for backwards compatibility; use {@link McpToolHelpers.FilmBridge}.
     */
    public interface FilmBridge extends McpToolHelpers.FilmBridge
    {}


    private record SettingsTarget(String moduleId, Settings settings, String path)
    {}
}
