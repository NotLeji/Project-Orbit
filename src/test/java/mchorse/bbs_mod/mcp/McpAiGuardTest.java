package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.mcp.agent.McpAgentConfig;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.tools.McpAiPlayerTools;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;

/**
 * Headless tests for Phase 1 AI player guardrails, pause gate, and tool schemas.
 */
public class McpAiGuardTest
{
    public static void main(String[] args)
    {
        testPauseGate();
        testPausedAllowsPlaybackStatus();
        testUserControlGuardDefault();
        testLookAnglesMath();
        testPhase1ToolRegistrations();

        System.out.println("McpAiGuardTest PASSED");
    }


    private static void testPauseGate()
    {
        McpToolRegistry registry = new McpToolRegistry();
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");

        registry.register(new McpTool("read_probe", "Read probe", false, schema, (params) -> McpProtocol.textResult("ok")));
        registry.register(new McpTool("mutate_probe", "Mutate probe", true, schema, (params) -> McpProtocol.textResult("mutated")));
        registry.register(new McpTool("mc_ai", "AI player", true, schema, (params) -> McpProtocol.textResult("status_ok")));

        McpAgentManager manager = McpAgentManager.getInstance();
        manager.setPaused(true);

        try
        {
            String mutReq = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"mutate_probe\",\"arguments\":{}}}";
            JsonObject mutResp = McpProtocol.handleJson(mutReq, registry, false);

            if (!mutResp.has("error") || !mutResp.getAsJsonObject("error").get("message").getAsString().contains("MCP AI is paused by user (/bbs mcp resume)"))
            {
                throw new AssertionError("Expected pause error on mutating tool, got: " + mutResp);
            }

            String readReq = "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"read_probe\",\"arguments\":{}}}";
            JsonObject readResp = McpProtocol.handleJson(readReq, registry, false);

            if (!readResp.has("result"))
            {
                throw new AssertionError("Expected read-only tool to pass while paused, got: " + readResp);
            }

            String statusReq = "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"mc_ai\",\"arguments\":{\"action\":\"status\"}}}";
            JsonObject statusResp = McpProtocol.handleJson(statusReq, registry, false);

            if (!statusResp.has("result"))
            {
                throw new AssertionError("Expected mc_ai status to pass while paused, got: " + statusResp);
            }
        }
        finally
        {
            manager.setPaused(false);
        }

        String resumedReq = "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"mutate_probe\",\"arguments\":{}}}";
        JsonObject resumedResp = McpProtocol.handleJson(resumedReq, registry, false);

        if (!resumedResp.has("result"))
        {
            throw new AssertionError("Expected mutating tool to succeed after resume, got: " + resumedResp);
        }
    }


    private static void testPausedAllowsPlaybackStatus()
    {
        McpToolRegistry registry = new McpToolRegistry();
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");

        registry.register(new McpTool("bbs_playback", "Playback", true, schema, (params) -> McpProtocol.textResult("playback_ok")));
        registry.register(new McpTool("bbs_film", "Film", true, schema, (params) -> McpProtocol.textResult("film_ok")));
        registry.register(new McpTool("bbs_clip", "Clip", true, schema, (params) -> McpProtocol.textResult("clip_ok")));
        registry.register(new McpTool("mc_record", "Record", true, schema, (params) -> McpProtocol.textResult("record_ok")));

        McpAgentManager manager = McpAgentManager.getInstance();
        manager.setPaused(true);

        try
        {
            String statusReq = "{\"jsonrpc\":\"2.0\",\"id\":10,\"method\":\"tools/call\",\"params\":{\"name\":\"bbs_playback\",\"arguments\":{\"action\":\"status\"}}}";
            JsonObject statusResp = McpProtocol.handleJson(statusReq, registry, false);

            if (!statusResp.has("result"))
            {
                throw new AssertionError("Expected bbs_playback status to pass while paused, got: " + statusResp);
            }

            String summaryReq = "{\"jsonrpc\":\"2.0\",\"id\":12,\"method\":\"tools/call\",\"params\":{\"name\":\"bbs_film\",\"arguments\":{\"action\":\"summary\"}}}";

            if (!McpProtocol.handleJson(summaryReq, registry, false).has("result"))
            {
                throw new AssertionError("Expected bbs_film summary to pass while paused");
            }

            String pathListReq = "{\"jsonrpc\":\"2.0\",\"id\":13,\"method\":\"tools/call\",\"params\":{\"name\":\"bbs_clip\",\"arguments\":{\"action\":\"path\",\"subAction\":\"list\"}}}";

            if (!McpProtocol.handleJson(pathListReq, registry, false).has("result"))
            {
                throw new AssertionError("Expected bbs_clip path list to pass while paused");
            }

            String recordStatusReq = "{\"jsonrpc\":\"2.0\",\"id\":14,\"method\":\"tools/call\",\"params\":{\"name\":\"mc_record\",\"arguments\":{\"action\":\"status\"}}}";

            if (!McpProtocol.handleJson(recordStatusReq, registry, false).has("result"))
            {
                throw new AssertionError("Expected mc_record status to pass while paused");
            }

            String playReq = "{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"tools/call\",\"params\":{\"name\":\"bbs_playback\",\"arguments\":{\"action\":\"play\"}}}";
            JsonObject playResp = McpProtocol.handleJson(playReq, registry, false);

            if (!playResp.has("error"))
            {
                throw new AssertionError("Expected bbs_playback play to stay blocked while paused, got: " + playResp);
            }
        }
        finally
        {
            manager.setPaused(false);
        }
    }


    private static void testUserControlGuardDefault()
    {
        McpAgentConfig config = new McpAgentConfig();

        if (!"[BBS AI]".equals(config.getAgentName()) || !config.isAvatarVisible() || !config.isHudBadgeEnabled() || config.isPaused())
        {
            throw new AssertionError("Unexpected McpAgentConfig defaults");
        }

        if (McpAgentManager.getInstance().getDefaultSession().getAgentUuid() == null)
        {
            throw new AssertionError("Expected default AI agent UUID to be initialized");
        }

        if (McpAgentManager.isUserControlAllowed())
        {
            throw new AssertionError("Expected user control to be disallowed by default");
        }

        boolean rejected = false;

        try
        {
            MinecraftServerTools.assertTargetPlayerAllowed(null, false);
        }
        catch (IllegalStateException expected)
        {
            rejected = expected.getMessage().contains("mcpAllowUserControl");
        }

        if (!rejected)
        {
            throw new AssertionError("Expected real-player target to be rejected when mcpAllowUserControl is false");
        }

        MinecraftServerTools.assertTargetPlayerAllowed(null, true);
    }


    private static void testLookAnglesMath()
    {
        float[] south = McpAgentConfig.computeLookAngles(0D, 0D, 1D);

        if (Math.abs(south[0]) > 0.01F || Math.abs(south[1]) > 0.01F)
        {
            throw new AssertionError("Expected +Z look to have yaw=0 pitch=0, got: " + south[0] + ", " + south[1]);
        }

        float[] east = McpAgentConfig.computeLookAngles(1D, 0D, 0D);

        if (Math.abs(east[0] + 90F) > 0.01F || Math.abs(east[1]) > 0.01F)
        {
            throw new AssertionError("Expected +X look to have yaw=-90 pitch=0, got: " + east[0] + ", " + east[1]);
        }

        float[] down = McpAgentConfig.computeLookAngles(0D, -1D, 0D);

        if (Math.abs(down[1] - 90F) > 0.01F)
        {
            throw new AssertionError("Expected -Y look to have pitch=90, got: " + down[1]);
        }
    }


    private static void testPhase1ToolRegistrations()
    {
        McpToolRegistry registry = new McpToolRegistry();
        McpAiPlayerTools.register(registry);

        for (String name : new String[] {"mc_ai", "mc_interact", "mc_inventory"})
        {
            McpTool tool = registry.get(name);

            if (tool == null || !tool.isMutating() || tool.getInputSchema() == null)
            {
                throw new AssertionError("Invalid registration for " + name);
            }
        }
    }
}
