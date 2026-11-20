package mchorse.bbs_mod.mcp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thread-safe registry of MCP tools preserving registration order.
 */
public class McpToolRegistry
{
    private final Map<String, McpTool> tools = Collections.synchronizedMap(new LinkedHashMap<>());


    public void register(McpTool tool)
    {
        if (tool != null && tool.getName() != null)
        {
            this.tools.put(tool.getName(), tool);
        }
    }


    public McpTool get(String name)
    {
        return this.tools.get(name);
    }


    public List<McpTool> listTools()
    {
        synchronized (this.tools)
        {
            return new ArrayList<>(this.tools.values());
        }
    }
}
