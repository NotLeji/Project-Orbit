package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Embedded localhost HTTP/SSE server for MCP JSON-RPC 2.0 transport.
 */
public class McpServer
{
    private final McpToolRegistry registry;
    private final Map<String, OutputStream> sseSessions = new ConcurrentHashMap<>();
    private volatile HttpServer server;
    private ExecutorService executor;
    private volatile String token = "";
    private volatile boolean readOnly = false;
    private volatile int port = -1;


    public McpServer(McpToolRegistry registry)
    {
        this.registry = registry;
    }


    public synchronized int start(int requestedPort, String token, boolean readOnly) throws IOException
    {
        this.stop();
        this.token = token == null ? "" : token;
        this.readOnly = readOnly;

        InetSocketAddress addr = new InetSocketAddress(InetAddress.getLoopbackAddress(), requestedPort);
        this.server = HttpServer.create(addr, 0);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server.setExecutor(this.executor);
        this.server.createContext("/mcp", this::handleMcp);
        this.server.createContext("/sse", this::handleSse);
        this.server.createContext("/messages", this::handleMessages);
        this.server.start();
        this.port = this.server.getAddress().getPort();

        return this.port;
    }


    public synchronized void stop()
    {
        for (OutputStream out : this.sseSessions.values())
        {
            try
            {
                out.close();
            }
            catch (IOException ignored)
            {
            }
        }

        this.sseSessions.clear();

        if (this.server != null)
        {
            this.server.stop(0);
            this.server = null;
        }

        if (this.executor != null)
        {
            this.executor.shutdownNow();
            this.executor = null;
        }

        this.port = -1;
    }


    public boolean isRunning()
    {
        return this.server != null;
    }


    public int getPort()
    {
        return this.port;
    }


    public String getToken()
    {
        return this.token;
    }


    public boolean isReadOnly()
    {
        return this.readOnly;
    }


    public void setReadOnly(boolean readOnly)
    {
        this.readOnly = readOnly;
    }


    private void handleMcp(HttpExchange exchange) throws IOException
    {
        if (!this.isAuthorized(exchange))
        {
            this.sendText(exchange, 401, "application/json", "{\"error\":\"Unauthorized\"}");
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod()))
        {
            this.sendText(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
            return;
        }

        String body = this.readBody(exchange);
        JsonObject response = McpProtocol.handleJson(body, this.registry, this.readOnly);

        if (response == null)
        {
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
            return;
        }

        this.sendText(exchange, 200, "application/json", response.toString());
    }


    private void handleSse(HttpExchange exchange) throws IOException
    {
        if (!this.isAuthorized(exchange))
        {
            this.sendText(exchange, 401, "application/json", "{\"error\":\"Unauthorized\"}");
            return;
        }

        String sessionId = UUID.randomUUID().toString();
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.getResponseHeaders().set("Connection", "keep-alive");
        exchange.sendResponseHeaders(200, 0);

        OutputStream out = exchange.getResponseBody();
        this.sseSessions.put(sessionId, out);

        try
        {
            String endpoint = "/messages?sessionId=" + sessionId;
            String event = "event: endpoint\ndata: " + endpoint + "\n\n";

            synchronized (out)
            {
                out.write(event.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }

            while (this.server != null && this.sseSessions.containsKey(sessionId))
            {
                Thread.sleep(15000L);

                synchronized (out)
                {
                    out.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            }
        }
        catch (Exception ignored)
        {
        }
        finally
        {
            this.sseSessions.remove(sessionId);

            try
            {
                out.close();
            }
            catch (IOException ignored)
            {
            }
        }
    }


    private void handleMessages(HttpExchange exchange) throws IOException
    {
        if (!this.isAuthorized(exchange))
        {
            this.sendText(exchange, 401, "application/json", "{\"error\":\"Unauthorized\"}");
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod()))
        {
            this.sendText(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
            return;
        }

        String sessionId = this.getQueryParam(exchange.getRequestURI().getRawQuery(), "sessionId");
        String body = this.readBody(exchange);
        JsonObject response = McpProtocol.handleJson(body, this.registry, this.readOnly);

        if (response != null && sessionId != null)
        {
            OutputStream sseOut = this.sseSessions.get(sessionId);

            if (sseOut != null)
            {
                synchronized (sseOut)
                {
                    String payload = "event: message\ndata: " + response.toString() + "\n\n";
                    sseOut.write(payload.getBytes(StandardCharsets.UTF_8));
                    sseOut.flush();
                }
            }
        }

        this.sendText(exchange, 202, "application/json", response != null ? response.toString() : "{}");
    }


    private boolean isAuthorized(HttpExchange exchange)
    {
        String expected = this.token;

        if (expected == null || expected.isEmpty())
        {
            return true;
        }

        String auth = exchange.getRequestHeaders().getFirst("Authorization");
        String candidate = null;

        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7))
        {
            candidate = auth.substring(7).trim();
        }
        else
        {
            candidate = this.getQueryParam(exchange.getRequestURI().getRawQuery(), "token");
        }

        if (candidate == null)
        {
            return false;
        }

        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            candidate.getBytes(StandardCharsets.UTF_8)
        );
    }


    private String getQueryParam(String query, String key)
    {
        if (query == null || query.isEmpty())
        {
            return null;
        }

        String[] pairs = query.split("&");

        for (String pair : pairs)
        {
            int idx = pair.indexOf('=');

            if (idx > 0 && key.equals(pair.substring(0, idx)))
            {
                return pair.substring(idx + 1);
            }
        }

        return null;
    }


    private String readBody(HttpExchange exchange) throws IOException
    {
        try (InputStream in = exchange.getRequestBody())
        {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }


    private void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException
    {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream out = exchange.getResponseBody())
        {
            out.write(bytes);
        }
    }
}
