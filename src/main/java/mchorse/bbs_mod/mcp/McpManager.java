package mchorse.bbs_mod.mcp;

import mchorse.bbs_mod.BBSSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;

/**
 * Singleton lifecycle manager for the embedded BBS MCP server.
 */
public class McpManager
{
    private static final McpManager INSTANCE = new McpManager();
    private static final Logger LOGGER = LoggerFactory.getLogger("bbs-mcp");

    private final McpToolRegistry registry = new McpToolRegistry();
    private final McpServer server = new McpServer(this.registry);
    private boolean dedicatedServerMode = false;


    public static McpManager getInstance()
    {
        return INSTANCE;
    }


    private McpManager()
    {}


    public McpToolRegistry getRegistry()
    {
        return this.registry;
    }


    public McpServer getServer()
    {
        return this.server;
    }


    public synchronized void setDedicatedServerMode(boolean dedicatedServerMode)
    {
        this.dedicatedServerMode = dedicatedServerMode;
    }


    public synchronized void syncWithSettings()
    {
        if (BBSSettings.mcpEnabled == null || BBSSettings.mcpPort == null)
        {
            return;
        }

        boolean shouldRun = this.dedicatedServerMode
            ? (BBSSettings.mcpDedicatedServerEnabled != null && BBSSettings.mcpDedicatedServerEnabled.get())
            : BBSSettings.mcpEnabled.get();

        if (!shouldRun)
        {
            this.server.stop();
            return;
        }

        int targetPort = BBSSettings.mcpPort.get();
        String targetToken = BBSSettings.mcpToken != null ? BBSSettings.mcpToken.get() : "";
        boolean targetReadOnly = BBSSettings.mcpReadOnly != null && BBSSettings.mcpReadOnly.get();

        if (this.server.isRunning()
            && this.server.getPort() == targetPort
            && Objects.equals(this.server.getToken(), targetToken))
        {
            this.server.setReadOnly(targetReadOnly);
            return;
        }

        try
        {
            this.server.start(targetPort, targetToken, targetReadOnly);
            LOGGER.info("BBS MCP server listening on http://127.0.0.1:{}/mcp", this.server.getPort());
        }
        catch (IOException e)
        {
            LOGGER.error("Failed to start BBS MCP server on port {}", targetPort, e);
        }
    }


    public synchronized void stop()
    {
        this.server.stop();
    }
}
