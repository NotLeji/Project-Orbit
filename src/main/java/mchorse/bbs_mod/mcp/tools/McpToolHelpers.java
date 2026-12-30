package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mcp.McpDispatcher;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;

/**
 * Shared argument parsing, schema builders, film resolution, and common-to-client bridges
 * for consolidated MCP tools.
 */
public final class McpToolHelpers
{
    private static final Object BATCH_LOCK = new Object();
    private static final Map<String, Project> pendingBatchSaves = new LinkedHashMap<>();
    private static final AtomicInteger mcpMutationDepth = new AtomicInteger(0);

    private static int batchDepth = 0;

    private static volatile FilmBridge filmBridge;
    private static volatile BiPredicate<String, MapType> filmSaver;
    private static volatile ClientAssetSupplier clientAssetSupplier;
    private static volatile ClientModelBridge clientModelBridge;
    private static volatile ClientBakeBridge clientBakeBridge;
    private static volatile ClientPhysicsBridge clientPhysicsBridge;
    private static volatile ClientRecordBridge clientRecordBridge;
    private static volatile ClientFormPreviewBridge clientFormPreviewBridge;


    public static void setFilmSaver(BiPredicate<String, MapType> saver)
    {
        filmSaver = saver;
    }


    public static boolean writeFilmData(String id, MapType data)
    {
        BiPredicate<String, MapType> saver = filmSaver;

        if (saver != null)
        {
            return saver.test(id, data);
        }

        return BBSMod.getFilms().save(id, data);
    }


    public static void beginMcpMutation()
    {
        mcpMutationDepth.incrementAndGet();
    }


    public static void endMcpMutation()
    {
        mcpMutationDepth.updateAndGet((d) -> Math.max(0, d - 1));
    }


    public static boolean isMcpMutationActive()
    {
        return mcpMutationDepth.get() > 0;
    }


    public static void beginBatch()
    {
        synchronized (BATCH_LOCK)
        {
            batchDepth++;
        }
    }


    public static void endBatch()
    {
        flushFilms(drainPendingBatchSaves(true));
    }


    public static void flushBatchSaves()
    {
        flushFilms(drainPendingBatchSaves(false));
    }


    private static Map<String, Project> drainPendingBatchSaves(boolean decrementDepth)
    {
        synchronized (BATCH_LOCK)
        {
            if (decrementDepth && batchDepth > 0)
            {
                batchDepth--;
            }

            if ((decrementDepth && batchDepth != 0) || pendingBatchSaves.isEmpty())
            {
                return null;
            }

            Map<String, Project> toFlush = new LinkedHashMap<>(pendingBatchSaves);
            pendingBatchSaves.clear();

            return toFlush;
        }
    }


    public static void dropPendingBatchSave(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        synchronized (BATCH_LOCK)
        {
            pendingBatchSaves.remove(id);
        }
    }


    private static void flushFilms(Map<String, Project> toFlush)
    {
        if (toFlush == null || toFlush.isEmpty())
        {
            return;
        }

        McpDispatcher.runOnMain(() ->
        {
            for (Map.Entry<String, Project> entry : toFlush.entrySet())
            {
                writeAndNotifyFilm(entry.getKey(), entry.getValue());
            }

            return Boolean.TRUE;
        });
    }


    private static boolean writeAndNotifyFilm(String resolvedId, Project film)
    {
        boolean saved = writeFilmData(resolvedId, film.toData().asMap());

        if (filmBridge != null)
        {
            filmBridge.onFilmMutated(resolvedId, film);
        }

        return saved;
    }


    public static void setFilmBridge(FilmBridge bridge)
    {
        filmBridge = bridge;
    }


    public static FilmBridge getFilmBridge()
    {
        return filmBridge;
    }


    public static void setClientAssetSupplier(ClientAssetSupplier supplier)
    {
        clientAssetSupplier = supplier;
    }


    public static ClientAssetSupplier getClientAssetSupplier()
    {
        return clientAssetSupplier;
    }


    public static void setClientModelBridge(ClientModelBridge bridge)
    {
        clientModelBridge = bridge;
    }


    public static ClientModelBridge getClientModelBridge()
    {
        return clientModelBridge;
    }


    public static void setClientBakeBridge(ClientBakeBridge bridge)
    {
        clientBakeBridge = bridge;
    }


    public static ClientBakeBridge getClientBakeBridge()
    {
        return clientBakeBridge;
    }


    public static void setClientPhysicsBridge(ClientPhysicsBridge bridge)
    {
        clientPhysicsBridge = bridge;
    }


    public static ClientPhysicsBridge getClientPhysicsBridge()
    {
        return clientPhysicsBridge;
    }


    public static void setClientRecordBridge(ClientRecordBridge bridge)
    {
        clientRecordBridge = bridge;
    }


    public static ClientRecordBridge getClientRecordBridge()
    {
        return clientRecordBridge;
    }


    public static void setClientFormPreviewBridge(ClientFormPreviewBridge bridge)
    {
        clientFormPreviewBridge = bridge;
    }


    public static ClientFormPreviewBridge getClientFormPreviewBridge()
    {
        return clientFormPreviewBridge;
    }


    public static String dataToString(BaseType data)
    {
        return data == null ? "null" : DataToString.toString(data, true);
    }


    public static Path resolveGameSafePath(String rawPath)
    {
        if (rawPath == null || rawPath.isEmpty())
        {
            throw new IllegalArgumentException("Missing required relative path");
        }

        Path base = BBSMod.getGameFolder() != null
            ? BBSMod.getGameFolder().toPath().toAbsolutePath().normalize()
            : Path.of("").toAbsolutePath().normalize();
        Path resolved = base.resolve(rawPath).normalize();

        if (!resolved.startsWith(base))
        {
            throw new IllegalArgumentException("Path must stay inside game folder: " + rawPath);
        }

        return resolved;
    }


    /**
     * Resolves a film from unified live state (UIFilmPanel, McpWorkspace, active world controllers)
     * before falling back to disk.
     */
    public static Project loadFilmOrThrow(String id)
    {
        if (id == null || id.isEmpty())
        {
            if (filmBridge != null)
            {
                String activeId = filmBridge.getActiveFilmId();

                if (activeId != null && !activeId.isEmpty())
                {
                    id = activeId;
                }
            }
        }

        if (id == null || id.isEmpty())
        {
            throw new IllegalArgumentException("Missing required film id (no film currently open)");
        }

        if (filmBridge != null)
        {
            Project open = filmBridge.getOpenFilm(id);

            if (open != null)
            {
                return open;
            }
        }

        Project film = BBSMod.getFilms().load(id);

        if (film == null)
        {
            throw new IllegalArgumentException("Film not found: " + id);
        }

        return film;
    }


    /**
     * Resolves a film ID using explicit args.id, falling back to active client UI or AI workspace film.
     */
    public static Project resolveFilm(JsonObject args)
    {
        String id = optionalString(args, "id");

        return loadFilmOrThrow(id);
    }


    /**
     * Saves the film to disk and synchronizes all live client listeners (UIFilmPanel,
     * McpWorkspace, and active world film controllers).
     */
    public static boolean saveFilm(String id, Project film)
    {
        if (film == null)
        {
            return false;
        }

        String resolvedId = (id != null && !id.isEmpty()) ? id : film.getId();

        synchronized (BATCH_LOCK)
        {
            if (batchDepth > 0)
            {
                pendingBatchSaves.put(resolvedId, film);

                return true;
            }
        }

        return writeAndNotifyFilm(resolvedId, film);
    }


    public static Character requireReplay(Project film, int replayIndex)
    {
        List<Character> list = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= list.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex + " (count=" + list.size() + ")");
        }

        return list.get(replayIndex);
    }


    public static BodyPart resolveBodyPart(Form parent, String partRef)
    {
        if (parent == null || partRef == null || partRef.isEmpty())
        {
            return null;
        }

        if (parent.parts.get(partRef) instanceof BodyPart exact)
        {
            return exact;
        }

        int index = parseNonNegativeInt(partRef);

        if (index >= 0)
        {
            List<BodyPart> parts = parent.parts.getAllTyped();

            if (index < parts.size())
            {
                return parts.get(index);
            }
        }

        return null;
    }


    private static int parseNonNegativeInt(String value)
    {
        if (value == null || value.isEmpty())
        {
            return -1;
        }

        for (int i = 0; i < value.length(); i++)
        {
            char c = value.charAt(i);

            if (c < '0' || c > '9')
            {
                return -1;
            }
        }

        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException e)
        {
            return -1;
        }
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

        Form current = root;
        String[] segments = formPath.split("/");

        for (String segment : segments)
        {
            if (segment.isEmpty())
            {
                continue;
            }

            BodyPart part = resolveBodyPart(current, segment);

            if (part == null || part.getForm() == null)
            {
                throw new IllegalArgumentException("Form not found at path: " + formPath + " (unresolved segment: '" + segment + "')");
            }

            current = part.getForm();
        }

        return current;
    }


    public static String optionalString(JsonObject args, String key)
    {
        if (args == null || !args.has(key) || args.get(key).isJsonNull())
        {
            return null;
        }

        return args.get(key).getAsString();
    }


    public static String optionalString(JsonObject args, String key, String fallback)
    {
        String value = optionalString(args, key);

        return value == null ? fallback : value;
    }


    public static boolean hasArg(JsonObject args, String key)
    {
        return args != null && args.has(key) && !args.get(key).isJsonNull();
    }


    public static int optionalInt(JsonObject args, String key, int fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsInt() : fallback;
    }


    public static float optionalFloat(JsonObject args, String key, float fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsFloat() : fallback;
    }


    public static double optionalDouble(JsonObject args, String key, double fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsDouble() : fallback;
    }


    public static boolean optionalBool(JsonObject args, String key, boolean fallback)
    {
        return hasArg(args, key) ? args.get(key).getAsBoolean() : fallback;
    }


    public static double[] parseVec3(JsonElement element, double[] fallback)
    {
        if (element == null || !element.isJsonArray())
        {
            return fallback;
        }

        JsonArray arr = element.getAsJsonArray();

        return new double[]
        {
            arr.size() > 0 ? arr.get(0).getAsDouble() : fallback[0],
            arr.size() > 1 ? arr.get(1).getAsDouble() : fallback[1],
            arr.size() > 2 ? arr.get(2).getAsDouble() : fallback[2]
        };
    }


    public static List<String> supplyClientAssets(String type)
    {
        if (clientAssetSupplier == null)
        {
            return null;
        }

        return clientAssetSupplier.listAssets(type);
    }


    public static void addArrayProp(JsonObject props, String name, String itemType, String desc)
    {
        JsonObject item = new JsonObject();
        item.addProperty("type", itemType);

        JsonObject arr = new JsonObject();
        arr.addProperty("type", "array");
        arr.add("items", item);
        arr.addProperty("description", desc);

        props.add(name, arr);
    }


    public static void addObjectProp(JsonObject props, String name, String desc)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("type", "object");
        obj.addProperty("description", desc);
        props.add(name, obj);
    }


    private McpToolHelpers()
    {}


    /**
     * Unified bridge synchronizing saved films with client UI panels, AI workspace, and world players.
     */
    public interface FilmBridge
    {
        String getActiveFilmId();

        Project getOpenFilm(String id);

        void onFilmMutated(String id, Project film);

        void onFilmOpened(String id, Project film, boolean openUi);

        default void onFilmOpened(String id, Project film, boolean openUi, boolean newTab)
        {
            this.onFilmOpened(id, film, openUi);
        }

        default JsonObject openFilmsInUi(List<String> ids, String activeId, boolean replaceTabs)
        {
            throw new IllegalStateException("Client UI is unavailable on dedicated server.");
        }

        void onFilmClosed(String id);

        void onFilmDeleted(String id);

        void onFilmRenamed(String oldId, String newId);

        default void beginUndoTask(String label)
        {}

        default void endUndoTask()
        {}
    }


    /**
     * Supplies client-only asset lists (models, particles, structures, skins).
     */
    public interface ClientAssetSupplier
    {
        List<String> listAssets(String type);
    }


    /**
     * Supplies client-side model registry queries and model skeleton inspection.
     */
    public interface ClientModelBridge
    {
        JsonObject listOrSearchModels(String query, int limit);

        JsonObject inspectModel(String modelKey);
    }


    /**
     * Executes client-side replay baking (IK, look-at, physics).
     */
    public interface ClientBakeBridge
    {
        JsonObject bakeReplay(Project film, Character replay, int replayIndex, JsonObject args);
    }


    /**
     * Executes client-side live Jolt physics scene operations.
     */
    public interface ClientPhysicsBridge
    {
        JsonObject handlePhysicsScene(String action, Project film, JsonObject args);
    }


    /**
     * Synchronizes client workspace cursor/status when needed from common recording actions.
     */
    public interface ClientRecordBridge
    {
        void onRecordingStopped(String filmId);
    }


    /**
     * Renders an isolated studio preview PNG of a replay Form, raw SNBT formData, or model.
     */
    public interface ClientFormPreviewBridge
    {
        JsonObject previewForm(JsonObject args);
    }
}
