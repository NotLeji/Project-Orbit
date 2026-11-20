package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;

/**
 * Definition of a single MCP tool exposed by the BBS MCP server.
 */
public class McpTool
{
    private final String name;
    private final String description;
    private final boolean mutating;
    private final JsonObject inputSchema;
    private final Handler handler;


    public McpTool(String name, String description, boolean mutating, JsonObject inputSchema, Handler handler)
    {
        this.name = name;
        this.description = description;
        this.mutating = mutating;
        this.inputSchema = inputSchema;
        this.handler = handler;
    }


    public String getName()
    {
        return this.name;
    }


    public String getDescription()
    {
        return this.description;
    }


    public boolean isMutating()
    {
        return this.mutating;
    }


    public JsonObject getInputSchema()
    {
        return this.inputSchema;
    }


    public Handler getHandler()
    {
        return this.handler;
    }


    @FunctionalInterface
    public interface Handler
    {
        JsonObject handle(JsonObject arguments) throws Exception;
    }
}
