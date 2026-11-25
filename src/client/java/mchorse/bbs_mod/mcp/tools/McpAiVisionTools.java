package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpSightQuery;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Client-side offscreen AI vision and spatial sight MCP tools.
 */
public class McpAiVisionTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_ai_vision",
            "Capture an offscreen PNG image from the AI eye, free camera, AI film camera, or orbit camera without disturbing the user screen.",
            false,
            visionSchema(),
            McpAiVisionTools::handleVision
        ));

        registry.register(new McpTool(
            "mc_ai_sight",
            "Query structured spatial perception (block/entity raycasts, visible entities with 2D screen bounds, and workspace entries) without GPU readback.",
            false,
            sightSchema(),
            McpAiVisionTools::handleSight
        ));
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
        String filmId = args.has("filmId") ? args.get("filmId").getAsString() : "";
        int tick = args.has("tick") ? args.get("tick").getAsInt() : 0;
        boolean includeAiFilm = !args.has("includeAiFilm") || args.get("includeAiFilm").getAsBoolean();
        boolean hideAiAvatar = args.has("hideAiAvatar") ? args.get("hideAiAvatar").getAsBoolean() : "ai_eye".equals(source);

        return new McpCameraPose(
            x, y, z, yaw, pitch, roll, fov, width, height,
            source, filmId, tick, includeAiFilm, hideAiAvatar, true
        );
    }


    private static JsonObject handleVision(JsonObject args)
    {
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("mc_ai_vision");
        McpCameraPose pose = buildPoseFromArgs(args);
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
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("mc_ai_sight");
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
            Path base = BBSMod.getGameFolder() != null ? BBSMod.getGameFolder().toPath().toAbsolutePath().normalize() : Path.of("").toAbsolutePath().normalize();
            Path resolved = base.resolve(rawPath).normalize();

            if (!resolved.startsWith(base))
            {
                throw new IllegalArgumentException("savePath must stay inside game folder: " + rawPath);
            }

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


    private static JsonObject visionSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {},
            "source", "string", "ai_eye | free | film_camera | orbit (default ai_eye)",
            "x", "number", "Camera X override",
            "y", "number", "Camera Y override",
            "z", "number", "Camera Z override",
            "yaw", "number", "Camera yaw override",
            "pitch", "number", "Camera pitch override",
            "roll", "number", "Camera roll override",
            "fov", "number", "Field of view degrees (10..150)",
            "width", "integer", "Image width (160..1920, default 854)",
            "height", "integer", "Image height (90..1080, default 480)",
            "filmId", "string", "Optional film ID for film_camera/orbit",
            "tick", "integer", "Film tick for film_camera capture",
            "includeAiFilm", "boolean", "Render AI workspace film replays (default true)",
            "hideAiAvatar", "boolean", "Hide [BBS AI] avatar during capture (default true for ai_eye)",
            "savePath", "string", "Optional relative path inside game directory to save PNG"
        );
    }


    private static JsonObject sightSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {},
            "source", "string", "ai_eye | free | film_camera | orbit (default ai_eye)",
            "x", "number", "Camera X override",
            "y", "number", "Camera Y override",
            "z", "number", "Camera Z override",
            "yaw", "number", "Camera yaw override",
            "pitch", "number", "Camera pitch override",
            "roll", "number", "Camera roll override",
            "fov", "number", "Field of view degrees (10..150)",
            "width", "integer", "Virtual viewport width (default 854)",
            "height", "integer", "Virtual viewport height (default 480)",
            "filmId", "string", "Optional film ID",
            "tick", "integer", "Film tick",
            "maxDistance", "number", "Raycast/entity range in blocks (default 64)"
        );
    }
}
