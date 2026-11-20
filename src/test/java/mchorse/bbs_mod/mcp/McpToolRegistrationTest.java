package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.mcp.tools.MinecraftClientTools;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;

public class McpToolRegistrationTest
{
    public static void main(String[] args)
    {
        McpToolRegistry registry = new McpToolRegistry();
        MinecraftServerTools.register(registry);
        MinecraftClientTools.register(registry);

        assertTool(registry, "mc_get_status", false);
        assertTool(registry, "mc_run_command", true);
        assertTool(registry, "mc_get_block", false);
        assertTool(registry, "mc_set_block", true);
        assertTool(registry, "mc_list_entities", false);
        assertTool(registry, "mc_spawn_entity", true);
        assertTool(registry, "mc_modify_entity", true);
        assertTool(registry, "mc_teleport_player", true);
        assertTool(registry, "mc_get_logs", false);

        System.out.println("McpToolRegistrationTest PASSED");
    }


    private static void assertTool(McpToolRegistry registry, String name, boolean expectedMutating)
    {
        McpTool tool = registry.get(name);

        if (tool == null)
        {
            throw new AssertionError("Missing tool: " + name);
        }

        if (tool.getDescription() == null || tool.getDescription().isEmpty())
        {
            throw new AssertionError("Empty description for tool: " + name);
        }

        if (tool.isMutating() != expectedMutating)
        {
            throw new AssertionError("Expected mutating=" + expectedMutating + " for " + name);
        }

        JsonObject schema = tool.getInputSchema();

        if (schema == null || !"object".equals(schema.get("type").getAsString()))
        {
            throw new AssertionError("Invalid schema for tool: " + name);
        }
    }
}
