package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public class McpProtocolTest
{
    public static void main(String[] args) throws Exception
    {
        McpToolRegistry registry = new McpToolRegistry();
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");

        registry.register(new McpTool("ping", "Returns pong", false, schema, (params) ->
        {
            JsonObject res = new JsonObject();
            res.addProperty("pong", true);
            return McpProtocol.textResult(res.toString());
        }));

        registry.register(new McpTool("mutate_test", "Mutates state", true, schema, (params) ->
        {
            return McpProtocol.textResult("mutated");
        }));

        registry.register(new McpTool("error_probe", "Throws Error", false, schema, (params) ->
        {
            throw new OutOfMemoryError("simulated stack overflow");
        }));

        McpServer server = new McpServer(registry);
        int port = server.start(0, "secret-token", true);

        try
        {
            HttpClient client = HttpClient.newHttpClient();
            URI uri = URI.create("http://127.0.0.1:" + port + "/mcp");

            /* Unauthorized without token */
            HttpResponse<String> unauth = client.send(
                HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (unauth.statusCode() != 401)
            {
                throw new AssertionError("Expected 401, got " + unauth.statusCode());
            }

            /* Authorized initialize */
            String initBody = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}";
            HttpResponse<String> initResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(initBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject initJson = JsonParser.parseString(initResp.body()).getAsJsonObject();
            JsonObject initResult = initJson.getAsJsonObject("result");

            if (initResult == null || !initResult.has("protocolVersion")
                || !initResult.has("instructions") || initResult.get("instructions").getAsString().isBlank()
                || !initResult.getAsJsonObject("capabilities").has("resources"))
            {
                throw new AssertionError("Invalid initialize response: " + initResp.body());
            }

            /* resources/list and resources/read serve all 5 bundled guides */
            HttpResponse<String> resListResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":12,\"method\":\"resources/list\",\"params\":{}}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject resListJson = JsonParser.parseString(resListResp.body()).getAsJsonObject();

            if (resListJson.getAsJsonObject("result").getAsJsonArray("resources").size() != 5)
            {
                throw new AssertionError("Expected 5 bundled guide resources, got: " + resListResp.body());
            }

            for (McpGuide.GuideEntry guide : McpGuide.getGuides())
            {
                String readReq = "{\"jsonrpc\":\"2.0\",\"id\":13,\"method\":\"resources/read\",\"params\":{\"uri\":\"" + guide.uri() + "\"}}";
                HttpResponse<String> readResp = client.send(
                    HttpRequest.newBuilder(uri)
                        .header("Authorization", "Bearer secret-token")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(readReq))
                        .build(),
                    HttpResponse.BodyHandlers.ofString()
                );

                JsonObject readJson = JsonParser.parseString(readResp.body()).getAsJsonObject();
                String text = readJson.getAsJsonObject("result").getAsJsonArray("contents").get(0).getAsJsonObject().get("text").getAsString();

                if (text.isBlank())
                {
                    throw new AssertionError("Expected non-empty guide for " + guide.uri());
                }
            }

            HttpResponse<String> badResResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":14,\"method\":\"resources/read\",\"params\":{\"uri\":\"bbs://guide/missing\"}}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(badResResp.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32602)
            {
                throw new AssertionError("Expected -32602 on unknown resource URI, got: " + badResResp.body());
            }

            HttpResponse<String> missingUriResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":15,\"method\":\"resources/read\",\"params\":{}}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(missingUriResp.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32602)
            {
                throw new AssertionError("Expected -32602 on missing resource URI, got: " + missingUriResp.body());
            }

            if (McpGuide.readTopic("film").isBlank() || McpGuide.readTopic("actors").isBlank()
                || McpGuide.readTopic("world").isBlank() || McpGuide.readTopic("ai").isBlank())
            {
                throw new AssertionError("Expected guide aliases to resolve");
            }

            /* tools/list and ping tool call */
            String callBody = "{\"jsonrpc\":\"2.0\",\"id\":10,\"method\":\"tools/call\",\"params\":{\"name\":\"ping\",\"arguments\":{}}}";
            HttpResponse<String> callResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(callBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject callJson = JsonParser.parseString(callResp.body()).getAsJsonObject();

            if (!callJson.has("result") || callJson.getAsJsonObject("result").getAsJsonArray("content").isEmpty())
            {
                throw new AssertionError("Invalid ping response: " + callResp.body());
            }

            /* java.lang.Error inside tool returns -32000 instead of hanging HTTP */
            String errBody = "{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"tools/call\",\"params\":{\"name\":\"error_probe\",\"arguments\":{}}}";
            HttpResponse<String> errResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(errBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject errJson = JsonParser.parseString(errResp.body()).getAsJsonObject();

            if (errResp.statusCode() != 200 || !errJson.has("error") || errJson.getAsJsonObject("error").get("code").getAsInt() != -32000)
            {
                throw new AssertionError("Expected -32000 error on Throwable, got: " + errResp.body());
            }

            /* Read-only blocks mutating tool */
            String mutBody = "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"mutate_test\",\"arguments\":{}}}";
            HttpResponse<String> mutResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mutBody))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject mutJson = JsonParser.parseString(mutResp.body()).getAsJsonObject();

            if (!mutJson.has("error") || mutJson.getAsJsonObject("error").get("code").getAsInt() != -32003)
            {
                throw new AssertionError("Expected -32003 read-only error, got " + mutResp.body());
            }

            /* Malformed JSON returns -32700 */
            HttpResponse<String> badResp = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{bad"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            JsonObject badJson = JsonParser.parseString(badResp.body()).getAsJsonObject();

            if (!badJson.has("error") || badJson.getAsJsonObject("error").get("code").getAsInt() != -32700)
            {
                throw new AssertionError("Expected -32700 parse error, got " + badResp.body());
            }

            /* Invalid JSON-RPC (-32600) and unknown method (-32601) */
            HttpResponse<String> invalidRpc = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"1.0\",\"id\":3}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(invalidRpc.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32600)
            {
                throw new AssertionError("Expected -32600, got " + invalidRpc.body());
            }

            HttpResponse<String> unknownMethod = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"no/such\"}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(unknownMethod.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32601)
            {
                throw new AssertionError("Expected -32601, got " + unknownMethod.body());
            }

            /* Non-string method returns -32600 */
            HttpResponse<String> numMethod = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":123}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(numMethod.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32600)
            {
                throw new AssertionError("Expected -32600 for numeric method, got " + numMethod.body());
            }

            /* Non-object params returns -32602 */
            HttpResponse<String> badParams = client.send(
                HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-token")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/list\",\"params\":[]}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );

            if (JsonParser.parseString(badParams.body()).getAsJsonObject().getAsJsonObject("error").get("code").getAsInt() != -32602)
            {
                throw new AssertionError("Expected -32602 for array params, got " + badParams.body());
            }

            /* Legacy SSE + /messages round-trip */
            URI sseUri = URI.create("http://127.0.0.1:" + port + "/sse?token=secret-token");
            HttpResponse<InputStream> sseStream = client.send(
                HttpRequest.newBuilder(sseUri).GET().build(),
                HttpResponse.BodyHandlers.ofInputStream()
            );

            if (sseStream.statusCode() != 200)
            {
                throw new AssertionError("Expected 200 on /sse, got " + sseStream.statusCode());
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(sseStream.body(), StandardCharsets.UTF_8)))
            {
                String eventLine = reader.readLine();
                String dataLine = reader.readLine();

                if (eventLine == null || !eventLine.startsWith("event: endpoint") || dataLine == null || !dataLine.startsWith("data: "))
                {
                    throw new AssertionError("Unexpected SSE handshake: " + eventLine + " / " + dataLine);
                }

                String endpointPath = dataLine.substring("data: ".length()).trim();
                URI msgUri = URI.create("http://127.0.0.1:" + port + endpointPath);
                HttpResponse<String> msgResp = client.send(
                    HttpRequest.newBuilder(msgUri)
                        .header("Authorization", "Bearer secret-token")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"ping\"}"))
                        .build(),
                    HttpResponse.BodyHandlers.ofString()
                );

                if (msgResp.statusCode() != 202 && msgResp.statusCode() != 200)
                {
                    throw new AssertionError("Expected 202/200 on /messages, got " + msgResp.statusCode());
                }
            }
        }
        finally
        {
            server.stop();
        }

        testDispatcherTimeout();

        System.out.println("McpProtocolTest PASSED");
    }


    private static void testDispatcherTimeout()
    {
        boolean timedOut = false;

        try
        {
            McpDispatcher.runWithTimeout((r) ->
            {
                /* Intentionally never run */
            }, () -> "never", 50L);
        }
        catch (McpDispatcher.McpDispatchTimeoutException e)
        {
            timedOut = true;
        }

        if (!timedOut)
        {
            throw new AssertionError("Expected McpDispatchTimeoutException");
        }
    }
}
