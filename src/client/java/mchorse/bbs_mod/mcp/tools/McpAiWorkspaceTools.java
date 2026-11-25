package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;

/**
 * Client+server MCP tool managing the isolated AI BBS workspace and world-film playback.
 */
public class McpAiWorkspaceTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_ai_workspace",
            "Control the isolated AI BBS workspace (status, open_film, close_film, seek, play, pause, camera_get, camera_set, frame_replay, world_film_play, world_film_stop, world_film_list).",
            true,
            workspaceSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> handleWorkspace(args)).toString())
        ));
    }


    private static JsonObject handleWorkspace(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("bbs_ai_workspace:" + action);
        McpWorkspace ws = McpWorkspace.getDefault();

        switch (action)
        {
            case "status":
                return ws.buildStatusJson();
            case "open_film":
            {
                String id = MinecraftServerTools.requireString(args, "id");
                ws.openFilm(id);

                return ws.buildStatusJson();
            }
            case "close_film":
            {
                ws.closeFilm();

                return ws.buildStatusJson();
            }
            case "seek":
            {
                int tick = MinecraftServerTools.requireInt(args, "tick");

                if (args.has("id") && !args.get("id").isJsonNull())
                {
                    ws.resolveOrOpenFilm(args);
                }

                ws.seek(tick);

                return ws.buildStatusJson();
            }
            case "play":
            {
                ws.resolveOrOpenFilm(args);
                ws.play();

                return ws.buildStatusJson();
            }
            case "pause":
            {
                ws.pause();

                return ws.buildStatusJson();
            }
            case "camera_get":
                return ws.buildStatusJson().getAsJsonObject("camera");
            case "camera_set":
            {
                String mode = args.has("mode") && !args.get("mode").isJsonNull()
                    ? args.get("mode").getAsString().toLowerCase()
                    : "free";

                if ("free".equals(mode))
                {
                    McpCameraPose cur = ws.getCurrentCameraPose(McpCameraPose.DEFAULT_WIDTH, McpCameraPose.DEFAULT_HEIGHT);
                    double x = args.has("x") ? args.get("x").getAsDouble() : cur.getX();
                    double y = args.has("y") ? args.get("y").getAsDouble() : cur.getY();
                    double z = args.has("z") ? args.get("z").getAsDouble() : cur.getZ();
                    float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : cur.getYaw();
                    float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : cur.getPitch();
                    float roll = args.has("roll") ? args.get("roll").getAsFloat() : cur.getRoll();
                    float fov = args.has("fov") ? args.get("fov").getAsFloat() : cur.getFov();

                    ws.setFreeCamera(x, y, z, yaw, pitch, roll, fov);
                }
                else
                {
                    ws.setCameraMode(mode);
                }

                return ws.buildStatusJson();
            }
            case "frame_replay":
            {
                int replayIndex = MinecraftServerTools.requireInt(args, "replayIndex");
                ws.frameReplay(replayIndex);

                return ws.buildStatusJson();
            }
            case "world_film_play":
            {
                String id = MinecraftServerTools.requireString(args, "id");
                boolean withCamera = args.has("withCamera") && args.get("withCamera").getAsBoolean();

                if (withCamera)
                {
                    McpWorkspace.assertUserUiAllowed("world_film_play withCamera", McpAgentManager.isUserControlAllowed());
                }

                BBSModClient.getFilms().playFilm(id, withCamera);

                return ws.buildWorldFilmsListJson();
            }
            case "world_film_stop":
            {
                String id = MinecraftServerTools.requireString(args, "id");
                BBSModClient.getFilms().stopFilm(id);

                return ws.buildWorldFilmsListJson();
            }
            case "world_film_list":
                return ws.buildWorldFilmsListJson();
            default:
                throw new IllegalArgumentException("Unknown bbs_ai_workspace action: " + action);
        }
    }


    private static JsonObject workspaceSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "status | open_film | close_film | seek | play | pause | camera_get | camera_set | frame_replay | world_film_play | world_film_stop | world_film_list",
            "id", "string", "Film ID (open_film, seek, play, world_film_play, world_film_stop)",
            "tick", "integer", "Cursor tick (seek)",
            "mode", "string", "Camera mode: ai_eye | free | film_camera | orbit (camera_set)",
            "x", "number", "Free camera X (camera_set)",
            "y", "number", "Free camera Y (camera_set)",
            "z", "number", "Free camera Z (camera_set)",
            "yaw", "number", "Free camera yaw (camera_set)",
            "pitch", "number", "Free camera pitch (camera_set)",
            "roll", "number", "Free camera roll (camera_set)",
            "fov", "number", "Free camera FOV (camera_set)",
            "replayIndex", "integer", "Replay index (frame_replay)",
            "withCamera", "boolean", "Use film camera on user client (requires mcpAllowUserControl)"
        );
    }
}
