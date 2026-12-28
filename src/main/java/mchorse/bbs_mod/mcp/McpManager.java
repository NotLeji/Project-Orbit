package mchorse.bbs_mod.mcp;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.BBSLog;

import java.io.IOException;
import java.util.Objects;

/**
 * Singleton lifecycle manager for the embedded BBS MCP server.
 */
public class McpManager
{
    private static final McpManager INSTANCE = new McpManager();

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
            this.stopServer();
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
            BBSLog.info("MCP", "SERVER_START", "port", this.server.getPort(), "readOnly", targetReadOnly, "dedicated", this.dedicatedServerMode);
        }
        catch (IOException e)
        {
            BBSLog.error("MCP", "SERVER_FAIL", e, "port", targetPort, "readOnly", targetReadOnly, "dedicated", this.dedicatedServerMode);
        }
    }


    public synchronized void stop()
    {
        this.stopServer();
    }


    private void stopServer()
    {
        boolean wasRunning = this.server.isRunning();
        int prevPort = this.server.getPort();

        this.server.stop();

        if (wasRunning)
        {
            BBSLog.info("MCP", "SERVER_STOP", "port", prevPort, "dedicated", this.dedicatedServerMode);
        }
    }
}
