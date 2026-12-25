package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.mcp.tools.BbsCommonTools;
import mchorse.bbs_mod.mcp.tools.BbsProjectExtraTools;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.utils.manager.BaseManager;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.utils.UIProjectUndoHandler;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.io.BufferedReader;
import java.io.File;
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

            if (resListJson.getAsJsonObject("result").getAsJsonArray("resources").size() != 6)
            {
                throw new AssertionError("Expected 6 bundled guide resources, got: " + resListResp.body());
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
        testDispatcherInlineSameThread();
        testBatchCoalescingAndTaskHooks();
        testUnifiedMcpTaskUndo();
        testMixedBatchMainThreadFlushAndDropPending();
        testMcpUndoIdleSealsWithoutTimers();
        testQaBugFixRegressions();

        System.out.println("McpProtocolTest PASSED");
    }


    private static void testQaBugFixRegressions() throws Exception
    {
        MolangParser parser = new MolangParser();
        double val = parser.parseExpression("q.is_item_name_any('slot.weapon.mainhand','minecraft:trident')?0:45+math.cos(query.anim_time*190)*20").get();

        if (Double.isNaN(val))
        {
            throw new AssertionError("Expected numeric result from q.is_item_name_any expression");
        }

        if (parser.parseExpression("query.is_item_name_any('slot.weapon.mainhand','minecraft:trident')").get() != 0D)
        {
            throw new AssertionError("Expected query.is_item_name_any fallback to return 0");
        }

        if (BbsProjectExtraTools.parseInterp("cubic_inout") == null)
        {
            throw new AssertionError("Expected cubic_inout to parse cleanly");
        }

        boolean rejected = false;

        try
        {
            BbsProjectExtraTools.parseInterp("cubic_in_out");
        }
        catch (IllegalArgumentException e)
        {
            rejected = true;
        }

        if (!rejected)
        {
            throw new AssertionError("Expected cubic_in_out to be rejected by parseInterp");
        }

        BaseManager<Project> mgr = new BaseManager<>(() -> new File(System.getProperty("java.io.tmpdir"), "bbs_nonexistent_qa_dir"))
        {
            @Override
            protected Project createData(String id, MapType mapType)
            {
                return null;
            }
        };

        if (mgr.load("missing_film_id") != null)
        {
            throw new AssertionError("Expected BaseManager.load on missing file to return null");
        }
    }


    private static void testMixedBatchMainThreadFlushAndDropPending() throws Exception
    {
        Project film = new Project(null, null);
        film.setId("mixed_test");
        film.replays.addReplay();

        final Thread mainThread = new Thread(() -> {});
        final Thread[] flushThread = {null};
        final int[] saveCount = {0};

        McpToolHelpers.FilmBridge prevBridge = McpToolHelpers.getFilmBridge();
        McpDispatcher.setClientExecutor((r) ->
        {
            flushThread[0] = Thread.currentThread();
            r.run();
        });
        McpDispatcher.setClientThreadCheck(() -> false);
        McpToolHelpers.setFilmSaver((id, data) ->
        {
            saveCount[0]++;
            flushThread[0] = Thread.currentThread();

            return true;
        });
        McpToolHelpers.setFilmBridge(new McpToolHelpers.FilmBridge()
        {
            @Override
            public String getActiveFilmId()
            {
                return "mixed_test";
            }


            @Override
            public Project getOpenFilm(String id)
            {
                return "mixed_test".equals(id) ? film : null;
            }


            @Override
            public void onFilmMutated(String id, Project f)
            {}


            @Override
            public void onFilmOpened(String id, Project f, boolean openUi)
            {}


            @Override
            public void onFilmClosed(String id)
            {}


            @Override
            public void onFilmDeleted(String id)
            {}


            @Override
            public void onFilmRenamed(String oldId, String newId)
            {}
        });

        try
        {
            McpToolRegistry registry = new McpToolRegistry();
            BbsCommonTools.register(registry);
            registry.register(new McpTool("mc_world", "Mock server tool", false, new JsonObject(), (a) -> McpProtocol.textResult("{}")));

            /* Mixed batch (has mc_world) runs on caller thread, but MUST flush via McpDispatcher.runOnMain */
            final boolean[] ranViaClientExecutor = {false};
            McpDispatcher.setClientExecutor((r) ->
            {
                ranViaClientExecutor[0] = true;
                r.run();
            });

            JsonArray steps = new JsonArray();
            JsonObject kfStep = new JsonObject();
            kfStep.addProperty("tool", "bbs_keyframe");
            JsonObject kfArgs = new JsonObject();
            kfArgs.addProperty("action", "set");
            kfArgs.addProperty("replayIndex", 0);
            kfArgs.addProperty("channel", "x");
            kfArgs.addProperty("tick", 5);
            kfArgs.addProperty("value", 3D);
            kfStep.add("arguments", kfArgs);
            steps.add(kfStep);

            JsonObject worldStep = new JsonObject();
            worldStep.addProperty("tool", "mc_world");
            worldStep.add("arguments", new JsonObject());
            steps.add(worldStep);

            JsonObject batchArgs = new JsonObject();
            batchArgs.add("steps", steps);

            registry.get("bbs_batch").getHandler().handle(batchArgs);

            if (!ranViaClientExecutor[0] || saveCount[0] != 1)
            {
                throw new AssertionError("Expected mixed batch flush to dispatch through runOnMain once");
            }

            /* dropPendingBatchSave prevents stale deferred write */
            McpToolHelpers.beginBatch();
            McpToolHelpers.saveFilm("mixed_test", film);
            McpToolHelpers.dropPendingBatchSave("mixed_test");
            McpToolHelpers.endBatch();

            if (saveCount[0] != 1)
            {
                throw new AssertionError("Expected dropPendingBatchSave to cancel deferred write, got saveCount=" + saveCount[0]);
            }
        }
        finally
        {
            McpDispatcher.setClientThreadCheck(null);
            McpDispatcher.setClientExecutor(null);
            McpToolHelpers.setFilmSaver(null);
            McpToolHelpers.setFilmBridge(prevBridge);
        }
    }


    private static void testMcpUndoIdleSealsWithoutTimers()
    {
        Project film = new Project(null, null);
        Character r0 = film.replays.addReplay();
        r0.label.set("v0");

        final long[] nowMs = {10000L};
        UIProjectUndoHandler handler = new UIProjectUndoHandler(null)
        {
            @Override
            protected long currentTimeMs()
            {
                return nowMs[0];
            }
        };
        film.preCallback((v, f) -> handler.handlePreValuesForFilm(film, v, f));

        McpToolHelpers.beginMcpMutation();
        try
        {
            r0.label.set("v1");
        }
        finally
        {
            McpToolHelpers.endMcpMutation();
        }

        /* Simulate 5s passing without UIFilmPanel rendering/calling handleTimers() */
        nowMs[0] += 5000L;

        McpToolHelpers.beginMcpMutation();
        try
        {
            r0.label.set("v2");
        }
        finally
        {
            McpToolHelpers.endMcpMutation();
        }

        handler.sealMcpTaskUndo(film);

        UndoManager<ValueGroup> um = handler.getUndoManager();

        if (um.getTotalUndos() != 2)
        {
            throw new AssertionError("Expected 2 separate undo entries after idle gap without timers, got: " + um.getTotalUndos());
        }

        um.undo(film);

        String revertedLabel = film.replays.getList().get(0).label.get();

        if (!"v1".equals(revertedLabel))
        {
            throw new AssertionError("Expected first undo to revert v2 -> v1, got: " + revertedLabel);
        }
    }


    private static void testUnifiedMcpTaskUndo()
    {
        Project film = new Project(null, null);
        Character r0 = film.replays.addReplay();
        r0.label.set("before");
        r0.keyframes.x.insert(0F, 1D);

        UIProjectUndoHandler handler = new UIProjectUndoHandler(null);
        film.preCallback((v, f) -> handler.handlePreValuesForFilm(film, v, f));

        handler.beginMcpTask(film);

        /* Simulate Tool Call 1: modify replay 0 */
        McpToolHelpers.beginMcpMutation();
        try
        {
            r0.label.set("after_step1");
            r0.keyframes.x.insert(20F, 10D);
        }
        finally
        {
            McpToolHelpers.endMcpMutation();
        }

        /* Simulate Tool Call 2: add replay 1 and update description */
        McpToolHelpers.beginMcpMutation();
        try
        {
            Character r1 = film.replays.addReplay();
            r1.label.set("second");
            film.description.set("edited_by_agent");
        }
        finally
        {
            McpToolHelpers.endMcpMutation();
        }

        /* Still zero undo entries mid-task before task_end / flush */
        UndoManager<ValueGroup> um = handler.getUndoManager();

        if (um.getTotalUndos() != 0)
        {
            throw new AssertionError("Expected 0 undo entries mid-task, got: " + um.getTotalUndos());
        }

        handler.endMcpTask(film);

        if (um.getTotalUndos() != 1)
        {
            throw new AssertionError("Expected 1 unified undo entry for entire agent task, got: " + um.getTotalUndos());
        }

        if (!um.undo(film))
        {
            throw new AssertionError("Expected single undo() to succeed");
        }

        if (film.replays.getList().size() != 1
            || !"before".equals(film.replays.getList().get(0).label.get())
            || !"".equals(film.description.get()))
        {
            throw new AssertionError("Expected single Ctrl+Z to revert all task edits");
        }

        if (!um.redo(film))
        {
            throw new AssertionError("Expected single redo() to succeed");
        }

        if (film.replays.getList().size() != 2
            || !"after_step1".equals(film.replays.getList().get(0).label.get())
            || !"edited_by_agent".equals(film.description.get()))
        {
            throw new AssertionError("Expected single Ctrl+Y to reapply all task edits");
        }
    }


    private static void testDispatcherInlineSameThread()
    {
        try
        {
            McpDispatcher.setClientExecutor((r) ->
            {
                throw new AssertionError("Should execute inline without queuing when already on target thread");
            });
            McpDispatcher.setClientThreadCheck(() -> true);

            String result = McpDispatcher.runOnMain(() -> "inline-ok");

            if (!"inline-ok".equals(result))
            {
                throw new AssertionError("Expected inline-ok, got: " + result);
            }
        }
        finally
        {
            McpDispatcher.setClientThreadCheck(null);
            McpDispatcher.setClientExecutor(null);
        }
    }


    private static void testBatchCoalescingAndTaskHooks() throws Exception
    {
        Project film = new Project(null, null);
        film.setId("batch_test");
        Character replay = film.replays.addReplay();
        final int[] saveCount = {0};
        final int[] mutatedCount = {0};
        final int[] taskBegan = {0};
        final int[] taskEnded = {0};

        McpToolHelpers.FilmBridge prevBridge = McpToolHelpers.getFilmBridge();
        McpToolHelpers.setFilmSaver((id, data) ->
        {
            saveCount[0]++;

            return true;
        });
        McpToolHelpers.setFilmBridge(new McpToolHelpers.FilmBridge()
        {
            @Override
            public String getActiveFilmId()
            {
                return "batch_test";
            }


            @Override
            public Project getOpenFilm(String id)
            {
                return "batch_test".equals(id) ? film : null;
            }


            @Override
            public void onFilmMutated(String id, Project f)
            {
                mutatedCount[0]++;
            }


            @Override
            public void onFilmOpened(String id, Project f, boolean openUi)
            {}


            @Override
            public void onFilmClosed(String id)
            {}


            @Override
            public void onFilmDeleted(String id)
            {}


            @Override
            public void onFilmRenamed(String oldId, String newId)
            {}


            @Override
            public void beginUndoTask(String label)
            {
                taskBegan[0]++;
            }


            @Override
            public void endUndoTask()
            {
                taskEnded[0]++;
            }
        });

        try
        {
            McpToolRegistry registry = new McpToolRegistry();
            BbsCommonTools.register(registry);

            JsonObject taskBegin = new JsonObject();
            taskBegin.addProperty("action", "task_begin");
            taskBegin.addProperty("label", "animate");
            registry.get("bbs_session").getHandler().handle(taskBegin);

            JsonArray entries = new JsonArray();

            for (int i = 0; i < 10; i++)
            {
                JsonObject e = new JsonObject();
                e.addProperty("channel", "x");
                e.addProperty("tick", i * 5);
                e.addProperty("value", i * 2.0D);
                entries.add(e);
            }

            JsonObject bulkArgs = new JsonObject();
            bulkArgs.addProperty("action", "set_bulk");
            bulkArgs.addProperty("replayIndex", 0);
            bulkArgs.add("entries", entries);

            JsonArray steps = new JsonArray();

            for (int i = 0; i < 3; i++)
            {
                JsonObject kfArgs = new JsonObject();
                kfArgs.addProperty("action", "set");
                kfArgs.addProperty("replayIndex", 0);
                kfArgs.addProperty("channel", "y");
                kfArgs.addProperty("tick", i * 10);
                kfArgs.addProperty("value", 64D + i);

                JsonObject step = new JsonObject();
                step.addProperty("tool", "bbs_keyframe");
                step.add("arguments", kfArgs);
                steps.add(step);
            }

            JsonObject bulkStep = new JsonObject();
            bulkStep.addProperty("tool", "bbs_keyframe");
            bulkStep.add("arguments", bulkArgs);
            steps.add(bulkStep);

            JsonObject batchArgs = new JsonObject();
            batchArgs.add("steps", steps);

            registry.get("bbs_batch").getHandler().handle(batchArgs);

            JsonObject taskEnd = new JsonObject();
            taskEnd.addProperty("action", "task_end");
            registry.get("bbs_session").getHandler().handle(taskEnd);

            if (saveCount[0] != 1)
            {
                throw new AssertionError("Expected 1 coalesced disk save for batch, got: " + saveCount[0]);
            }

            if (mutatedCount[0] != 1)
            {
                throw new AssertionError("Expected 1 coalesced onFilmMutated for batch, got: " + mutatedCount[0]);
            }

            if (replay.keyframes.x.getKeyframes().size() != 10 || replay.keyframes.y.getKeyframes().size() != 3)
            {
                throw new AssertionError("Expected 10 x keyframes and 3 y keyframes");
            }

            if (taskBegan[0] != 1 || taskEnded[0] != 1)
            {
                throw new AssertionError("Expected task_begin=1 and task_end=1, got " + taskBegan[0] + "/" + taskEnded[0]);
            }
        }
        finally
        {
            McpToolHelpers.setFilmSaver(null);
            McpToolHelpers.setFilmBridge(prevBridge);
        }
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
