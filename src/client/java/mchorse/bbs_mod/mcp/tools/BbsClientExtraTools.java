package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.IKBake;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpOffscreenVideoExporter;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.LookAtHelper;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Extended client-side BBS MCP tools for video export, replay baking, and form/model editing.
 */
public class BbsClientExtraTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_film_export",
            "Start exporting a film to MP4 offscreen (default ai_workspace) or via UIFilmPanel when target=user_ui and mcpAllowUserControl=true.",
            true,
            exportSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> startExport(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_export_status",
            "Check current video export status and output directory.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientExtraTools::getExportStatus).toString())
        ));

        registry.register(new McpTool(
            "bbs_export_cancel",
            "Cancel an in-progress video export.",
            true,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientExtraTools::cancelExport).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_set_mode",
            "Set camera POV mode on AI workspace (default) or user UI panel when target=user_ui and mcpAllowUserControl=true.",
            true,
            cameraSetModeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setCameraMode(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_preview",
            "Seek AI workspace to a tick in film_camera mode and capture an offscreen frame without touching the user screen.",
            true,
            cameraPreviewSchema(),
            BbsClientExtraTools::previewCameraFrame
        ));

        registry.register(new McpTool(
            "bbs_session_status",
            "Get combined game, AI workspace, AI player, export, and user panel status in one call.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientExtraTools::getSessionStatus).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_export_queue",
            "Start offscreen AI workspace export (default) or open-tab queue export when target=user_ui and mcpAllowUserControl=true.",
            true,
            queueExportSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> startQueueExport(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_bake",
            "Bake IK or look-at animation onto keyframes for a replay in the AI workspace film (or optional film id).",
            true,
            bakeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> bakeReplay(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_model_search",
            "Search available BBS model keys by substring.",
            false,
            searchSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> searchModels(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_set",
            "Update form model, color, scale, pose, or properties on a replay in the AI workspace film (or optional film id).",
            true,
            formSetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setForm(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_duplicate",
            "Duplicate a replay (including a deep copy of its form) in the AI workspace film (or optional film id).",
            true,
            duplicateFormSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> duplicateFormReplay(args)).toString())
        ));
    }


    private static JsonObject startExport(JsonObject args)
    {
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_film_export", McpAgentManager.isUserControlAllowed());
            UIFilmPanel panel = args.has("id") && !args.get("id").isJsonNull()
                ? BbsClientTools.openFilmInPanel(args.get("id").getAsString())
                : BbsClientTools.requireOpenPanel();

            if (panel.recorder.isExporting())
            {
                throw new IllegalStateException("An export is already in progress");
            }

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

            int startTick = args.has("startTick") && !args.get("startTick").isJsonNull() ? args.get("startTick").getAsInt() : 0;
            int endTick = args.has("endTick") && !args.get("endTick").isJsonNull() ? args.get("endTick").getAsInt() : panel.getData().camera.calculateDuration();
            int duration = endTick - startTick;

            if (duration <= 0)
            {
                throw new IllegalStateException("Film camera has 0 duration (no camera clips)");
            }

            int prevPov = panel.getController().getPovMode();
            panel.getController().setPov(UIFilmController.CAMERA_MODE_CAMERA);

            String prevFilenameFormat = BBSSettings.videoExportFilenameFormat.get();

            if (args.has("filename") && !args.get("filename").isJsonNull())
            {
                String cleanName = args.get("filename").getAsString().replace("/", "_").replace("..", "_");
                BBSSettings.videoExportFilenameFormat.set(cleanName);
            }

            panel.recorder.setFinishedListener((cancelled) ->
            {
                panel.getController().setPov(prevPov);
                BBSSettings.videoExportFilenameFormat.set(prevFilenameFormat);
                panel.recorder.setFinishedListener(null);
            });

            panel.setCursor(startTick);
            UIFilmPanel.applyExportSizeToBBS();
            BBSRendering.scheduleAfterNextExportFrame(() ->
            {
                panel.recorder.startRecording(duration, BBSRendering.getTexture().id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
            });

            JsonObject out = new JsonObject();
            out.addProperty("started", true);
            out.addProperty("target", "user_ui");
            out.addProperty("filmId", panel.getData().getId());
            out.addProperty("duration", duration);
            out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

            return out;
        }

        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        int width = args.has("width") && !args.get("width").isJsonNull() ? args.get("width").getAsInt() : BBSSettings.videoWidth.get();
        int height = args.has("height") && !args.get("height").isJsonNull() ? args.get("height").getAsInt() : BBSSettings.videoHeight.get();
        float fps = args.has("fps") && !args.get("fps").isJsonNull() ? args.get("fps").getAsFloat() : BBSSettings.videoFrameRate.get();
        int startTick = args.has("startTick") && !args.get("startTick").isJsonNull() ? args.get("startTick").getAsInt() : 0;
        int endTick = args.has("endTick") && !args.get("endTick").isJsonNull() ? args.get("endTick").getAsInt() : film.camera.calculateDuration();
        String filename = args.has("filename") && !args.get("filename").isJsonNull() ? args.get("filename").getAsString() : "";

        JsonObject res = McpOffscreenVideoExporter.getInstance().startExport(film, startTick, endTick, width, height, fps, filename);
        res.addProperty("started", true);

        return res;
    }


    public static String povName(int pov)
    {
        return switch (pov)
        {
            case UIFilmController.CAMERA_MODE_CAMERA -> "camera";
            case UIFilmController.CAMERA_MODE_FREE -> "free";
            case UIFilmController.CAMERA_MODE_ORBIT -> "orbit";
            case UIFilmController.CAMERA_MODE_FIRST_PERSON -> "first_person";
            case UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK -> "third_person_back";
            case UIFilmController.CAMERA_MODE_THIRD_PERSON_FRONT -> "third_person_front";
            case UIFilmController.CAMERA_MODE_POV -> "pov";
            default -> "unknown";
        };
    }


    public static int parseCameraMode(JsonElement element)
    {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required parameter: mode");
        }

        if (element.getAsJsonPrimitive().isNumber())
        {
            return element.getAsInt();
        }

        String mode = element.getAsString().toLowerCase();

        return switch (mode)
        {
            case "camera" -> UIFilmController.CAMERA_MODE_CAMERA;
            case "free" -> UIFilmController.CAMERA_MODE_FREE;
            case "orbit" -> UIFilmController.CAMERA_MODE_ORBIT;
            case "first_person" -> UIFilmController.CAMERA_MODE_FIRST_PERSON;
            case "third_person_back" -> UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK;
            case "third_person_front" -> UIFilmController.CAMERA_MODE_THIRD_PERSON_FRONT;
            case "pov" -> UIFilmController.CAMERA_MODE_POV;
            default -> throw new IllegalArgumentException("Unknown camera mode: " + mode);
        };
    }


    private static JsonObject cancelExport()
    {
        boolean offscreenCancelled = McpOffscreenVideoExporter.getInstance().cancel();
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        boolean uiCancelled = panel != null && panel.recorder.isExporting() && McpAgentManager.isUserControlAllowed();

        if (uiCancelled)
        {
            panel.recorder.cancel();
        }

        JsonObject out = new JsonObject();
        out.addProperty("cancelled", offscreenCancelled || uiCancelled);

        return out;
    }


    private static JsonObject setCameraMode(JsonObject args)
    {
        int pov = parseCameraMode(args.get("mode"));
        String modeName = povName(pov);
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_camera_set_mode", McpAgentManager.isUserControlAllowed());
            UIFilmPanel panel = BbsClientTools.requireOpenPanel();
            UIFilmController controller = panel.getController();

            if (controller == null)
            {
                throw new IllegalStateException("UIFilmPanel has no active controller");
            }

            int slot;

            if (args.has("slot") && !args.get("slot").isJsonNull())
            {
                slot = args.get("slot").getAsInt() == 1 ? 1 : 0;
                controller.setPaneMode(slot, pov);
            }
            else
            {
                slot = controller.getFocusedPane();
                controller.setPov(pov);
            }

            int actual = controller.getPaneMode(slot);
            JsonObject out = new JsonObject();
            out.addProperty("target", "user_ui");
            out.addProperty("slot", slot);
            out.addProperty("povMode", actual);
            out.addProperty("povModeName", povName(actual));

            return out;
        }

        McpWorkspace ws = McpWorkspace.getDefault();
        String wsMode = "camera".equals(modeName) ? "film_camera" : modeName;
        ws.setCameraMode(wsMode);

        JsonObject out = new JsonObject();
        out.addProperty("target", "ai_workspace");
        out.addProperty("povMode", pov);
        out.addProperty("povModeName", modeName);
        out.addProperty("cameraMode", ws.getCameraMode());

        return out;
    }


    private static JsonObject previewCameraFrame(JsonObject args)
    {
        int tick = MinecraftServerTools.requireInt(args, "tick");
        McpCameraPose pose = McpDispatcher.runOnClient(() ->
        {
            McpWorkspace ws = McpWorkspace.getDefault();
            Film film = ws.resolveOrOpenFilm(args);
            ws.setCameraMode("film_camera");
            ws.seek(tick);

            return McpWorkspace.evaluateFilmCameraPose(
                film, tick, 0F,
                McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT,
                true, false,
                ws.getController() != null ? ws.getController().getEntities() : null
            );
        });
        McpVisionRenderer.CaptureResult capture = McpVisionRenderer.requestCapture(pose);
        String b64 = Base64.getEncoder().encodeToString(capture.pngBytes());

        return McpProtocol.imageWithTextResult(b64, "image/png", capture.metadata().toString());
    }


    private static JsonObject getSessionStatus()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        JsonObject out = new JsonObject();
        out.addProperty("gameRunning", mc.world != null);
        out.add("aiWorkspace", McpWorkspace.getDefault().buildStatusJson());

        if (McpDispatcher.getServer() != null)
        {
            out.add("aiPlayer", McpAiPlayerTools.buildAiPlayerStatus(McpDispatcher.getServer()));
        }

        JsonObject userSummary = new JsonObject();
        userSummary.addProperty("openFilmId", panel != null && panel.getData() != null ? panel.getData().getId() : "");
        userSummary.addProperty("cursor", panel != null ? panel.getCursor() : 0);
        userSummary.addProperty("playing", panel != null && panel.isRunning());
        userSummary.addProperty("recording", panel != null && panel.recorder.isRecording());
        userSummary.addProperty("exporting", panel != null && panel.recorder.isExporting());
        out.add("userPanel", userSummary);
        out.addProperty("openFilmId", McpWorkspace.getDefault().getActiveFilmId());
        out.addProperty("cursor", McpWorkspace.getDefault().getCursor());
        out.addProperty("playing", McpWorkspace.getDefault().isPlaying());
        out.addProperty("hasCameraController", BBSModClient.getCameraController().getCurrent() != null);

        out.add("export", McpOffscreenVideoExporter.getInstance().getStatusJson());

        if (mc.player != null)
        {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", mc.player.getX());
            pos.addProperty("y", mc.player.getY());
            pos.addProperty("z", mc.player.getZ());
            out.add("playerPos", pos);
        }

        return out;
    }


    private static JsonObject getExportStatus()
    {
        JsonObject out = McpOffscreenVideoExporter.getInstance().getStatusJson();
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel != null)
        {
            out.addProperty("userRecording", panel.recorder.isRecording());
            out.addProperty("userExporting", panel.recorder.isExporting());
        }

        return out;
    }


    public static String resolveQueueExportTarget(JsonObject args, boolean userControlAllowed)
    {
        String target = args != null && args.has("target") && !args.get("target").isJsonNull()
            ? args.get("target").getAsString()
            : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_film_export_queue", userControlAllowed);

            return "user_ui";
        }

        return "ai_workspace";
    }


    private static JsonObject startQueueExport(JsonObject args)
    {
        String target = resolveQueueExportTarget(args, McpAgentManager.isUserControlAllowed());

        if ("user_ui".equals(target))
        {
            UIFilmPanel panel = BbsClientTools.requireOpenPanel();
            panel.startQueueExportFromOpenTabs();

            JsonObject out = new JsonObject();
            out.addProperty("triggered", true);
            out.addProperty("target", "user_ui");
            out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

            return out;
        }

        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);

        return McpOffscreenVideoExporter.getInstance().startExport(
            film, 0, Math.max(1, film.camera.calculateDuration()),
            BBSSettings.videoWidth.get(), BBSSettings.videoHeight.get(),
            BBSSettings.videoFrameRate.get(), ""
        );
    }


    private static JsonObject bakeReplay(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String mode = args.has("mode") && !args.get("mode").isJsonNull() ? args.get("mode").getAsString() : "ik";
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        List<Replay> replays = film.replays.getList();
        Replay replay = BbsClientTools.requireReplay(film, replayIndex);
        int start = args.has("start") && !args.get("start").isJsonNull() ? args.get("start").getAsInt() : 0;
        int end = args.has("end") && !args.get("end").isJsonNull() ? args.get("end").getAsInt() : film.camera.calculateDuration();
        int step = args.has("step") && !args.get("step").isJsonNull() ? Math.max(1, args.get("step").getAsInt()) : 1;

        boolean ok;

        if ("look_at".equalsIgnoreCase(mode))
        {
            int targetIndex = args.has("targetReplayIndex") && !args.get("targetReplayIndex").isJsonNull()
                ? args.get("targetReplayIndex").getAsInt()
                : 0;

            if (targetIndex < 0 || targetIndex >= replays.size())
            {
                throw new IllegalArgumentException("Invalid targetReplayIndex: " + targetIndex);
            }

            String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";
            UIFilmPanel panel = null;

            if ("user_ui".equalsIgnoreCase(target))
            {
                McpWorkspace.assertUserUiAllowed("bbs_replay_bake look_at", McpAgentManager.isUserControlAllowed());
                panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
            }

            LookAtHelper.bakeLookAt(panel, replay, replays.get(targetIndex), start, end, step);
            ok = true;
        }
        else
        {
            List<String> tips = new ArrayList<>();

            if (args.has("tips") && args.get("tips").isJsonArray())
            {
                for (JsonElement el : args.getAsJsonArray("tips"))
                {
                    tips.add(el.getAsString());
                }
            }

            boolean disable = !args.has("disable") || args.get("disable").getAsBoolean();
            ok = IKBake.bake(film, replay, tips, start, end, step, disable);
        }

        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("baked", ok);
        out.addProperty("mode", mode);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject searchModels(JsonObject args)
    {
        String query = args.has("query") && !args.get("query").isJsonNull()
            ? args.get("query").getAsString().toLowerCase()
            : "";
        JsonArray arr = new JsonArray();

        for (String key : BBSModClient.getModels().getAvailableKeys())
        {
            if (query.isEmpty() || key.toLowerCase().contains(query))
            {
                arr.add(key);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("models", arr);

        return out;
    }


    private static JsonObject setForm(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Form form = BbsClientTools.requireReplay(film, replayIndex).form.get();

        if (form == null)
        {
            throw new IllegalStateException("Replay has no form");
        }

        if (args.has("name") && !args.get("name").isJsonNull())
        {
            form.name.set(args.get("name").getAsString());
        }

        if (args.has("scale") && !args.get("scale").isJsonNull())
        {
            float s = args.get("scale").getAsFloat();
            Transform t = form.transform.get().copy();
            t.scale.set(s, s, s);
            form.transform.set(t);
        }

        if (args.has("model") && !args.get("model").isJsonNull() && form instanceof ModelForm mf)
        {
            mf.model.set(args.get("model").getAsString());
        }

        if (args.has("color") && !args.get("color").isJsonNull())
        {
            int argb = (int) Long.parseLong(args.get("color").getAsString().replace("#", ""), 16);
            Color c = Color.rgba(argb);

            if (form instanceof ModelForm mf)
            {
                mf.color.set(c);
            }
            else
            {
                form.overlayColor.set(c);
            }
        }

        if (args.has("pose") && !args.get("pose").isJsonNull() && form instanceof ModelForm mf)
        {
            MapType poseMap = DataToString.mapFromString(args.get("pose").getAsString());

            if (poseMap != null)
            {
                mf.pose.preNotify();
                mf.pose.fromData(poseMap);
                mf.pose.postNotify();
            }
        }

        if (args.has("hp") && !args.get("hp").isJsonNull())
        {
            form.hp.set(args.get("hp").getAsFloat());
        }

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : args.getAsJsonObject("properties").entrySet())
            {
                BaseValue prop = form.get(entry.getKey());

                if (prop != null && entry.getValue().isJsonPrimitive())
                {
                    BaseType parsed = DataToString.fromString(entry.getValue().getAsString());

                    if (parsed != null)
                    {
                        prop.preNotify();
                        prop.fromData(parsed);
                        prop.postNotify();
                    }
                }
            }
        }

        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("updated", true);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject duplicateFormReplay(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        Film film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Replay source = BbsClientTools.requireReplay(film, replayIndex);
        Replay copy = film.replays.addReplay();
        String newReplayId = copy.getId();
        copy.fromData(source.toData());

        if (source.form.get() != null)
        {
            copy.form.set(FormUtils.copy(source.form.get()));
        }

        int newIndex = film.replays.getList().size() - 1;
        BbsCommonTools.saveFilmToDiskAndBridge(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("newReplayIndex", newIndex);
        out.addProperty("replayId", newReplayId);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject exportSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID to open before exporting");
        MinecraftServerTools.addProp(props, "target", "string", "ai_workspace (default) | user_ui");
        MinecraftServerTools.addProp(props, "width", "integer", "Override video width");
        MinecraftServerTools.addProp(props, "height", "integer", "Override video height");
        MinecraftServerTools.addProp(props, "fps", "integer", "Override video FPS");
        MinecraftServerTools.addProp(props, "startTick", "integer", "Start tick (default 0)");
        MinecraftServerTools.addProp(props, "endTick", "integer", "End tick (default camera duration)");
        MinecraftServerTools.addProp(props, "filename", "string", "Optional output filename format (without extension)");

        return schema;
    }


    private static JsonObject queueExportSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID for AI workspace export");
        MinecraftServerTools.addProp(props, "target", "string", "ai_workspace (default) | user_ui");

        return schema;
    }


    private static JsonObject cameraSetModeSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "mode", "string", "camera | free | orbit | first_person | third_person_back | third_person_front | pov");
        MinecraftServerTools.addProp(props, "slot", "integer", "Optional dual-preview pane slot (0 = Pane 1, 1 = Pane 2); defaults to focused pane");
        MinecraftServerTools.addProp(props, "target", "string", "ai_workspace (default) | user_ui");
        MinecraftServerTools.setRequired(schema, "mode");

        return schema;
    }


    private static JsonObject cameraPreviewSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "tick", "integer", "Tick to preview");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID");
        MinecraftServerTools.setRequired(schema, "tick");

        return schema;
    }


    private static JsonObject bakeSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "target", "string", "ai_workspace (default) | user_ui");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "mode", "string", "ik | look_at (default ik)");
        MinecraftServerTools.addProp(props, "targetReplayIndex", "integer", "Target replay index for look_at");
        MinecraftServerTools.addProp(props, "start", "integer", "Start tick");
        MinecraftServerTools.addProp(props, "end", "integer", "End tick");
        MinecraftServerTools.addProp(props, "step", "integer", "Tick step (default 1)");
        MinecraftServerTools.setRequired(schema, "replayIndex");

        return schema;
    }


    private static JsonObject searchSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "query", "string", "Substring filter");

        return schema;
    }


    private static JsonObject formSetSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "model", "string", "Model key for ModelForm");
        MinecraftServerTools.addProp(props, "color", "string", "Hex ARGB/RGB color");
        MinecraftServerTools.addProp(props, "scale", "number", "Uniform scale");
        MinecraftServerTools.addProp(props, "name", "string", "Form display name");
        MinecraftServerTools.addProp(props, "hp", "number", "Form max HP (1..1024)");
        MinecraftServerTools.addProp(props, "pose", "string", "Serialized Pose MapType");

        JsonObject extraProps = new JsonObject();

        extraProps.addProperty("type", "object");
        extraProps.addProperty("description", "Optional map of arbitrary form BaseValue property keys to SNBT values");
        props.add("properties", extraProps);
        MinecraftServerTools.setRequired(schema, "replayIndex");

        return schema;
    }


    private static JsonObject duplicateFormSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID (defaults to active AI workspace film)");
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index to duplicate");
        MinecraftServerTools.setRequired(schema, "replayIndex");

        return schema;
    }
}
