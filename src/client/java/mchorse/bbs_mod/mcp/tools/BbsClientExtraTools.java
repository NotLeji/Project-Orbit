package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.IKBake;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpOffscreenVideoExporter;
import mchorse.bbs_mod.mcp.vision.McpTextVision;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.LookAtHelper;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Unified client-side BBS MCP export tool and shared client helpers for camera mode,
 * replay baking, offscreen frame preview, and session status.
 */
public class BbsClientExtraTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_export",
            "Unified video export manager: start offscreen or UI MP4 export, trigger queue export, check status, cancel export, or read/write video encoding settings.",
            true,
            exportToolSchema(),
            BbsClientExtraTools::dispatchExport
        ));
    }


    private static JsonObject dispatchExport(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        return McpProtocol.textResult(McpDispatcher.runOnClient(() -> handleExport(action, args)).toString());
    }


    private static JsonObject handleExport(String action, JsonObject args)
    {
        switch (action)
        {
            case "start":
                return startExport(args);
            case "queue":
                return startQueueExport(args);
            case "status":
                return getExportStatus();
            case "cancel":
                return cancelExport();
            case "settings_get":
                return BbsSceneMcpTools.handleVideoSettings(args, "get");
            case "settings_set":
                return BbsSceneMcpTools.handleVideoSettings(args, "set");
            default:
                throw new IllegalArgumentException("Unsupported bbs_export action: " + action);
        }
    }


    private static JsonObject startExport(JsonObject args)
    {
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_export start", McpAgentManager.isUserControlAllowed());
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
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard != null ? dashboard.getPanel(UIFilmPanel.class) : null;
        boolean uiCancelled = panel != null && panel.recorder.isExporting() && McpAgentManager.isUserControlAllowed();

        if (uiCancelled)
        {
            panel.recorder.cancel();
        }

        JsonObject out = new JsonObject();
        out.addProperty("cancelled", offscreenCancelled || uiCancelled);

        return out;
    }


    public static JsonObject setCameraMode(JsonObject args)
    {
        int pov = parseCameraMode(args.get("mode"));
        String modeName = povName(pov);
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai_workspace";

        if ("user_ui".equalsIgnoreCase(target))
        {
            McpWorkspace.assertUserUiAllowed("bbs_camera set_mode", McpAgentManager.isUserControlAllowed());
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


    public static JsonObject previewCameraFrame(JsonObject args)
    {
        int tick = McpToolHelpers.hasArg(args, "tick")
            ? args.get("tick").getAsInt()
            : McpDispatcher.runOnClient(() -> McpWorkspace.getDefault().getCursor());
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
        String format = McpTextVision.parseFormat(args);

        if (!McpTextVision.FORMAT_IMAGE.equals(format))
        {
            int cols = McpTextVision.resolveCols(args);
            int rows = McpTextVision.resolveRows(args);
            double maxDist = args.has("maxDistance") ? args.get("maxDistance").getAsDouble() : 64D;
            JsonObject report = McpDispatcher.runOnClient(() ->
            {
                JsonObject view = McpTextVision.captureWorldView(pose, format, cols, rows, maxDist);
                view.addProperty("tick", tick);

                return view;
            });

            return McpProtocol.textResult(report.toString());
        }

        McpVisionRenderer.CaptureResult capture = McpVisionRenderer.requestCapture(pose);
        String b64 = Base64.getEncoder().encodeToString(capture.pngBytes());

        return McpProtocol.imageWithTextResult(b64, "image/png", capture.metadata().toString());
    }


    public static JsonObject getSessionStatus()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard != null ? dashboard.getPanel(UIFilmPanel.class) : null;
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
        out.addProperty("openFilmId", McpToolHelpers.getFilmBridge() != null ? McpToolHelpers.getFilmBridge().getActiveFilmId() : McpWorkspace.getDefault().getActiveFilmId());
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
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard != null ? dashboard.getPanel(UIFilmPanel.class) : null;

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
            McpWorkspace.assertUserUiAllowed("bbs_export queue", userControlAllowed);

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


    public static JsonObject bakeReplay(Film film, Replay replay, int replayIndex, JsonObject args)
    {
        String mode = McpToolHelpers.optionalString(args, "mode", "ik");

        if ("physics".equalsIgnoreCase(mode))
        {
            return BbsDirectorClientTools.handlePhysicsScene("bake", film, args);
        }

        List<Replay> replays = film.replays.getList();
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

            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIFilmPanel panel = dashboard != null ? dashboard.getPanel(UIFilmPanel.class) : null;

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

        McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();
        out.addProperty("baked", ok);
        out.addProperty("replayIndex", replayIndex);
        out.addProperty("mode", mode);
        out.addProperty("saved", true);

        return out;
    }


    private static JsonObject exportToolSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "start | queue | status | cancel | settings_get | settings_set",
            "id", "string", "Film ID (start/queue; optional if a film is currently open)",
            "target", "string", "ai_workspace (default) | user_ui (start/queue)",
            "startTick", "integer", "Start tick (start, default 0)",
            "endTick", "integer", "End tick (start, default camera duration)",
            "filename", "string", "Output filename template (start)",
            "width", "integer", "Video width (start / settings_set)",
            "height", "integer", "Video height (start / settings_set)",
            "fps", "integer", "Frame rate 10..1000 (start / settings_set)",
            "codec", "string", "h264 | hevc | av1 | vp9 or 0..3 (settings_set)",
            "cqp", "integer", "Quality level 0..51 lower=better (settings_set)",
            "motionBlur", "integer", "Motion blur passes 0..6 (settings_set)",
            "heldFrames", "integer", "Held frames multiplier (settings_set)",
            "delay", "number", "Warmup delay seconds (settings_set)",
            "exportAudio", "boolean", "Export film audio track (settings_set)",
            "exportMinecraftSounds", "boolean", "Export Minecraft world sounds (settings_set)",
            "separateAudioTracks", "boolean", "Separate film/game audio tracks (settings_set)",
            "muteAudioWhileRender", "boolean", "Mute audio while rendering (settings_set)",
            "exportPath", "string", "Custom video export folder path (settings_set)",
            "filenameFormat", "string", "Filename format template (settings_set)",
            "hardwareAcceleration", "boolean", "Enable GPU hardware encoding (settings_set)",
            "gpuVendor", "integer", "0=Auto, 1=NVIDIA, 2=AMD, 3=Intel (settings_set)"
        );
    }
}
