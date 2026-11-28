package mchorse.bbs_mod.mcp.agent;

import mchorse.bbs_mod.BBSSettings;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Singleton manager owning the active MCP AI agent session and server lifecycle hooks.
 */
public class McpAgentManager
{
    private static final UUID DEFAULT_AGENT_UUID = UUID.nameUUIDFromBytes("bbs:mcp_ai_player:default".getBytes(StandardCharsets.UTF_8));
    private static final McpAgentManager INSTANCE = new McpAgentManager();

    private final McpAgentSession defaultSession = new McpAgentSession("default", DEFAULT_AGENT_UUID);


    public static McpAgentManager getInstance()
    {
        return INSTANCE;
    }


    public static boolean isUserControlAllowed()
    {
        return BBSSettings.mcpAllowUserControl != null && BBSSettings.mcpAllowUserControl.get();
    }


    public static List<ServerPlayerEntity> filterNonAgentPlayers(List<ServerPlayerEntity> players)
    {
        return McpAgentConfig.filterOut(players, (p) -> p instanceof McpAgentPlayer);
    }


    private McpAgentManager()
    {}


    public McpAgentSession getDefaultSession()
    {
        return this.defaultSession;
    }


    public boolean isPaused()
    {
        return this.defaultSession.getConfig().isPaused();
    }


    public void setPaused(boolean paused)
    {
        this.defaultSession.getConfig().setPaused(paused);
    }


    public synchronized McpAgentPlayer getAgentIfPresent()
    {
        McpAgentPlayer player = this.defaultSession.getPlayer();

        return player != null && player.isSpawned() ? player : null;
    }


    public synchronized McpAgentPlayer getOrSpawnAgent(MinecraftServer server)
    {
        return this.spawnAgent(server, null, null, null, null, null, null);
    }


    public synchronized McpAgentPlayer spawnAgent(MinecraftServer server, ServerWorld world, Double x, Double y, Double z, Float yaw, Float pitch)
    {
        if (server == null)
        {
            throw new IllegalStateException("Minecraft server is not running");
        }

        McpAgentConfig config = this.defaultSession.getConfig();
        config.syncFromSettings();

        McpAgentPlayer current = this.defaultSession.getPlayer();

        if (current != null && current.isSpawned())
        {
            if (x != null && y != null && z != null)
            {
                ServerWorld destWorld = world != null ? world : current.getServerWorld();
                float destYaw = yaw != null ? yaw : current.getYaw();
                float destPitch = pitch != null ? pitch : current.getPitch();

                current.teleportTo(destWorld, x, y, z, destYaw, destPitch);
            }

            return current;
        }

        ServerWorld targetWorld = world != null ? world : server.getOverworld();
        Vec3d spawnPos = this.resolveInitialSpawnPos(server, targetWorld);
        double px = x != null ? x : spawnPos.x;
        double py = y != null ? y : spawnPos.y;
        double pz = z != null ? z : spawnPos.z;
        float pyaw = yaw != null ? yaw : 0F;
        float ppitch = pitch != null ? pitch : 0F;

        McpAgentPlayer agent = new McpAgentPlayer(targetWorld, this.defaultSession.getAgentUuid(), config.getAgentName());
        boolean ghost = config.isGhostMode() || !config.isAvatarVisible();
        agent.spawnInWorld(targetWorld, px, py, pz, pyaw, ppitch, ghost);
        this.defaultSession.setPlayer(agent);

        return agent;
    }


    public synchronized boolean despawnAgent()
    {
        McpAgentPlayer current = this.defaultSession.getPlayer();

        if (this.defaultSession.getRecorder().isRecording())
        {
            this.defaultSession.getRecorder().stop(current);
        }

        if (current == null || !current.isSpawned())
        {
            this.defaultSession.setPlayer(null);

            return false;
        }

        current.despawnFromWorld();
        this.defaultSession.setPlayer(null);

        return true;
    }


    public synchronized boolean isAgentPlayer(ServerPlayerEntity player)
    {
        McpAgentPlayer current = this.defaultSession.getPlayer();

        return player != null && (player instanceof McpAgentPlayer || (current != null && player.getUuid().equals(current.getUuid())));
    }


    public synchronized void tick(MinecraftServer server)
    {
        McpAgentPlayer current = this.defaultSession.getPlayer();

        if (current != null && current.isSpawned())
        {
            current.tickAgent();
            this.defaultSession.getRecorder().tick(current);
        }
    }


    public synchronized void onPlayerJoin(ServerPlayerEntity player)
    {
        McpAgentPlayer current = this.defaultSession.getPlayer();

        if (current != null && current.isSpawned())
        {
            current.sendPlayerListEntryTo(player);
        }
    }


    public synchronized void onWorldUnload(ServerWorld world)
    {
        McpAgentPlayer current = this.defaultSession.getPlayer();

        if (current != null && current.isSpawned() && current.getServerWorld() == world)
        {
            this.despawnAgent();
        }
    }


    public synchronized void onServerStopping(MinecraftServer server)
    {
        this.despawnAgent();
    }


    private Vec3d resolveInitialSpawnPos(MinecraftServer server, ServerWorld world)
    {
        List<ServerPlayerEntity> realPlayers = server.getPlayerManager().getPlayerList();

        if (!realPlayers.isEmpty())
        {
            ServerPlayerEntity first = realPlayers.get(0);

            if (first.getServerWorld() == world)
            {
                return first.getPos().add(2D, 0D, 2D);
            }
        }

        return Vec3d.ofBottomCenter(world.getSpawnPos());
    }
}
