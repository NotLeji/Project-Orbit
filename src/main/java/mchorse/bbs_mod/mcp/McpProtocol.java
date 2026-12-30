package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.utils.BBSLog;

/**
 * JSON-RPC 2.0 protocol dispatcher for MCP requests.
 */
public class McpProtocol
{
    public static final String PROTOCOL_VERSION = "2024-11-05";
    public static final int ERR_PARSE = -32700;
    public static final int ERR_INVALID_REQUEST = -32600;
    public static final int ERR_METHOD_NOT_FOUND = -32601;
    public static final int ERR_INVALID_PARAMS = -32602;
    public static final int ERR_INTERNAL = -32603;
    public static final int ERR_SERVER = -32000;
    public static final int ERR_READ_ONLY = -32003;


    public static JsonObject textResult(String text)
    {
        JsonObject item = new JsonObject();
        item.addProperty("type", "text");
        item.addProperty("text", text == null ? "" : text);

        JsonArray content = new JsonArray();
        content.add(item);

        JsonObject result = new JsonObject();
        result.add("content", content);
        result.addProperty("isError", false);

        return result;
    }


    public static JsonObject imageResult(String base64Data, String mimeType)
    {
        JsonObject item = new JsonObject();
        item.addProperty("type", "image");
        item.addProperty("data", base64Data);
        item.addProperty("mimeType", mimeType);

        JsonArray content = new JsonArray();
        content.add(item);

        JsonObject result = new JsonObject();
        result.add("content", content);
        result.addProperty("isError", false);

        return result;
    }


    public static JsonObject imageWithTextResult(String base64Data, String mimeType, String text)
    {
        JsonObject img = new JsonObject();
        img.addProperty("type", "image");
        img.addProperty("data", base64Data);
        img.addProperty("mimeType", mimeType);

        JsonObject txt = new JsonObject();
        txt.addProperty("type", "text");
        txt.addProperty("text", text == null ? "" : text);

        JsonArray content = new JsonArray();
        content.add(img);
        content.add(txt);

        JsonObject result = new JsonObject();
        result.add("content", content);
        result.addProperty("isError", false);

        return result;
    }


    public static JsonObject errorResponse(JsonElement id, int code, String message)
    {
        JsonObject err = new JsonObject();
        err.addProperty("code", code);
        err.addProperty("message", message == null ? "Error" : message);

        JsonObject resp = new JsonObject();
        resp.addProperty("jsonrpc", "2.0");
        resp.add("id", id == null ? JsonNull.INSTANCE : id);
        resp.add("error", err);

        return resp;
    }


    public static JsonObject successResponse(JsonElement id, JsonObject result)
    {
        JsonObject resp = new JsonObject();
        resp.addProperty("jsonrpc", "2.0");
        resp.add("id", id == null ? JsonNull.INSTANCE : id);
        resp.add("result", result);

        return resp;
    }


    public static JsonObject handleJson(String rawBody, McpToolRegistry registry, boolean readOnly)
    {
        JsonElement parsed;

        try
        {
            parsed = JsonParser.parseString(rawBody == null ? "" : rawBody);
        }
        catch (JsonSyntaxException e)
        {
            BBSLog.warn("MCP", "PARSE_ERR", "code", ERR_PARSE, "err", e.getClass().getSimpleName(), "errMsg", e.getMessage());

            return errorResponse(JsonNull.INSTANCE, ERR_PARSE, "Parse error: " + e.getMessage());
        }

        if (parsed == null || !parsed.isJsonObject())
        {
            return errorResponse(JsonNull.INSTANCE, ERR_INVALID_REQUEST, "Invalid Request");
        }

        JsonObject req = parsed.getAsJsonObject();
        JsonElement id = req.has("id") ? req.get("id") : null;

        if (!req.has("jsonrpc") || !req.get("jsonrpc").isJsonPrimitive()
            || !req.get("jsonrpc").getAsJsonPrimitive().isString()
            || !"2.0".equals(req.get("jsonrpc").getAsString()))
        {
            return errorResponse(id, ERR_INVALID_REQUEST, "Invalid Request: jsonrpc must be \"2.0\"");
        }

        if (!req.has("method") || !req.get("method").isJsonPrimitive()
            || !req.get("method").getAsJsonPrimitive().isString())
        {
            return errorResponse(id, ERR_INVALID_REQUEST, "Invalid Request: missing string method");
        }

        String method = req.get("method").getAsString();
        JsonObject params = new JsonObject();

        if (req.has("params") && !req.get("params").isJsonNull())
        {
            if (!req.get("params").isJsonObject())
            {
                return errorResponse(id, ERR_INVALID_PARAMS, "Invalid params: expected object");
            }

            params = req.getAsJsonObject("params");
        }

        return dispatchMethod(id, method, params, registry, readOnly);
    }


    private static JsonObject dispatchMethod(JsonElement id, String method, JsonObject params, McpToolRegistry registry, boolean readOnly)
    {
        if ("notifications/initialized".equals(method) || method.startsWith("notifications/"))
        {
            return null;
        }

        if ("initialize".equals(method))
        {
            return successResponse(id, buildInitializeResult());
        }

        if ("ping".equals(method))
        {
            return successResponse(id, new JsonObject());
        }

        if ("tools/list".equals(method))
        {
            return successResponse(id, buildToolsListResult(registry));
        }

        if ("tools/call".equals(method))
        {
            return handleToolCall(id, params, registry, readOnly);
        }

        if ("resources/list".equals(method))
        {
            return successResponse(id, McpGuide.buildResourcesListResult());
        }

        if ("resources/read".equals(method))
        {
            return handleResourceRead(id, params);
        }

        return errorResponse(id, ERR_METHOD_NOT_FOUND, "Method not found: " + method);
    }


    private static JsonObject buildInitializeResult()
    {
        JsonObject toolsCap = new JsonObject();
        JsonObject resourcesCap = new JsonObject();
        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", toolsCap);
        capabilities.add("resources", resourcesCap);

        JsonObject serverInfo = new JsonObject();
        serverInfo.addProperty("name", "bbs-mcp");
        serverInfo.addProperty("version", "1.0.0");

        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", PROTOCOL_VERSION);
        result.add("capabilities", capabilities);
        result.add("serverInfo", serverInfo);
        result.addProperty("instructions", McpGuide.SERVER_INSTRUCTIONS);

        return result;
    }


    private static JsonObject handleResourceRead(JsonElement id, JsonObject params)
    {
        if (!params.has("uri") || !params.get("uri").isJsonPrimitive()
            || !params.get("uri").getAsJsonPrimitive().isString())
        {
            return errorResponse(id, ERR_INVALID_PARAMS, "Missing resource uri");
        }

        try
        {
            return successResponse(id, McpGuide.readResource(params.get("uri").getAsString()));
        }
        catch (IllegalArgumentException e)
        {
            return errorResponse(id, ERR_INVALID_PARAMS, e.getMessage());
        }
        catch (Throwable t)
        {
            return serverErrorResponse(id, t);
        }
    }


    private static JsonObject serverErrorResponse(JsonElement id, Throwable t)
    {
        String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();

        return errorResponse(id, ERR_SERVER, msg);
    }


    private static JsonObject buildToolsListResult(McpToolRegistry registry)
    {
        JsonArray arr = new JsonArray();

        for (McpTool tool : registry.listTools())
        {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", tool.getName());
            obj.addProperty("description", tool.getDescription());
            obj.add("inputSchema", tool.getInputSchema());
            arr.add(obj);
        }

        JsonObject result = new JsonObject();
        result.add("tools", arr);

        return result;
    }


    private static JsonObject handleToolCall(JsonElement id, JsonObject params, McpToolRegistry registry, boolean readOnly)
    {
        if (!params.has("name") || !params.get("name").isJsonPrimitive()
            || !params.get("name").getAsJsonPrimitive().isString())
        {
            return errorResponse(id, ERR_INVALID_PARAMS, "Missing tool name");
        }

        String name = params.get("name").getAsString();
        McpTool tool = registry.get(name);

        if (tool == null)
        {
            return errorResponse(id, ERR_METHOD_NOT_FOUND, "Unknown tool: " + name);
        }

        if (readOnly && tool.isMutating())
        {
            return errorResponse(id, ERR_READ_ONLY, "Read-only mode is enabled");
        }

        JsonObject args = new JsonObject();

        if (params.has("arguments") && !params.get("arguments").isJsonNull())
        {
            if (!params.get("arguments").isJsonObject())
            {
                return errorResponse(id, ERR_INVALID_PARAMS, "Invalid arguments: expected object");
            }

            args = params.getAsJsonObject("arguments");
        }

        if (McpAgentManager.getInstance().isPaused() && tool.isMutating() && !isPausedReadOnlyAction(name, args))
        {
            return errorResponse(id, ERR_READ_ONLY, "MCP AI is paused by user (/bbs mcp resume)");
        }

        boolean trackMutation = tool.isMutating() && !isPausedReadOnlyAction(name, args);

        if (trackMutation)
        {
            McpToolHelpers.beginMcpMutation();
        }

        try
        {
            JsonObject toolResult = tool.getHandler().handle(args);

            return successResponse(id, toolResult);
        }
        catch (IllegalArgumentException e)
        {
            BBSLog.warn("MCP", "TOOL_ERR", "tool", name, "action", getActionName(args), "code", ERR_INVALID_PARAMS, "err", e.getClass().getSimpleName(), "errMsg", e.getMessage());

            return errorResponse(id, ERR_INVALID_PARAMS, e.getMessage());
        }
        catch (Throwable t)
        {
            BBSLog.error("MCP", "TOOL_ERR", t, "tool", name, "action", getActionName(args), "code", ERR_SERVER);

            return serverErrorResponse(id, t);
        }
        finally
        {
            if (trackMutation)
            {
                McpToolHelpers.endMcpMutation();
            }
        }
    }


    private static String getActionName(JsonObject args)
    {
        if (args != null && args.has("action") && args.get("action").isJsonPrimitive() && args.get("action").getAsJsonPrimitive().isString())
        {
            return args.get("action").getAsString();
        }

        return "";
    }


    private static boolean isPausedReadOnlyAction(String toolName, JsonObject args)
    {
        if (!args.has("action") || !args.get("action").isJsonPrimitive() || !args.get("action").getAsJsonPrimitive().isString())
        {
            return false;
        }

        String action = args.get("action").getAsString().toLowerCase();
        String subAction = args.has("subAction") && args.get("subAction").isJsonPrimitive()
            ? args.get("subAction").getAsString().toLowerCase()
            : "";

        return switch (toolName)
        {
            case "mc_ai", "mc_record", "bbs_playback" -> "status".equals(action) || "world_list".equals(action);
            case "mc_inventory", "mc_entity" -> "list".equals(action);
            case "mc_interact" -> "container_get".equals(action) || "sign_get".equals(action);
            case "mc_world" -> "status".equals(action) || "get_block".equals(action) || "heightmap".equals(action)
                || "find_blocks".equals(action) || "slice".equals(action) || "biome".equals(action) || "logs".equals(action);
            case "bbs_film" -> "list".equals(action) || "get".equals(action) || "summary".equals(action)
                || "markers_list".equals(action) || "categories_list".equals(action);
            case "bbs_clip" -> "types".equals(action) || "list".equals(action) || "get".equals(action)
                || "audio_assets".equals(action)
                || (("path".equals(action) || "clip_keyframe".equals(action) || "mask".equals(action)) && "list".equals(subAction));
            case "bbs_keyframe" -> "list".equals(action) || "tracks".equals(action);
            case "bbs_actor" -> "list".equals(action) || "get".equals(action);
            case "bbs_form" -> "types".equals(action) || "models".equals(action) || "model_inspect".equals(action)
                || "inspect".equals(action) || "parts_list".equals(action) || "morph_get".equals(action);
            case "bbs_pose" -> "get".equals(action) || "list_tracks".equals(action) || "ik_list".equals(action) || "constraint_list".equals(action);
            case "bbs_physics" -> "form_get".equals(action) || "world_status".equals(action) || "scene_status".equals(action);
            case "bbs_light" -> "config_get".equals(action) || "list_active".equals(action) || "list_film".equals(action);
            case "bbs_camera" -> "get".equals(action);
            case "bbs_export" -> "status".equals(action) || "settings_get".equals(action);
            case "bbs_scene" -> "assets".equals(action) || "model_block_list".equals(action)
                || "model_block_get".equals(action) || "structure_list".equals(action);
            case "bbs_ui" -> "state".equals(action) || "settings_get".equals(action) || "tabs_list".equals(action);
            default -> false;
        };
    }
}
