package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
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
import mchorse.bbs_mod.utils.MathUtils;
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
            "Control active UIFilmPanel playback (play, pause, stop, seek, open).",
            true,
            playbackSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> controlPlayback(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_get",
            "Inspect active CameraController state and camera clips (from open film or optional film id).",
            false,
            cameraGetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> getCameraState(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_set_clip",
            "Update an existing camera clip's properties in the open film by clip index.",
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
            "Inspect a replay's form in the currently open film.",
            false,
            replayIndexSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> inspectForm(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_set_property",
            "Update a form property on a replay in the currently open film.",
            true,
            formSetPropSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setFormProperty(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_screenshot",
            "Capture the current Minecraft/BBS framebuffer as a PNG image.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpDispatcher.runOnClient(BbsClientTools::captureScreenshot)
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
                UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

                if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
                {
                    return panel.getData();
                }

                return null;
            }


            @Override
            public void onFilmMutated(String id, Film film)
            {
                UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

                if (panel != null && panel.getData() != null && id.equals(panel.getData().getId()))
                {
                    if (film != panel.getData())
                    {
                        panel.fill(film);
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
        });

        BbsClientExtraTools.register(registry);
        BbsDirectorClientTools.register(registry);
    }


    private static JsonObject controlPlayback(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if ("open".equals(action))
        {
            openFilmInPanel(MinecraftServerTools.requireString(args, "id"));
        }
        else if ("play".equals(action) && !panel.isRunning())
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

        JsonObject out = new JsonObject();
        out.addProperty("running", panel.isRunning());
        out.addProperty("cursor", panel.getCursor());

        if (panel.getData() != null)
        {
            out.addProperty("filmId", panel.getData().getId());
        }

        return out;
    }


    private static JsonObject getCameraState(JsonObject args)
    {
        CameraController controller = BBSModClient.getCameraController();
        JsonObject out = new JsonObject();
        out.addProperty("hasController", controller.getCurrent() != null);
        out.addProperty("fov", MathUtils.toDeg(controller.camera.fov));

        JsonObject camPos = new JsonObject();
        camPos.addProperty("x", controller.camera.position.x);
        camPos.addProperty("y", controller.camera.position.y);
        camPos.addProperty("z", controller.camera.position.z);
        out.add("cameraPos", camPos);

        JsonObject camRot = new JsonObject();
        camRot.addProperty("yaw", controller.getYaw());
        camRot.addProperty("pitch", controller.getPitch());
        camRot.addProperty("roll", controller.getRoll());
        out.add("cameraRot", camRot);

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel != null && panel.getController() != null)
        {
            int pov = panel.getController().getPovMode();
            int pane2 = panel.getController().getPaneMode(1);
            out.addProperty("povMode", pov);
            out.addProperty("povModeName", BbsClientExtraTools.povName(pov));
            out.addProperty("dualPreviewEnabled", BBSRendering.isDualPreviewEnabled());
            out.addProperty("focusedPane", panel.getController().getFocusedPane());
            out.addProperty("pane2Mode", pane2);
            out.addProperty("pane2ModeName", BbsClientExtraTools.povName(pane2));
        }

        Film film = null;

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            film = BbsCommonTools.loadFilmOrThrow(args.get("id").getAsString());
        }
        else if (panel != null)
        {
            film = panel.getData();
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
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        List<Clip> clips = panel.getData().camera.get();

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

        JsonObject out = new JsonObject();
        out.addProperty("index", index);
        out.addProperty("tick", clip.tick.get());
        out.addProperty("duration", clip.duration.get());
        out.addProperty("layer", clip.layer.get());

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
        Form form = requireOpenReplay(replayIndex).form.get();
        JsonObject out = new JsonObject();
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
        Form form = requireOpenReplay(replayIndex).form.get();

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

        JsonObject out = new JsonObject();
        out.addProperty("updated", true);
        out.addProperty("property", key);

        return out;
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


    public static Replay requireOpenReplay(int replayIndex)
    {
        UIFilmPanel panel = requireOpenPanel();
        List<Replay> replays = panel.getData().replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        return replays.get(replayIndex);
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


    public static JsonObject captureScreenshot()
    {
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

        return out;
    }


    private static JsonObject openDashboard(JsonObject args)
    {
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
        MinecraftServerTools.addProp(props, "id", "string", "Film ID for open");
        MinecraftServerTools.setRequired(schema, "action");

        return schema;
    }


    private static JsonObject cameraGetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to open film)");
        MinecraftServerTools.addProp(props, "includeData", "boolean", "Include serialized clip properties/data");

        return schema;
    }


    private static JsonObject cameraSetClipSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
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
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "replayIndex", "integer", "Replay index (default 0)");

        return schema;
    }


    private static JsonObject formSetPropSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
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
