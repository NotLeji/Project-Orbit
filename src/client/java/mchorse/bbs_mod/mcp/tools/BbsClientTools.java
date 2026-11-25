package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.physics.client.scene.FilmScenes;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.pov.PovOverlayGizmo;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.util.Base64;
import java.util.List;

/**
 * Client-side BBS MCP tools for playback, camera, forms, UI, and screenshots.
 */
public class BbsClientTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_playback",
            "Control active AI workspace film (or user UI UIFilmPanel when target=user_ui and mcpAllowUserControl=true).",
            true,
            playbackSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> controlPlayback(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_get",
            "Inspect active AI workspace Camera state and camera clips (or specified film id).",
            false,
            cameraGetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> getCameraState(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_set_clip",
            "Update an existing camera clip's properties in the active AI workspace film (or optional film id) by clip index.",
            true,
            cameraSetClipSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setCameraClip(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_list_models",
            "List available model keys in ModelManager.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientTools::listModels).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_inspect",
            "Inspect a replay's form in the active AI workspace film (or optional film id).",
            false,
            replayIndexSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> inspectForm(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_set_property",
            "Update a form property on a replay in the active AI workspace film (or optional film id).",
            true,
            formSetPropSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setFormProperty(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_screenshot",
            "Capture an offscreen AI vision PNG (or user screen if target=user_screen and mcpAllowUserControl is true).",
            false,
            MinecraftServerTools.schema(new String[] {}, "target", "string", "ai_workspace (default) | user_screen"),
            BbsClientTools::captureScreenshot
        ));

        registry.register(new McpTool(
            "bbs_ui_state",
            "Inspect the currently open Minecraft/BBS UI screen and dashboard panel.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientTools::getUiState).toString())
        ));

        registry.register(new McpTool(
            "bbs_ui_open_dashboard",
            "Open the BBS dashboard (optionally switching to a panel: film, model, morphing).",
            true,
            openDashboardSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> openDashboard(args)).toString())
        ));

        BbsCommonTools.setFilmBridge(new BbsCommonTools.FilmBridge()
        {
            @Override
            public Film getOpenFilm(String id)
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null && !mc.isOnThread())
                {
                    return McpDispatcher.runOnClient(() -> getOpenFilmOnClient(id));
                }

                return getOpenFilmOnClient(id);
            }


            @Override
            public void onFilmMutated(String id, Film film)
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null && !mc.isOnThread())
                {
                    mc.execute(() -> onFilmMutatedOnClient(id, film));

                    return;
                }

                onFilmMutatedOnClient(id, film);
            }
        });

        BbsClientExtraTools.register(registry);
        BbsDirectorClientTools.register(registry);
    }


    private static Film getOpenFilmOnClient(String id)
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
        {
            return panel.getData();
        }

        return null;
    }


    private static void onFilmMutatedOnClient(String id, Film film)
    {
        McpWorkspace.getDefault().onFilmMutated(id, film);

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
        {
            if (film != panel.getData())
            {
                int savedCursor = panel.getCursor();
                int savedPov = panel.getController() != null ? panel.getController().getPovMode() : 0;
                panel.fill(film);
                panel.setCursor(savedCursor);

                if (panel.getController() != null)
                {
                    panel.getController().setPov(savedPov);
                }
            }
            else
            {
                panel.cameraEditor.setClips(film.camera);
                panel.replayEditor.setFilm(film);
            }

            if (panel.getController() != null && panel.getController().editorController != null)
            {
                FilmScenes.onShutdown(panel.getController().editorController);
            }

            if (panel.isVisible())
            {
                panel.preview.syncFromFilm(film);
            }
        }
    }


    private static JsonObject controlPlayback(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_film_playback", McpAgentManager.isUserControlAllowed());

            UIDashboard dashboard = BBSModClient.getDashboard();
            UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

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

            if ("open".equals(action))
            {
                panel = openFilmInPanel(MinecraftServerTools.requireString(args, "id"));
            }
            else
            {
                panel = requireOpenPanel();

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

        McpWorkspace ws = McpWorkspace.getDefault();

        if ("open".equals(action))
        {
            ws.openFilm(MinecraftServerTools.requireString(args, "id"));
        }
        else if ("play".equals(action))
        {
            ws.resolveOrOpenFilm(args);
            ws.play();
        }
        else if ("pause".equals(action))
        {
            ws.pause();
        }
        else if ("stop".equals(action))
        {
            ws.pause();
            ws.seek(0);
        }
        else if ("seek".equals(action))
        {
            if (args.has("id") && !args.get("id").isJsonNull())
            {
                ws.resolveOrOpenFilm(args);
            }

            ws.seek(MinecraftServerTools.requireInt(args, "tick"));
        }
        else if ("restart".equals(action))
        {
            ws.seek(0);

            if (ws.getController() != null)
            {
                ws.getController().createEntities();
                ws.getController().seek(0, 0F);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("target", "ai_workspace");
        out.addProperty("running", ws.isPlaying());
        out.addProperty("cursor", ws.getCursor());
        out.addProperty("filmId", ws.getActiveFilmId());

        return out;
    }


    private static JsonObject getCameraState(JsonObject args)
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

        Film film = null;

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            film = BbsCommonTools.loadFilmOrThrow(args.get("id").getAsString());
        }
        else if (ws.getActiveFilm() != null)
        {
            film = ws.getActiveFilm();
        }
        else
        {
            UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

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


    private static JsonObject setCameraClip(JsonObject args)
    {
        int index = MinecraftServerTools.requireInt(args, "index");
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        List<Clip> clips = film.camera.get();

        if (index < 0 || index >= clips.size())
        {
            throw new IllegalArgumentException("Invalid clip index: " + index);
        }

        Clip clip = clips.get(index);

        if (args.has("tick") && !args.get("tick").isJsonNull())
        {
            clip.tick.set(args.get("tick").getAsInt());
        }

        if (args.has("duration") && !args.get("duration").isJsonNull())
        {
            clip.duration.set(args.get("duration").getAsInt());
        }

        if (args.has("layer") && !args.get("layer").isJsonNull())
        {
            clip.layer.set(args.get("layer").getAsInt());
        }

        BbsPovMcpTools.applyClipArgs(clip, args);
        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("index", index);
        out.addProperty("tick", clip.tick.get());
        out.addProperty("duration", clip.duration.get());
        out.addProperty("layer", clip.layer.get());
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject listModels()
    {
        JsonArray arr = new JsonArray();

        for (String key : BBSModClient.getModels().getAvailableKeys())
        {
            arr.add(key);
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("models", arr);

        return out;
    }


    private static JsonObject inspectForm(JsonObject args)
    {
        int replayIndex = args.has("replayIndex") && !args.get("replayIndex").isJsonNull()
            ? args.get("replayIndex").getAsInt()
            : 0;
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Form form = requireReplay(film, replayIndex).form.get();
        JsonObject out = new JsonObject();
        out.addProperty("filmId", film.getId());
        out.addProperty("replayIndex", replayIndex);

        if (form != null)
        {
            out.addProperty("formId", form.getFormId());
            out.addProperty("data", DataToString.toString(FormUtils.toData(form), true));
        }

        return out;
    }


    private static JsonObject setFormProperty(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String key = MinecraftServerTools.requireString(args, "property");
        String rawValue = MinecraftServerTools.requireString(args, "value");
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Form form = requireReplay(film, replayIndex).form.get();

        if (form == null)
        {
            throw new IllegalStateException("Replay has no form");
        }

        BaseValue prop = form.get(key);

        if (prop == null)
        {
            throw new IllegalArgumentException("Unknown form property: " + key);
        }

        prop.preNotify();

        if (prop instanceof ValueString vs)
        {
            vs.set(rawValue);
        }
        else
        {
            BaseType parsed = DataToString.fromString(rawValue);

            if (parsed == null)
            {
                if (prop.toData() instanceof StringType)
                {
                    parsed = new StringType(rawValue);
                }
                else
                {
                    throw new IllegalArgumentException("Invalid value syntax for property: " + key);
                }
            }

            prop.fromData(parsed);
        }

        prop.postNotify();
        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("updated", true);
        out.addProperty("property", key);
        out.addProperty("saved", true);

        return out;
    }


    public static Replay requireReplay(Film film, int replayIndex)
    {
        List<Replay> replays = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        return replays.get(replayIndex);
    }


    public static UIFilmPanel requireOpenPanel()
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        return panel;
    }


    public static UIFilmPanel openFilmInPanel(String filmId)
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (panel.getData() == null || !filmId.equals(panel.getData().getId()))
        {
            Film film = BBSMod.getFilms().load(filmId);

            if (film == null)
            {
                throw new IllegalArgumentException("Film not found: " + filmId);
            }

            dashboard.setPanel(panel);
            panel.fill(film);
        }
        else
        {
            dashboard.setPanel(panel);
        }

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        return panel;
    }


    public static JsonObject captureScreenshot(JsonObject args)
    {
        String target = args != null && args.has("target") && !args.get("target").isJsonNull()
            ? args.get("target").getAsString()
            : "ai_workspace";

        if ("user_screen".equalsIgnoreCase(target))
        {
            return McpDispatcher.runOnClient(() ->
            {
                McpWorkspace.assertUserUiAllowed("bbs_screenshot user_screen", McpAgentManager.isUserControlAllowed());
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

        McpCameraPose pose = McpDispatcher.runOnClient(() ->
            McpWorkspace.getDefault().getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT)
        );
        McpVisionRenderer.CaptureResult capture = McpVisionRenderer.requestCapture(pose);
        String b64 = Base64.getEncoder().encodeToString(capture.pngBytes());

        return McpProtocol.imageWithTextResult(b64, "image/png", capture.metadata().toString());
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

            if (dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
            {
                out.addProperty("dualPreviewEnabled", BBSRendering.isDualPreviewEnabled());

                if (filmPanel.getController() != null)
                {
                    out.addProperty("focusedPane", filmPanel.getController().getFocusedPane());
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

        return out;
    }


    private static JsonObject openDashboard(JsonObject args)
    {
        McpWorkspace.assertUserUiAllowed("bbs_ui_open_dashboard", McpAgentManager.isUserControlAllowed());
        UIDashboard dashboard = BBSModClient.getDashboard();
        String panelName = args.has("panel") && !args.get("panel").isJsonNull() ? args.get("panel").getAsString() : "";

        if ("film".equalsIgnoreCase(panelName))
        {
            dashboard.setPanel(dashboard.getPanel(UIFilmPanel.class));
        }
        else if ("model".equalsIgnoreCase(panelName))
        {
            dashboard.setPanel(dashboard.getPanel(UIModelBlockPanel.class));
        }
        else if ("morphing".equalsIgnoreCase(panelName))
        {
            dashboard.setPanel(dashboard.getPanel(UIMorphingPanel.class));
        }

        UIScreen.open(dashboard);

        return getUiState();
    }


    private static JsonObject playbackSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "action", "string", "play | pause | stop | seek | restart | open | status");
        MinecraftServerTools.addProp(props, "tick", "integer", "Target tick for seek");
        MinecraftServerTools.addProp(props, "id", "string", "Film ID for open / play / seek");
        MinecraftServerTools.addProp(props, "target", "string", "ai_workspace (default) | user_ui");
        MinecraftServerTools.setRequired(schema, "action");

        return schema;
    }


    private static JsonObject cameraGetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "includeData", "boolean", "Include serialized clip properties/data");

        return schema;
    }


    private static JsonObject cameraSetClipSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "index", "integer", "Clip index");
        MinecraftServerTools.addProp(props, "tick", "integer", "Start tick");
        MinecraftServerTools.addProp(props, "duration", "integer", "Duration in ticks");
        MinecraftServerTools.addProp(props, "layer", "integer", "Track layer");
        MinecraftServerTools.addProp(props, "enabled", "boolean", "Enabled flag");
        MinecraftServerTools.addProp(props, "data", "string", "Optional SNBT/JSON clip data");

        JsonObject extraProps = new JsonObject();

        extraProps.addProperty("type", "object");
        extraProps.addProperty("description", "Optional map of clip property keys to values (e.g. PovClip hud_game_mode, death_message, cursor_x, cursor_y, hud_scale, gui_scale)");
        props.add("properties", extraProps);
        MinecraftServerTools.setRequired(schema, "index");

        return schema;
    }


    private static JsonObject replayIndexSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index (default 0)");

        return schema;
    }


    private static JsonObject formSetPropSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "property", "string", "Property key");
        MinecraftServerTools.addProp(props, "value", "string", "Serialized value");
        MinecraftServerTools.setRequired(schema, "replayIndex", "property", "value");

        return schema;
    }


    private static JsonObject openDashboardSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "panel", "string", "Optional panel: film | model | morphing");

        return schema;
    }
}
