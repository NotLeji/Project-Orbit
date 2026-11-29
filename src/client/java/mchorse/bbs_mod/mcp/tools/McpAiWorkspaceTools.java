package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import net.minecraft.server.MinecraftServer;

/**
 * MCP tool controlling AI actor keyframe recording into a film replay (start, step, stop, status).
 */
public class McpAiWorkspaceTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_record",
            "Record the [BBS AI] player's actions and transform directly into a film replay (start, step, stop, status).",
            true,
            recordSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleRecordAction(MinecraftServerTools.requireServer(), args)).toString())
        ));
    }


    private static JsonObject handleRecordAction(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        McpAgentManager manager = McpAgentManager.getInstance();
        manager.getDefaultSession().recordToolActivity("mc_record:" + action);

        switch (action)
        {
            case "start":
            {
                String filmId = McpToolHelpers.resolveFilm(args).getId();
                Integer replayIndex = args.has("replayIndex") && !args.get("replayIndex").isJsonNull()
                    ? args.get("replayIndex").getAsInt()
                    : null;
                int startTick = args.has("tick") && !args.get("tick").isJsonNull()
                    ? args.get("tick").getAsInt()
                    : 0;
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);

                return manager.getDefaultSession().getRecorder().start(agent, filmId, replayIndex, startTick);
            }
            case "step":
            {
                int ticks = args.has("ticks") && !args.get("ticks").isJsonNull()
                    ? args.get("ticks").getAsInt()
                    : 1;
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);

                return manager.getDefaultSession().getRecorder().step(agent, ticks);
            }
            case "stop":
            {
                JsonObject res = manager.getDefaultSession().getRecorder().stop(manager.getAgentIfPresent());
                McpToolHelpers.ClientRecordBridge bridge = McpToolHelpers.getClientRecordBridge();

                if (bridge != null && res.has("filmId") && !res.get("filmId").isJsonNull())
                {
                    bridge.onRecordingStopped(res.get("filmId").getAsString());
                }

                return res;
            }
            case "status":
                return manager.getDefaultSession().getRecorder().getStatusJson();
            default:
                throw new IllegalArgumentException("Unknown mc_record action: " + action);
        }
    }


    private static JsonObject recordSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "start | step | stop | status",
            "id", "string", "Film ID (optional on start if a film is currently open)",
            "replayIndex", "integer", "Target replay index (start; optional to auto-append new AI actor replay)",
            "tick", "integer", "Start tick in film (start, default 0)",
            "ticks", "integer", "Server ticks to simulate/record (step, default 1)"
        );
    }
}
