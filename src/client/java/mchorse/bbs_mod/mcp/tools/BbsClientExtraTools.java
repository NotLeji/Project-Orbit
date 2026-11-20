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
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.LookAtHelper;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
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
            "Start exporting the open (or specified) film to MP4 via BBS VideoRecorder.",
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
            "Set editor camera POV mode (camera, free, orbit, first_person, third_person_back, third_person_front or 0..5).",
            true,
            cameraSetModeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setCameraMode(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_camera_preview",
            "Seek to a tick in CAMERA POV mode and capture a screenshot frame.",
            true,
            cameraPreviewSchema(),
            (args) -> McpDispatcher.runOnClient(() -> previewCameraFrame(args))
        ));

        registry.register(new McpTool(
            "bbs_session_status",
            "Get combined game, open film, camera POV mode, export, and player status in one call.",
            false,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientExtraTools::getSessionStatus).toString())
        ));

        registry.register(new McpTool(
            "bbs_film_export_queue",
            "Start queue export for all open film tabs.",
            true,
            MinecraftServerTools.objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(BbsClientExtraTools::startQueueExport).toString())
        ));

        registry.register(new McpTool(
            "bbs_replay_bake",
            "Bake IK or look-at animation onto keyframes for a replay in the open film.",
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
            "Update form model, color, scale, pose, or properties on a replay in the open film.",
            true,
            formSetSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> setForm(args)).toString())
        ));

        registry.register(new McpTool(
            "bbs_form_duplicate",
            "Duplicate a replay (including a deep copy of its form) in the open film.",
            true,
            duplicateFormSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> duplicateFormReplay(args)).toString())
        ));
    }


    private static JsonObject startExport(JsonObject args)
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            String filmId = args.get("id").getAsString();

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
        }

        if (panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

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

        int startTick = args.has("startTick") && !args.get("startTick").isJsonNull()
            ? args.get("startTick").getAsInt()
            : 0;
        int endTick = args.has("endTick") && !args.get("endTick").isJsonNull()
            ? args.get("endTick").getAsInt()
            : panel.getData().camera.calculateDuration();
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
        out.addProperty("filmId", panel.getData().getId());
        out.addProperty("duration", duration);
        out.addProperty("forcedCameraPov", true);
        out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

        return out;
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
            default -> "unknown";
        };
    }


    private static JsonObject cancelExport()
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        boolean wasExporting = panel.recorder.isExporting();

        if (wasExporting)
        {
            panel.recorder.cancel();
        }

        JsonObject out = new JsonObject();
        out.addProperty("cancelled", wasExporting);

        return out;
    }


    private static JsonObject setCameraMode(JsonObject args)
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        int pov;

        if (!args.has("mode") || args.get("mode").isJsonNull() || !args.get("mode").isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required parameter: mode");
        }

        if (args.get("mode").getAsJsonPrimitive().isNumber())
        {
            pov = args.get("mode").getAsInt();
        }
        else
        {
            String mode = args.get("mode").getAsString().toLowerCase();
            pov = switch (mode)
            {
                case "camera" -> UIFilmController.CAMERA_MODE_CAMERA;
                case "free" -> UIFilmController.CAMERA_MODE_FREE;
                case "orbit" -> UIFilmController.CAMERA_MODE_ORBIT;
                case "first_person" -> UIFilmController.CAMERA_MODE_FIRST_PERSON;
                case "third_person_back" -> UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK;
                case "third_person_front" -> UIFilmController.CAMERA_MODE_THIRD_PERSON_FRONT;
                default -> throw new IllegalArgumentException("Unknown camera mode: " + mode);
            };
        }

        panel.getController().setPov(pov);
        int actual = panel.getController().getPovMode();

        JsonObject out = new JsonObject();
        out.addProperty("povMode", actual);
        out.addProperty("povModeName", povName(actual));

        return out;
    }


    private static JsonObject previewCameraFrame(JsonObject args)
    {
        int tick = MinecraftServerTools.requireInt(args, "tick");
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (args.has("id") && !args.get("id").isJsonNull())
        {
            String filmId = args.get("id").getAsString();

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
        }

        if (UIScreen.getCurrentMenu() != dashboard)
        {
            UIScreen.open(dashboard);
        }

        panel.getController().setPov(UIFilmController.CAMERA_MODE_CAMERA);
        panel.setCursor(tick);

        return BbsClientTools.captureScreenshot();
    }


    private static JsonObject getSessionStatus()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        JsonObject out = new JsonObject();
        out.addProperty("gameRunning", mc.world != null);
        out.addProperty("openFilmId", panel.getData() != null ? panel.getData().getId() : "");
        out.addProperty("cursor", panel.getCursor());
        out.addProperty("playing", panel.isRunning());
        out.addProperty("recording", panel.recorder.isRecording());
        out.addProperty("exporting", panel.recorder.isExporting());

        int pov = panel.getController().getPovMode();
        out.addProperty("povMode", pov);
        out.addProperty("povModeName", povName(pov));
        out.addProperty("hasCameraController", BBSModClient.getCameraController().getCurrent() != null);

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
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        JsonObject out = new JsonObject();
        out.addProperty("recording", panel.recorder.isRecording());
        out.addProperty("exporting", panel.recorder.isExporting());
        out.addProperty("cursor", panel.getCursor());
        out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

        return out;
    }


    private static JsonObject startQueueExport()
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        panel.startQueueExportFromOpenTabs();

        JsonObject out = new JsonObject();
        out.addProperty("triggered", true);
        out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

        return out;
    }


    private static JsonObject bakeReplay(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        String mode = args.has("mode") && !args.get("mode").isJsonNull() ? args.get("mode").getAsString() : "ik";
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        Film film = panel.getData();
        List<Replay> replays = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Replay replay = replays.get(replayIndex);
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

        JsonObject out = new JsonObject();
        out.addProperty("baked", ok);
        out.addProperty("mode", mode);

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
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        List<Replay> replays = panel.getData().replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Form form = replays.get(replayIndex).form.get();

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

        JsonObject out = new JsonObject();
        out.addProperty("updated", true);
        out.addProperty("replayIndex", replayIndex);

        return out;
    }


    private static JsonObject duplicateFormReplay(JsonObject args)
    {
        int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            throw new IllegalStateException("No film open in UIFilmPanel");
        }

        Film film = panel.getData();
        List<Replay> replays = film.replays.getList();

        if (replayIndex < 0 || replayIndex >= replays.size())
        {
            throw new IllegalArgumentException("Invalid replayIndex: " + replayIndex);
        }

        Replay source = replays.get(replayIndex);
        Replay copy = film.replays.addReplay();
        String newReplayId = copy.getId();
        copy.fromData(source.toData());

        if (source.form.get() != null)
        {
            copy.form.set(FormUtils.copy(source.form.get()));
        }

        int newIndex = film.replays.getList().size() - 1;

        JsonObject out = new JsonObject();
        out.addProperty("newReplayIndex", newIndex);
        out.addProperty("replayId", newReplayId);

        return out;
    }


    private static JsonObject exportSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        MinecraftServerTools.addProp(props, "id", "string", "Optional film ID to open before exporting");
        MinecraftServerTools.addProp(props, "width", "integer", "Override video width");
        MinecraftServerTools.addProp(props, "height", "integer", "Override video height");
        MinecraftServerTools.addProp(props, "fps", "integer", "Override video FPS");
        MinecraftServerTools.addProp(props, "startTick", "integer", "Start tick (default 0)");
        MinecraftServerTools.addProp(props, "endTick", "integer", "End tick (default camera duration)");
        MinecraftServerTools.addProp(props, "filename", "string", "Optional output filename format (without extension)");

        return schema;
    }


    private static JsonObject cameraSetModeSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "mode", "string", "camera | free | orbit | first_person | third_person_back | third_person_front");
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
        MinecraftServerTools.addProp(props, "replayIndex", "integer", "Replay index");
        MinecraftServerTools.addProp(props, "model", "string", "Model key for ModelForm");
        MinecraftServerTools.addProp(props, "color", "string", "Hex ARGB/RGB color");
        MinecraftServerTools.addProp(props, "scale", "number", "Uniform scale");
        MinecraftServerTools.addProp(props, "name", "string", "Form display name");
        MinecraftServerTools.addProp(props, "pose", "string", "Serialized Pose MapType");
        MinecraftServerTools.setRequired(schema, "replayIndex");

        return schema;
    }


    private static JsonObject duplicateFormSchema()
    {
        JsonObject schema = MinecraftServerTools.objectSchema();
        MinecraftServerTools.addProp(schema.getAsJsonObject("properties"), "replayIndex", "integer", "Replay index to duplicate");
        MinecraftServerTools.setRequired(schema, "replayIndex");

        return schema;
    }
}
