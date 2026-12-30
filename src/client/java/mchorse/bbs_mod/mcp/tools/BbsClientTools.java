package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.PlacementBrush;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.lipsync.mcp.BbsLipSyncMcpTools;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpStudioPreviewRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.physics.client.scene.ProjectScenes;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementMath;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementTool;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.model_editor.UIModelEditorPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.pov.PovOverlayGizmo;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.utils.categories.Category;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Unified client-side BBS MCP tools for playback, UI/dashboard control, and live
 * synchronization across disk, UIFilmPanel, McpWorkspace, and active world film controllers.
 */
public class BbsClientTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_playback",
            "Unified playback and world-film controller for AI workspace, user UI panel (target=user_ui), or synchronized auto target (status, play, pause, stop, seek, restart, world_play, world_stop, world_list).",
            true,
            playbackSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> controlPlayback(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_ui",
            "Inspect Minecraft/BBS UI state, open any dashboard panel (film, morphing, model_blocks, particles, model_editor, textures, audio), explicitly sync live UI/workspace/world films, or read/write BBS settings.",
            true,
            uiSchema(),
            (args) -> McpProtocol.textResult(handleUiTool(args).toString())
        ));

        installClientBridges();

        BbsClientExtraTools.register(registry);
        BbsDirectorClientTools.register(registry);
        BbsModelMcpTools.register(registry);
        BbsLipSyncMcpTools.register(registry);
    }


    private static void installClientBridges()
    {
        McpToolHelpers.setFilmBridge(createFilmBridge());

        McpToolHelpers.setClientAssetSupplier(BbsDirectorClientTools::supplyClientAssets);
        McpToolHelpers.setClientModelBridge(new McpToolHelpers.ClientModelBridge()
        {
            @Override
            public JsonObject listOrSearchModels(String query, int limit)
            {
                return BbsClientTools.listOrSearchModels(query, limit);
            }


            @Override
            public JsonObject inspectModel(String modelKey)
            {
                return BbsDirectorClientTools.inspectModel(modelKey);
            }
        });
        McpToolHelpers.setClientBakeBridge(BbsClientExtraTools::bakeReplay);
        McpToolHelpers.setClientPhysicsBridge(BbsDirectorClientTools::handlePhysicsScene);
        McpToolHelpers.setClientRecordBridge((filmId) -> executeOnClient(() ->
        {
            if (filmId == null || filmId.isEmpty())
            {
                return;
            }

            McpToolHelpers.beginMcpMutation();

            try
            {
                Project film = BBSMod.getFilms().load(filmId);

                if (film != null)
                {
                    onFilmMutatedOnClient(filmId, film);
                }
            }
            finally
            {
                McpToolHelpers.endMcpMutation();
            }
        }));
        BbsCommonTools.setClientSessionSupplier(BbsClientExtraTools::getSessionStatus);
        McpToolHelpers.setClientFormPreviewBridge(McpStudioPreviewRenderer::handleFormPreview);
    }


    private static McpToolHelpers.FilmBridge createFilmBridge()
    {
        return new McpToolHelpers.FilmBridge()
        {
            @Override
            public String getActiveFilmId()
            {
                return runOnClientSync(BbsClientTools::getActiveFilmIdOnClient);
            }


            @Override
            public Project getOpenFilm(String id)
            {
                return runOnClientSync(() -> getOpenFilmOnClient(id));
            }


            @Override
            public void onFilmMutated(String id, Project film)
            {
                executeOnClient(() -> onFilmMutatedOnClient(id, film));
            }


            @Override
            public void onFilmOpened(String id, Project film, boolean openUi)
            {
                this.onFilmOpened(id, film, openUi, false);
            }


            @Override
            public void onFilmOpened(String id, Project film, boolean openUi, boolean newTab)
            {
                if (openUi)
                {
                    McpDispatcher.runOnClient(() ->
                    {
                        McpWorkspace.assertUserUiAllowed("bbs_film open (openUi=true)", McpAgentManager.isUserControlAllowed());

                        if (film != null)
                        {
                            McpWorkspace.getDefault().openFilm(film);
                        }
                        else
                        {
                            McpWorkspace.getDefault().openFilm(id);
                        }

                        openFilmInPanel(id, newTab);

                        return null;
                    });

                    return;
                }

                executeOnClient(() ->
                {
                    if (film != null)
                    {
                        McpWorkspace.getDefault().openFilm(film);
                    }
                    else
                    {
                        McpWorkspace.getDefault().openFilm(id);
                    }
                });
            }


            @Override
            public JsonObject openFilmsInUi(List<String> ids, String activeId, boolean replaceTabs)
            {
                return McpDispatcher.runOnClient(() -> openFilmsInPanel(ids, activeId, replaceTabs, "bbs_film open (ids)"));
            }


            @Override
            public void onFilmClosed(String id)
            {
                executeOnClient(() ->
                {
                    McpWorkspace ws = McpWorkspace.getDefault();

                    if (id == null || id.isEmpty() || id.equals(ws.getActiveFilmId()))
                    {
                        ws.closeFilm();
                    }
                });
            }


            @Override
            public void onFilmDeleted(String id)
            {
                executeOnClient(() -> onFilmDeletedOnClient(id));
            }


            @Override
            public void onFilmRenamed(String oldId, String newId)
            {
                executeOnClient(() -> onFilmRenamedOnClient(oldId, newId));
            }


            @Override
            public void beginUndoTask(String label)
            {
                executeOnClient(() ->
                {
                    UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
                    UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

                    if (panel != null && panel.getUndoHandler() != null)
                    {
                        panel.getUndoHandler().beginMcpTask();
                    }

                    UIModelEditorPanel modelPanel = dashboard != null ? dashboard.getPanel(UIModelEditorPanel.class) : null;

                    if (modelPanel != null)
                    {
                        modelPanel.beginMcpUndoTask(label);
                    }
                });
            }


            @Override
            public void endUndoTask()
            {
                executeOnClient(() ->
                {
                    UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
                    UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

                    if (panel != null && panel.getUndoHandler() != null)
                    {
                        panel.getUndoHandler().endMcpTask();
                    }

                    UIModelEditorPanel modelPanel = dashboard != null ? dashboard.getPanel(UIModelEditorPanel.class) : null;

                    if (modelPanel != null)
                    {
                        modelPanel.endMcpUndoTask();
                    }
                });
            }
        };
    }


    private static <T> T runOnClientSync(Supplier<T> task)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && !mc.isOnThread())
        {
            return McpDispatcher.runOnClient(task);
        }

        return task.get();
    }


    private static void executeOnClient(Runnable task)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && !mc.isOnThread())
        {
            mc.execute(task);

            return;
        }

        task.run();
    }


    private static String getActiveFilmIdOnClient()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel != null && panel.getData() != null && !panel.getData().getId().isEmpty())
        {
            return panel.getData().getId();
        }

        String wsId = McpWorkspace.getDefault().getActiveFilmId();

        if (wsId != null && !wsId.isEmpty())
        {
            return wsId;
        }

        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.film != null && !controller.film.getId().isEmpty())
            {
                return controller.film.getId();
            }
        }

        return "";
    }


    private static Project getOpenFilmOnClient(String id)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
        {
            return panel.getData();
        }

        Project wsFilm = McpWorkspace.getDefault().getActiveFilm();

        if (wsFilm != null && id.equals(wsFilm.getId()))
        {
            return wsFilm;
        }

        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.film != null && id.equals(controller.film.getId()))
            {
                return controller.film;
            }
        }

        return null;
    }


    private static void onFilmMutatedOnClient(String id, Project film)
    {
        McpWorkspace.getDefault().onFilmMutated(id, film);

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
        {
            syncPanelWithFilm(panel, film);
        }

        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.film != null && id.equals(controller.film.getId()))
            {
                if (controller.film != film)
                {
                    controller.film.fromData(film.toData());
                    controller.film.setId(id);
                }

                controller.createEntities();
            }
        }
    }


    private static void syncPanelWithFilm(UIProjectPanel panel, Project film)
    {
        UIFormUndoHandler.setBatchLock(true);
        McpToolHelpers.beginMcpMutation();

        try
        {
            Project target = panel.getData();

            if (film != target && target != null)
            {
                Set<String> expandedPaths = new LinkedHashSet<>();

                for (Category c : target.replayCategories.getAllTyped())
                {
                    if (c.expanded.get())
                    {
                        expandedPaths.add(c.path.get());
                    }
                }

                for (Category c : film.replayCategories.getAllTyped())
                {
                    if (c.expanded.get())
                    {
                        expandedPaths.add(c.path.get());
                    }
                }

                target.preNotify();
                target.fromData(film.toData());
                target.setId(film.getId());

                for (String path : expandedPaths)
                {
                    if (target.replayCategories.getByPath(path) != null)
                    {
                        target.replayCategories.setExpanded(path, true);
                    }
                }

                target.postNotify();
            }

            FormThumbnailCache.markDirty();
            Project active = panel.getData() != null ? panel.getData() : film;

            panel.syncEditorsFromFilm(active, true);

            if (panel.getController() != null && panel.getController().editorController != null)
            {
                ProjectScenes.onShutdown(panel.getController().editorController);
            }
        }
        finally
        {
            McpToolHelpers.endMcpMutation();
            UIFormUndoHandler.setBatchLock(false);
        }
    }


    private static void onFilmDeletedOnClient(String id)
    {
        McpWorkspace.getDefault().onFilmDeleted(id);
        BBSModClient.getFilms().stopFilm(id);

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel != null)
        {
            panel.onDataRemoved(id);
        }
    }


    private static void onFilmRenamedOnClient(String oldId, String newId)
    {
        McpWorkspace.getDefault().onFilmRenamed(oldId, newId);

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel != null)
        {
            panel.onDataRenamed(oldId, newId);

            if (panel.getData() != null && oldId.equals(panel.getData().getId()))
            {
                panel.getData().setId(newId);
            }
        }

        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.film != null && oldId.equals(controller.film.getId()))
            {
                controller.film.setId(newId);
            }
        }
    }


    private static JsonObject controlPlayback(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);
        String target = McpToolHelpers.optionalString(args, "target", "auto").toLowerCase(Locale.ROOT);
        McpWorkspace ws = McpWorkspace.getDefault();

        if ("world_list".equals(action))
        {
            return ws.buildWorldFilmsListJson();
        }

        if ("world_play".equals(action))
        {
            Project film = McpToolHelpers.resolveFilm(args);
            boolean withCamera = McpToolHelpers.optionalBool(args, "withCamera", false);

            if (withCamera)
            {
                McpWorkspace.assertUserUiAllowed("bbs_playback world_play withCamera", McpAgentManager.isUserControlAllowed());
            }

            BBSModClient.getFilms().playFilm(film.getId(), withCamera);

            return ws.buildWorldFilmsListJson();
        }

        if ("world_stop".equals(action))
        {
            Project film = McpToolHelpers.resolveFilm(args);
            BBSModClient.getFilms().stopFilm(film.getId());

            return ws.buildWorldFilmsListJson();
        }

        if ("user_ui".equals(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_playback user_ui", McpAgentManager.isUserControlAllowed());

            return controlUserUiPlayback(action, args);
        }

        if ("status".equals(action))
        {
            JsonObject out = new JsonObject();
            out.addProperty("target", target);
            out.addProperty("running", ws.isPlaying());
            out.addProperty("cursor", ws.getCursor());
            out.addProperty("filmId", ws.getActiveFilmId());

            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

            if (panel != null && panel.getData() != null)
            {
                JsonObject ui = new JsonObject();
                ui.addProperty("filmId", panel.getData().getId());
                ui.addProperty("running", panel.isRunning());
                ui.addProperty("cursor", panel.getCursor());
                out.add("userPanel", ui);
            }

            return out;
        }

        if (McpToolHelpers.hasArg(args, "id") && !"pause".equals(action) && !"stop".equals(action))
        {
            ws.resolveOrOpenFilm(args);
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel openPanel = "auto".equals(target) && dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;
        boolean syncOpenPanel = openPanel != null && openPanel.getData() != null && McpAgentManager.isUserControlAllowed();

        switch (action)
        {
            case "play":
                ws.resolveOrOpenFilm(args);
                ws.play();

                if (syncOpenPanel && !openPanel.isRunning())
                {
                    openPanel.togglePlayback();
                }
                break;
            case "pause":
                ws.pause();

                if (syncOpenPanel && openPanel.isRunning())
                {
                    openPanel.togglePlayback();
                }
                break;
            case "stop":
                ws.pause();
                ws.seek(0);

                if (syncOpenPanel)
                {
                    if (openPanel.isRunning())
                    {
                        openPanel.togglePlayback();
                    }

                    openPanel.setCursor(0);
                }
                break;
            case "seek":
            {
                int tick = MinecraftServerTools.requireInt(args, "tick");
                ws.seek(tick);

                if (syncOpenPanel)
                {
                    openPanel.setCursor(tick);
                }
                break;
            }
            case "restart":
                ws.seek(0);

                if (ws.getController() != null)
                {
                    ws.getController().createEntities();
                    ws.getController().seek(0, 0F);
                }

                if (syncOpenPanel)
                {
                    openPanel.restartActions();
                }
                break;
            default:
                throw new IllegalArgumentException("Unsupported bbs_playback action: " + action);
        }

        JsonObject out = new JsonObject();
        out.addProperty("target", target);
        out.addProperty("running", ws.isPlaying());
        out.addProperty("cursor", ws.getCursor());
        out.addProperty("filmId", ws.getActiveFilmId());

        return out;
    }


    private static JsonObject controlUserUiPlayback(String action, JsonObject args)
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        if ("status".equals(action))
        {
            JsonObject out = new JsonObject();
            out.addProperty("target", "user_ui");
            out.addProperty("open", panel != null && panel.getData() != null);
            out.addProperty("running", panel != null && panel.isRunning());
            out.addProperty("cursor", panel != null ? panel.getCursor() : 0);

            if (panel != null && panel.getData() != null)
            {
                out.addProperty("filmId", panel.getData().getId());
            }

            return out;
        }

        panel = openOrRequirePanel(args);

        if ("play".equals(action) && !panel.isRunning())
        {
            panel.togglePlayback();
        }
        else if ("pause".equals(action) && panel.isRunning())
        {
            panel.togglePlayback();
        }
        else if ("stop".equals(action))
        {
            if (panel.isRunning())
            {
                panel.togglePlayback();
            }

            panel.setCursor(0);
        }
        else if ("seek".equals(action))
        {
            panel.setCursor(MinecraftServerTools.requireInt(args, "tick"));
        }
        else if ("restart".equals(action))
        {
            panel.restartActions();
        }
        else if (!"play".equals(action) && !"pause".equals(action))
        {
            throw new IllegalArgumentException("Unsupported bbs_playback action: " + action);
        }

        JsonObject out = new JsonObject();
        out.addProperty("target", "user_ui");
        out.addProperty("running", panel.isRunning());
        out.addProperty("cursor", panel.getCursor());

        if (panel.getData() != null)
        {
            out.addProperty("filmId", panel.getData().getId());
        }

        return out;
    }


    private static UIProjectPanel openOrRequirePanel(JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "id"))
        {
            return openFilmInPanel(args.get("id").getAsString());
        }

        return requireOpenPanel();
    }


    public static JsonObject getCameraState(JsonObject args)
    {
        McpWorkspace ws = McpWorkspace.getDefault();
        McpCameraPose wsPose = ws.getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT);
        JsonObject out = new JsonObject();
        out.addProperty("cameraMode", ws.getCameraMode());
        out.addProperty("fov", wsPose.getFov());

        JsonObject camPos = new JsonObject();
        camPos.addProperty("x", wsPose.getX());
        camPos.addProperty("y", wsPose.getY());
        camPos.addProperty("z", wsPose.getZ());
        out.add("cameraPos", camPos);

        JsonObject camRot = new JsonObject();
        camRot.addProperty("yaw", wsPose.getYaw());
        camRot.addProperty("pitch", wsPose.getPitch());
        camRot.addProperty("roll", wsPose.getRoll());
        out.add("cameraRot", camRot);

        Project film = null;

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            film = McpToolHelpers.loadFilmOrThrow(args.get("id").getAsString());
        }
        else if (ws.getActiveFilm() != null)
        {
            film = ws.getActiveFilm();
        }
        else
        {
            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

            if (panel != null)
            {
                film = panel.getData();
            }
        }

        if (film != null)
        {
            boolean includeData = args.has("includeData") && !args.get("includeData").isJsonNull() && args.get("includeData").getAsBoolean();
            JsonArray clips = new JsonArray();
            int i = 0;

            for (Clip clip : film.camera.get())
            {
                JsonObject co = new JsonObject();
                co.addProperty("index", i++);
                co.addProperty("type", clip.getClass().getSimpleName());
                co.addProperty("tick", clip.tick.get());
                co.addProperty("duration", clip.duration.get());
                co.addProperty("layer", clip.layer.get());

                if (includeData)
                {
                    co.addProperty("data", DataToString.toString(clip.toData()));
                }

                clips.add(co);
            }

            out.addProperty("filmId", film.getId());
            out.addProperty("totalDuration", film.camera.calculateDuration());
            out.add("clips", clips);
        }

        return out;
    }


    private static JsonObject listOrSearchModels(String query, int limit)
    {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        int capped = limit <= 0 ? 100 : Math.min(500, limit);
        List<String> matches = new ArrayList<>();

        for (String key : BBSModClient.getModels().getAvailableKeys())
        {
            if (q.isEmpty() || key.toLowerCase(Locale.ROOT).contains(q))
            {
                matches.add(key);
            }
        }

        JsonArray arr = new JsonArray();
        int end = Math.min(matches.size(), capped);

        for (int i = 0; i < end; i++)
        {
            arr.add(matches.get(i));
        }

        JsonObject out = new JsonObject();
        out.addProperty("total", matches.size());
        out.addProperty("count", arr.size());
        out.add("models", arr);

        return out;
    }


    public static Character requireReplay(Project film, int replayIndex)
    {
        return McpToolHelpers.requireReplay(film, replayIndex);
    }


    public static UIProjectPanel requireOpenPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        return panel;
    }


    public static UIProjectPanel openFilmInPanel(String filmId)
    {
        return openFilmInPanel(filmId, false);
    }


    public static UIProjectPanel openFilmInPanel(String filmId, boolean newTab)
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        McpToolHelpers.loadFilmOrThrow(filmId);
        dashboard.setPanel(panel);
        panel.tabs.openOrFocus(filmId, newTab);
        panel.syncLanding();

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        return panel;
    }


    public static JsonObject openFilmsInPanel(List<String> ids, String activeId, boolean replaceTabs)
    {
        return openFilmsInPanel(ids, activeId, replaceTabs, "bbs_ui open_dashboard (ids)");
    }


    public static JsonObject openFilmsInPanel(List<String> ids, String activeId, boolean replaceTabs, String authLabel)
    {
        McpWorkspace.assertUserUiAllowed(authLabel, McpAgentManager.isUserControlAllowed());

        List<String> unique = new ArrayList<>();

        for (String filmId : ids)
        {
            if (filmId == null || filmId.isBlank())
            {
                throw new IllegalArgumentException("Every entry in ids must be a non-empty string");
            }

            if (!unique.contains(filmId))
            {
                McpToolHelpers.loadFilmOrThrow(filmId);
                unique.add(filmId);
            }
        }

        if (unique.isEmpty())
        {
            throw new IllegalArgumentException("ids must contain at least one film ID");
        }

        if (activeId != null && !activeId.isBlank() && !unique.contains(activeId))
        {
            throw new IllegalArgumentException("activeId must be included in ids: " + activeId);
        }

        UIDashboard dashboard = BBSModClient.getDashboard();
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        dashboard.setPanel(panel);
        panel.tabs.openMany(unique, activeId, replaceTabs);
        panel.syncLanding();

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        return buildTabsState(panel);
    }


    public static JsonObject captureUserScreen()
    {
        return McpDispatcher.runOnClient(() ->
        {
            McpWorkspace.assertUserUiAllowed("bbs_render screen", McpAgentManager.isUserControlAllowed());
            MinecraftClient mc = MinecraftClient.getInstance();

            try (NativeImage image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer()))
            {
                byte[] png = image.getBytes();
                String b64 = Base64.getEncoder().encodeToString(png);

                return McpProtocol.imageResult(b64, "image/png");
            }
            catch (Exception e)
            {
                throw new RuntimeException("Failed to capture screenshot: " + e.getMessage(), e);
            }
        });
    }


    private static JsonObject handleUiTool(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("settings_get".equals(action))
        {
            return McpDispatcher.runOnMain(() -> BbsCommonTools.getSettings(args));
        }

        if ("settings_set".equals(action))
        {
            return McpDispatcher.runOnMain(() -> BbsCommonTools.setSettings(args));
        }

        return McpDispatcher.runOnClient(() ->
        {
            switch (action)
            {
                case "state":
                    return getUiState();
                case "open_dashboard":
                    return openDashboard(args);
                case "sync":
                    return syncFilmToUiAndWorld(args);
                case "placement":
                    return controlPlacement(args);
                case "thumbnail_cache":
                    return handleThumbnailCache(args);
                case "tabs_list":
                    return listTabs();
                case "tab_switch":
                    return switchTab(args);
                case "tab_close":
                    return closeTab(args);
                default:
                    throw new IllegalArgumentException("Unsupported bbs_ui action: " + action);
            }
        });
    }


    private static JsonObject handleThumbnailCache(JsonObject args)
    {
        String subAction = McpToolHelpers.optionalString(args, "subAction", "stats").toLowerCase(Locale.ROOT);
        boolean cleared = false;
        FormThumbnailCache.CacheStats stats;

        if ("clear".equals(subAction))
        {
            stats = FormThumbnailCache.clearDiskAndMemory();
            cleared = true;
        }
        else if ("stats".equals(subAction))
        {
            stats = FormThumbnailCache.getDiskStats();
        }
        else
        {
            throw new IllegalArgumentException("Unsupported thumbnail_cache subAction: " + subAction + " (expected stats or clear)");
        }

        JsonObject out = new JsonObject();

        out.addProperty("cleared", cleared);
        out.addProperty("files", stats != null ? stats.count : 0);
        out.addProperty("bytes", stats != null ? stats.bytes : 0L);
        out.addProperty("diskCacheEnabled", BBSSettings.thumbnailDiskCache != null && BBSSettings.thumbnailDiskCache.get());

        return out;
    }


    private static JsonObject syncFilmToUiAndWorld(JsonObject args)
    {
        Project film = McpToolHelpers.resolveFilm(args);
        String id = film.getId();
        boolean openUi = McpToolHelpers.optionalBool(args, "openUi", false);

        if (openUi)
        {
            McpWorkspace.assertUserUiAllowed("bbs_ui sync openUi", McpAgentManager.isUserControlAllowed());
            openFilmInPanel(id);
        }

        onFilmMutatedOnClient(id, film);

        JsonObject out = getUiState();
        out.addProperty("syncedFilmId", id);

        return out;
    }


    private static JsonObject getUiState()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        JsonObject out = new JsonObject();
        out.addProperty("currentScreen", mc.currentScreen != null ? mc.currentScreen.getClass().getSimpleName() : "none");
        UIBaseMenu bbsMenu = UIScreen.getCurrentMenu();
        out.addProperty("bbsScreenOpen", bbsMenu != null);

        if (bbsMenu instanceof UIDashboard dashboard && dashboard.getPanels().panel != null)
        {
            out.addProperty("dashboardPanel", dashboard.getPanels().panel.getClass().getSimpleName());

            if (dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
            {
                out.addProperty("dualPreviewEnabled", BBSRendering.isDualPreviewEnabled());

                if (filmPanel.getController() != null)
                {
                    out.addProperty("focusedPane", filmPanel.getController().getFocusedPane());
                    out.add("placement", buildPlacementState(filmPanel.getController().placement));
                }

                out.addProperty("placementEditorOpen", filmPanel.placementEditor != null && filmPanel.placementEditor.isVisible());
                out.addProperty("replayEditorSelected", filmPanel.isReplayEditorSelected());

                if (filmPanel.getData() != null && filmPanel.getController() != null)
                {
                    JsonArray selectedIndices = new JsonArray();
                    List<Character> allReplays = filmPanel.getData().replays.getList();

                    for (Character selectedReplay : filmPanel.getController().getSelectedReplays())
                    {
                        int idx = allReplays.indexOf(selectedReplay);

                        if (idx >= 0)
                        {
                            selectedIndices.add(idx);
                        }
                    }

                    out.add("selectedReplayIndices", selectedIndices);
                }

                if (filmPanel.povEditor != null)
                {
                    out.addProperty("povEditorOpen", filmPanel.povEditor.isVisible());
                    out.addProperty("povSection", filmPanel.povEditor.getActiveSection().name());
                    out.addProperty("directCursorDrag", PovOverlayGizmo.isDirectCursorDragEnabled());
                }
            }
        }

        out.add("aiWorkspace", McpWorkspace.getDefault().buildStatusJson());

        UIDashboard createdDashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel tabsPanel = createdDashboard != null ? createdDashboard.getPanel(UIProjectPanel.class) : null;

        if (tabsPanel != null && tabsPanel.tabs != null)
        {
            JsonObject tabsState = buildTabsState(tabsPanel);

            out.add("openTabs", tabsState.get("openTabs"));
            out.add("activeTabIndex", tabsState.get("activeTabIndex"));
            out.add("activeTabId", tabsState.get("activeTabId"));
        }

        return out;
    }


    private static JsonObject buildTabsState(UIProjectPanel panel)
    {
        JsonObject out = new JsonObject();
        JsonArray arr = new JsonArray();
        List<String> ids = panel.tabs.getTabIds();
        int current = panel.tabs.getCurrentTab();

        for (int i = 0; i < ids.size(); i++)
        {
            JsonObject entry = new JsonObject();

            entry.addProperty("index", i);

            if (ids.get(i) != null)
            {
                entry.addProperty("id", ids.get(i));
            }
            else
            {
                entry.add("id", null);
            }

            entry.addProperty("active", i == current);
            arr.add(entry);
        }

        out.add("openTabs", arr);
        out.addProperty("activeTabIndex", current);

        String activeId = panel.tabs.getCurrentId();

        if (activeId != null)
        {
            out.addProperty("activeTabId", activeId);
        }
        else
        {
            out.add("activeTabId", null);
        }

        return out;
    }


    private static JsonObject listTabs()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel == null || panel.tabs == null)
        {
            JsonObject empty = new JsonObject();

            empty.add("openTabs", new JsonArray());
            empty.addProperty("activeTabIndex", -1);
            empty.add("activeTabId", null);

            return empty;
        }

        return buildTabsState(panel);
    }


    private static int resolveTabIndex(UIProjectPanel panel, JsonObject args)
    {
        if (McpToolHelpers.hasArg(args, "id"))
        {
            String id = args.get("id").getAsString();
            int idx = panel.tabs.findTabById(id);

            if (idx < 0)
            {
                throw new IllegalArgumentException("No open tab found for film id: " + id);
            }

            return idx;
        }

        if (McpToolHelpers.hasArg(args, "index"))
        {
            int idx = args.get("index").getAsInt();

            if (idx < 0 || idx >= panel.tabs.getTabCount())
            {
                throw new IllegalArgumentException("Tab index out of range: " + idx);
            }

            return idx;
        }

        return panel.tabs.getCurrentTab();
    }


    private static JsonObject switchTab(JsonObject args)
    {
        McpWorkspace.assertUserUiAllowed("bbs_ui tab_switch", McpAgentManager.isUserControlAllowed());
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel == null || panel.tabs == null)
        {
            throw new IllegalArgumentException("No UIProjectPanel tabs are open yet");
        }

        int idx = resolveTabIndex(panel, args);

        dashboard.setPanel(panel);
        panel.tabs.switchTab(idx);
        panel.syncLanding();

        return buildTabsState(panel);
    }


    private static JsonObject closeTab(JsonObject args)
    {
        McpWorkspace.assertUserUiAllowed("bbs_ui tab_close", McpAgentManager.isUserControlAllowed());
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIProjectPanel panel = dashboard != null ? dashboard.getPanel(UIProjectPanel.class) : null;

        if (panel == null || panel.tabs == null)
        {
            throw new IllegalArgumentException("No UIProjectPanel tabs are open yet");
        }

        int idx = resolveTabIndex(panel, args);

        panel.tabs.closeTab(idx);
        panel.syncLanding();

        return buildTabsState(panel);
    }


    private static JsonObject openDashboard(JsonObject args)
    {
        McpWorkspace.assertUserUiAllowed("bbs_ui open_dashboard", McpAgentManager.isUserControlAllowed());
        String panelName = McpToolHelpers.optionalString(args, "panel", "").toLowerCase(Locale.ROOT);

        /* Validate multi-tab film arguments before mutating the active dashboard panel. */
        if (args.has("ids") && !args.get("ids").isJsonNull() && ("film".equals(panelName) || panelName.isEmpty()))
        {
            if (!args.get("ids").isJsonArray())
            {
                throw new IllegalArgumentException("ids must be a JSON array of film IDs");
            }

            List<String> ids = new ArrayList<>();

            for (JsonElement element : args.getAsJsonArray("ids"))
            {
                if (element == null || element.isJsonNull() || !element.isJsonPrimitive())
                {
                    throw new IllegalArgumentException("Every entry in ids must be a non-empty string");
                }

                ids.add(element.getAsString());
            }

            String activeId = McpToolHelpers.optionalString(args, "activeId", "");
            boolean replaceTabs = McpToolHelpers.optionalBool(args, "replaceTabs", false);

            openFilmsInPanel(ids, activeId.isEmpty() ? null : activeId, replaceTabs, "bbs_ui open_dashboard (ids)");

            return getUiState();
        }

        UIDashboard dashboard = BBSModClient.getDashboard();

        switch (panelName)
        {
            case "film" -> dashboard.setPanel(dashboard.getPanel(UIProjectPanel.class));
            case "morphing" -> dashboard.setPanel(dashboard.getPanel(UIMorphingPanel.class));
            case "model", "model_blocks", "modelblocks" -> dashboard.setPanel(dashboard.getPanel(UIModelBlockPanel.class));
            case "particles" -> dashboard.setPanel(dashboard.getPanel(UIParticleSchemePanel.class));
            case "model_editor", "modeleditor" -> dashboard.setPanel(dashboard.getPanel(UIModelEditorPanel.class));
            case "textures" -> dashboard.setPanel(dashboard.getPanel(UITextureManagerPanel.class));
            case "audio" -> dashboard.setPanel(dashboard.getPanel(UIAudioEditorPanel.class));
            case "" -> {}
            default -> throw new IllegalArgumentException("Unknown dashboard panel: " + panelName);
        }

        if (McpToolHelpers.hasArg(args, "id") && ("film".equals(panelName) || panelName.isEmpty()))
        {
            openFilmInPanel(args.get("id").getAsString(), McpToolHelpers.optionalBool(args, "newTab", false));
        }
        else if (McpToolHelpers.hasArg(args, "id") && ("model_editor".equals(panelName) || "modeleditor".equals(panelName)))
        {
            UIModelEditorPanel modelPanel = dashboard.getPanel(UIModelEditorPanel.class);

            if (modelPanel != null)
            {
                modelPanel.requestData(args.get("id").getAsString());
            }

            UIScreen.open(dashboard);
        }
        else
        {
            UIScreen.open(dashboard);
        }

        return getUiState();
    }


    private static JsonObject controlPlacement(JsonObject args)
    {
        McpWorkspace.assertUserUiAllowed("bbs_ui placement", McpAgentManager.isUserControlAllowed());
        UIProjectPanel panel = McpToolHelpers.hasArg(args, "id")
            ? openFilmInPanel(args.get("id").getAsString())
            : requireOpenPanel();
        CharacterPlacementTool placement = panel.getController().placement;

        if (McpToolHelpers.hasArg(args, "enabled"))
        {
            if (args.get("enabled").getAsBoolean())
            {
                panel.showPanel(panel.placementEditor);
            }
            else
            {
                panel.exitPlacementEditor();
            }
        }

        if (McpToolHelpers.hasArg(args, "brushMode"))
        {
            PlacementBrush.Shape shape = PlacementBrush.Shape.fromName(args.get("brushMode").getAsString());

            placement.setBrushMode(CharacterPlacementMath.BrushMode.values()[shape.ordinal()]);
        }

        if (McpToolHelpers.hasArg(args, "radius")) placement.setBrushRadius((float) args.get("radius").getAsDouble());
        if (McpToolHelpers.hasArg(args, "count")) placement.setBrushCount(args.get("count").getAsInt());
        if (McpToolHelpers.hasArg(args, "spacing")) placement.setBrushSpacing((float) args.get("spacing").getAsDouble());
        if (McpToolHelpers.hasArg(args, "snapToSurface")) placement.setSnapToSurface(args.get("snapToSurface").getAsBoolean());
        if (McpToolHelpers.optionalBool(args, "reseed", false)) placement.reseedScatter();
        if (McpToolHelpers.hasArg(args, "yaw")) placement.setTargetYaw((float) args.get("yaw").getAsDouble());
        if (McpToolHelpers.hasArg(args, "pitch")) placement.setTargetPitch((float) args.get("pitch").getAsDouble());
        if (McpToolHelpers.hasArg(args, "rotationStep")) placement.setRotationStep((float) args.get("rotationStep").getAsDouble());

        if (McpToolHelpers.hasArg(args, "rotate"))
        {
            String dir = args.get("rotate").getAsString().toLowerCase(Locale.ROOT);

            placement.stepRotate(!"ccw".equals(dir));
        }

        if (McpToolHelpers.optionalBool(args, "faceCamera", false)) placement.faceCamera();
        if (McpToolHelpers.optionalBool(args, "resetOrientation", false)) placement.resetOrientation();
        if (McpToolHelpers.hasArg(args, "placeAtCurrentTick")) placement.setPlaceAtCurrentTick(args.get("placeAtCurrentTick").getAsBoolean());

        if (McpToolHelpers.hasArg(args, "formId") || McpToolHelpers.hasArg(args, "model"))
        {
            Form form = BbsProjectExtraTools.createForm(
                McpToolHelpers.optionalString(args, "formId", "bbs:model"),
                McpToolHelpers.optionalString(args, "model")
            );

            placement.selectForm(form);
            panel.placementEditor.syncSelection();
        }
        else if (McpToolHelpers.hasArg(args, "sourceMode"))
        {
            String mode = args.get("sourceMode").getAsString().toLowerCase(Locale.ROOT);

            if ("clone_replay".equals(mode))
            {
                if (McpToolHelpers.hasArg(args, "cloneReplayIndex"))
                {
                    Character target = requireReplay(panel.getData(), args.get("cloneReplayIndex").getAsInt());

                    panel.replayEditor.setReplay(target);
                }

                placement.selectCloneSelected();
                panel.placementEditor.syncSelection();
            }
            else if ("form".equals(mode))
            {
                placement.selectFormMode();
                panel.placementEditor.syncSelection();
            }
            else
            {
                throw new IllegalArgumentException("Unknown placement sourceMode: " + mode);
            }
        }

        int stampedCount = 0;

        if (McpToolHelpers.optionalBool(args, "stamp", false))
        {
            if (McpToolHelpers.hasArg(args, "x") || McpToolHelpers.hasArg(args, "y") || McpToolHelpers.hasArg(args, "z"))
            {
                Vector3d base = placement.hasTarget() ? placement.getTargetPos() : new Vector3d();
                Vector3d center = new Vector3d(
                    McpToolHelpers.optionalDouble(args, "x", base.x),
                    McpToolHelpers.optionalDouble(args, "y", base.y),
                    McpToolHelpers.optionalDouble(args, "z", base.z)
                );

                stampedCount = placement.stampAt(center);
            }
            else if (placement.stamp())
            {
                stampedCount = placement.getTargetPointCount();
            }

            if (stampedCount > 0 && panel.getData() != null)
            {
                McpToolHelpers.saveFilm(panel.getData().getId(), panel.getData());
            }
        }

        JsonObject out = buildPlacementState(placement);
        out.addProperty("stampedCount", stampedCount);
        out.addProperty("placementEditorOpen", panel.placementEditor.isVisible());

        return out;
    }


    private static JsonObject buildPlacementState(CharacterPlacementTool placement)
    {
        JsonObject obj = new JsonObject();

        obj.addProperty("active", placement.isActive());
        obj.addProperty("sourceMode", placement.getSourceMode().name().toLowerCase(Locale.ROOT));
        obj.addProperty("brushMode", placement.getBrushMode().name().toLowerCase(Locale.ROOT));
        obj.addProperty("radius", placement.getBrushRadius());
        obj.addProperty("count", placement.getBrushCount());
        obj.addProperty("spacing", placement.getBrushSpacing());
        obj.addProperty("snapToSurface", placement.isSnapToSurface());
        obj.addProperty("yaw", placement.getTargetYaw());
        obj.addProperty("pitch", placement.getTargetPitch());
        obj.addProperty("rotationStep", placement.getRotationStep());
        obj.addProperty("placeAtCurrentTick", placement.isPlaceAtCurrentTick());
        obj.addProperty("hasTarget", placement.hasTarget());
        obj.addProperty("targetCount", placement.getTargetPointCount());

        if (placement.hasTarget())
        {
            Vector3d pos = placement.getTargetPos();
            JsonObject target = new JsonObject();

            target.addProperty("x", pos.x);
            target.addProperty("y", pos.y);
            target.addProperty("z", pos.z);
            obj.add("target", target);
        }

        return obj;
    }


    private static JsonObject playbackSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "status | play | pause | stop | seek | restart | world_play | world_stop | world_list",
            "id", "string", "Film ID (optional if a film is currently open)",
            "tick", "integer", "Target tick for seek",
            "target", "string", "auto (default) | ai_workspace | user_ui",
            "withCamera", "boolean", "Drive user camera on world_play (requires mcpAllowUserControl)"
        );
    }


    private static JsonObject uiSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "state | open_dashboard | sync | placement | settings_get | settings_set | thumbnail_cache | tabs_list | tab_switch | tab_close",
            "subAction", "string", "stats | clear (thumbnail_cache)",
            "panel", "string", "Dashboard panel for open_dashboard: film | morphing | model_blocks | particles | model_editor | textures | audio",
            "id", "string", "Optional film ID (sync / open_dashboard film / placement / tab_switch / tab_close)",
            "index", "integer", "0-based tab index (tab_switch / tab_close)",
            "openUi", "boolean", "Open film in UIFilmPanel during sync (requires mcpAllowUserControl)",
            "newTab", "boolean", "Open single film in a new tab instead of replacing the current tab (open_dashboard)",
            "activeId", "string", "Tab ID to focus after opening multiple films (open_dashboard with ids)",
            "replaceTabs", "boolean", "Close existing tabs before opening ids (open_dashboard with ids; default false)",
            "enabled", "boolean", "Enter/exit Placement Editor tab (placement)",
            "brushMode", "string", "single | circle | ring | arc | square | grid | line | spiral | scatter (placement)",
            "radius", "number", "Brush radius in blocks 0.5..32 (placement)",
            "count", "integer", "Brush point count 1..64 (placement)",
            "spacing", "number", "Grid/line spacing 0.5..16 (placement)",
            "snapToSurface", "boolean", "Snap brush points onto terrain below (placement)",
            "reseed", "boolean", "Reseed scatter brush RNG (placement)",
            "yaw", "number", "Fixed placement yaw degrees -180..180 (placement)",
            "pitch", "number", "Fixed placement pitch degrees -90..90 (placement)",
            "rotationStep", "number", "Step rotation angle 1..180 (placement)",
            "rotate", "string", "Step rotate orientation: cw | ccw (placement)",
            "faceCamera", "boolean", "Snap yaw toward viewport camera (placement)",
            "resetOrientation", "boolean", "Reset yaw/pitch to 0 (placement)",
            "placeAtCurrentTick", "boolean", "Key at current cursor tick vs tick 0 (placement)",
            "sourceMode", "string", "form | clone_replay (placement)",
            "cloneReplayIndex", "integer", "Replay index to clone when sourceMode=clone_replay (placement)",
            "formId", "string", "Template formId (placement)",
            "model", "string", "Template model when formId=bbs:model (placement)",
            "x", "number", "Explicit center X for stamp (placement)",
            "y", "number", "Explicit center Y for stamp (placement)",
            "z", "number", "Explicit center Z for stamp (placement)",
            "stamp", "boolean", "Stamp configured brush formation now (placement)",
            "category", "string", "Settings category filter (settings_get / settings_set)",
            "key", "string", "Setting key (settings_set)",
            "value", "string", "Setting value SNBT/string (settings_set)"
        );

        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "ids", "string", "Open multiple films as deduplicated tabs in UIProjectPanel (open_dashboard)");

        return schema;
    }
}
