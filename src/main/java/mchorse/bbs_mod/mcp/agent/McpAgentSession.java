package mchorse.bbs_mod.mcp.agent;

import java.util.UUID;

/**
 * Isolated server-side session state for a single autonomous MCP AI player.
 */
public class McpAgentSession
{
    private final String sessionId;
    private final UUID agentUuid;
    private final McpAgentConfig config = new McpAgentConfig();
    private final McpActorRecorder recorder = new McpActorRecorder();
    private volatile McpAgentPlayer player;
    private volatile String lastToolName = "";
    private volatile long lastToolTimestampMs = 0L;


    public McpAgentSession(String sessionId, UUID agentUuid)
    {
        this.sessionId = sessionId;
        this.agentUuid = agentUuid;
    }


    public String getSessionId()
    {
        return this.sessionId;
    }


    public UUID getAgentUuid()
    {
        return this.agentUuid;
    }


    public McpAgentConfig getConfig()
    {
        return this.config;
    }


    public McpActorRecorder getRecorder()
    {
        return this.recorder;
    }


    public McpAgentPlayer getPlayer()
    {
        return this.player;
    }


    public void setPlayer(McpAgentPlayer player)
    {
        this.player = player;
    }


    public String getLastToolName()
    {
        return this.lastToolName;
    }


    public long getLastToolTimestampMs()
    {
        return this.lastToolTimestampMs;
    }


    public void recordToolActivity(String toolName)
    {
        this.lastToolName = toolName == null ? "" : toolName;
        this.lastToolTimestampMs = System.currentTimeMillis();
    }
}
