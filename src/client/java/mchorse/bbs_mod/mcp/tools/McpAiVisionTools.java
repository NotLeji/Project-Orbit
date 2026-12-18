package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpSightQuery;
import mchorse.bbs_mod.mcp.vision.McpStudioPreviewRenderer;
import mchorse.bbs_mod.mcp.vision.McpTextVision;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

/**
 * Unified client-side MCP tool for offscreen camera rendering, storyboards, AI vision, user screen capture, and spatial sight queries.
 */
public class McpAiVisionTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_render",
            "Unified render & perception tool: capture an offscreen film camera frame (frame), stitch a multi-tick contact sheet (storyboard), capture AI vision (vision), render isolated studio form/model previews (form_preview, model_preview), take a user screenshot (screen), or query block/entity sight rays (sight). Supports format=image (default PNG) or pure-CPU format=text|ascii|emoji|hybrid for non-vision AI models.",
            false,
            renderSchema(),
            McpAiVisionTools::handleRender
        ));
    }


    private static JsonObject handleRender(JsonObject args)
    {
        String action = McpToolHelpers.optionalString(args, "action", "vision").toLowerCase(Locale.ROOT);

        switch (action)
        {
            case "frame":
                return BbsClientExtraTools.previewCameraFrame(args);
            case "storyboard":
                return BbsDirectorClientTools.captureStoryboard(args);
            case "vision":
                return handleVision(args);
            case "form_preview":
                return McpStudioPreviewRenderer.handleFormPreview(args);
            case "model_preview":
                return McpStudioPreviewRenderer.handleModelPreview(args);
            case "screen":
                return BbsClientTools.captureUserScreen();
            case "sight":
                return handleSight(args);
            default:
                throw new IllegalArgumentException("Unsupported bbs_render action: " + action);
        }
    }


    public static McpCameraPose buildPoseFromArgs(JsonObject args)
    {
        String source = args.has("source") && !args.get("source").isJsonNull()
            ? args.get("source").getAsString().toLowerCase()
            : "ai_eye";

        double x = args.has("x") ? args.get("x").getAsDouble() : 0D;
        double y = args.has("y") ? args.get("y").getAsDouble() : 64D;
        double z = args.has("z") ? args.get("z").getAsDouble() : 0D;
        float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : 0F;
        float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : 0F;

        if ("ai_eye".equals(source))
        {
            MinecraftServer server = McpDispatcher.getServer();

            if (server != null)
            {
                double[] eyeState = McpDispatcher.runOnServer(() ->
                {
                    McpAgentPlayer agent = McpAgentManager.getInstance().getOrSpawnAgent(server);

                    return new double[] {
                        agent.getX(),
                        agent.getEyeY(),
                        agent.getZ(),
                        agent.getYaw(),
                        agent.getPitch()
                    };
                });
                x = args.has("x") ? x : eyeState[0];
                y = args.has("y") ? y : eyeState[1];
                z = args.has("z") ? z : eyeState[2];
                yaw = args.has("yaw") ? yaw : (float) eyeState[3];
                pitch = args.has("pitch") ? pitch : (float) eyeState[4];
            }
        }
        else if ("free".equals(source) && !args.has("x"))
        {
            double[] freePos = McpDispatcher.runOnClient(() ->
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null && mc.player != null)
                {
                    return new double[] {
                        mc.player.getX(),
                        mc.player.getEyeY(),
                        mc.player.getZ(),
                        mc.player.getYaw(),
                        mc.player.getPitch()
                    };
                }

                return null;
            });

            if (freePos != null)
            {
                x = freePos[0];
                y = freePos[1];
                z = freePos[2];
                yaw = args.has("yaw") ? yaw : (float) freePos[3];
                pitch = args.has("pitch") ? pitch : (float) freePos[4];
            }
        }

        float roll = args.has("roll") ? args.get("roll").getAsFloat() : 0F;
        float fov = args.has("fov") ? args.get("fov").getAsFloat() : McpCameraPose.DEFAULT_FOV;
        int width = args.has("width") ? args.get("width").getAsInt() : McpCameraPose.DEFAULT_WIDTH;
        int height = args.has("height") ? args.get("height").getAsInt() : McpCameraPose.DEFAULT_HEIGHT;
        String filmId = McpToolHelpers.optionalString(args, "filmId");

        if (filmId == null || filmId.isEmpty())
        {
            filmId = McpToolHelpers.optionalString(args, "id", "");
        }

        int tick = McpToolHelpers.hasArg(args, "tick") ? args.get("tick").getAsInt() : -1;
        boolean includeAiFilm = !args.has("includeAiFilm") || args.get("includeAiFilm").getAsBoolean();
        boolean hideAiAvatar = args.has("hideAiAvatar") ? args.get("hideAiAvatar").getAsBoolean() : "ai_eye".equals(source);

        return new McpCameraPose(
            x, y, z, yaw, pitch, roll, fov, width, height,
            source, filmId, tick, includeAiFilm, hideAiAvatar, true
        );
    }


    private static JsonObject handleVision(JsonObject args)
    {
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("bbs_render:vision");
        McpCameraPose pose = buildPoseFromArgs(args);
        String format = McpTextVision.parseFormat(args);

        if (!McpTextVision.FORMAT_IMAGE.equals(format))
        {
            int cols = McpTextVision.resolveCols(args);
            int rows = McpTextVision.resolveRows(args);
            double maxDist = args.has("maxDistance") ? args.get("maxDistance").getAsDouble() : 64D;
            JsonObject report = McpDispatcher.runOnClient(() ->
            {
                McpCameraPose resolved = McpVisionRenderer.resolvePoseWithHook(pose);

                return McpTextVision.captureWorldView(resolved, format, cols, rows, maxDist);
            });

            return McpProtocol.textResult(report.toString());
        }

        McpVisionRenderer.CaptureResult capture = McpVisionRenderer.requestCapture(pose);
        JsonObject meta = capture.metadata();

        if (args.has("savePath") && !args.get("savePath").isJsonNull() && !args.get("savePath").getAsString().isEmpty())
        {
            Path saved = writeSafePng(args.get("savePath").getAsString(), capture.pngBytes());
            meta.addProperty("savedPath", saved.toString());
        }

        String b64 = Base64.getEncoder().encodeToString(capture.pngBytes());

        return McpProtocol.imageWithTextResult(b64, "image/png", meta.toString());
    }


    private static JsonObject handleSight(JsonObject args)
    {
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("bbs_render:sight");
        McpCameraPose rawPose = buildPoseFromArgs(args);
        double maxDist = args.has("maxDistance") ? args.get("maxDistance").getAsDouble() : 64D;
        JsonObject report = McpDispatcher.runOnClient(() ->
        {
            McpCameraPose resolved = McpVisionRenderer.resolvePoseWithHook(rawPose);

            return McpSightQuery.querySight(resolved, maxDist);
        });

        return McpProtocol.textResult(report.toString());
    }


    private static Path writeSafePng(String rawPath, byte[] png)
    {
        try
        {
            Path resolved = McpToolHelpers.resolveGameSafePath(rawPath);

            if (resolved.getParent() != null)
            {
                Files.createDirectories(resolved.getParent());
            }

            Files.write(resolved, png);

            return resolved;
        }
        catch (IllegalArgumentException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new RuntimeException("Failed to write vision PNG: " + e.getMessage(), e);
        }
    }


    private static JsonObject renderSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "frame | storyboard | vision | form_preview | model_preview | screen | sight",
            "id", "string", "Film ID (frame, storyboard, vision/sight film_camera, form_preview)",
            "filmId", "string", "Alias for id",
            "source", "string", "ai_eye | free | film_camera | orbit (vision/sight, default ai_eye)",
            "replayIndex", "integer", "Replay index for form_preview (default 0)",
            "formPath", "string", "Optional BodyPart formPath for form_preview",
            "formData", "string", "Optional raw SNBT formData for form_preview",
            "model", "string", "Model key for model_preview or form_preview",
            "animation", "string", "Optional animation clip name to evaluate in model_preview",
            "angle", "string", "Studio preview preset: three_quarter | front | back | left | right | top | bottom | sheet",
            "focusBone", "string", "Optional bone name to frame in form_preview/model_preview",
            "showPivots", "boolean", "Render bone/pivot XYZ gizmo axes in studio preview (default false)",
            "showWireframe", "boolean", "Render cube wireframe outlines in studio preview (default false)",
            "showBounds", "boolean", "Render overall bounding box in studio preview (default false)",
            "tick", "integer", "Film/animation tick (frame, vision/sight, form_preview, model_preview)",
            "start", "integer", "Storyboard start tick when ticks omitted (default 0)",
            "end", "integer", "Storyboard end tick when ticks omitted (default 60)",
            "step", "integer", "Storyboard step ticks when ticks omitted (default 15)",
            "cameraPov", "boolean", "Use film camera POV for storyboard (default true)",
            "cellWidth", "integer", "Storyboard contact-sheet cell width 120..640 (default 320)",
            "x", "number", "Camera X override (vision/sight)",
            "y", "number", "Camera Y override (vision/sight)",
            "z", "number", "Camera Z override (vision/sight)",
            "yaw", "number", "Camera yaw override (vision/sight)",
            "pitch", "number", "Camera pitch override (vision/sight)",
            "roll", "number", "Camera roll override (vision/sight)",
            "fov", "number", "Field of view degrees 10..150 (vision/sight)",
            "width", "integer", "Image/viewport width 160..1920 (default 854)",
            "height", "integer", "Image/viewport height 90..1080 (default 480)",
            "includeAiFilm", "boolean", "Render AI workspace film replays (default true)",
            "hideAiAvatar", "boolean", "Hide [BBS AI] avatar (default true for ai_eye)",
            "savePath", "string", "Optional relative path inside game directory to save PNG (vision)",
            "maxDistance", "number", "Raycast/entity range in blocks (sight or non-image format, default 64)",
            "format", "string", "Output format: image (default PNG) | text (structured CPU data) | ascii | emoji | hybrid (vision, frame, storyboard, form_preview, model_preview)",
            "cols", "integer", "Text/ASCII/Emoji grid columns 16..96 (default 40)",
            "rows", "integer", "Text/ASCII/Emoji grid rows 8..48 (default 20)"
        );
        McpToolHelpers.addArrayProp(schema.getAsJsonObject("properties"), "ticks", "integer", "Explicit array of ticks for storyboard or frame-by-frame text/ASCII/Emoji form_preview/model_preview (max 16)");

        return schema;
    }
}
