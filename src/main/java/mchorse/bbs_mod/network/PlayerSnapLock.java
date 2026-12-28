package mchorse.bbs_mod.network;

import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns server-side F6 preview-snap gravity locks and ensures {@code NoGravity}
 * never leaks into saved player data across disconnects, shutdowns, or crashes.
 */
public final class PlayerSnapLock
{
    private static final Map<UUID, Boolean> LOCKS = new ConcurrentHashMap<>();


    public static boolean isLocked(UUID uuid)
    {
        return uuid != null && LOCKS.containsKey(uuid);
    }


    public static boolean lockId(UUID uuid)
    {
        if (uuid == null)
        {
            return false;
        }

        return LOCKS.putIfAbsent(uuid, Boolean.FALSE) == null;
    }


    public static boolean unlockId(UUID uuid)
    {
        return uuid != null && LOCKS.remove(uuid) != null;
    }


    public static boolean shouldHealOnJoin(UUID uuid, boolean hasNoGravity)
    {
        return hasNoGravity && !isLocked(uuid);
    }


    public static void lock(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        lockId(player.getUuid());
        player.setNoGravity(true);
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
        player.fallDistance = 0F;
    }


    public static void unlock(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        boolean wasLocked = unlockId(player.getUuid());

        if (wasLocked || player.hasNoGravity())
        {
            player.setNoGravity(false);
            player.setVelocity(Vec3d.ZERO);
            player.velocityModified = true;
            player.fallDistance = 0F;
        }
    }


    public static void onTick(ServerPlayerEntity player)
    {
        if (player != null && isLocked(player.getUuid()))
        {
            player.setNoGravity(true);
            player.setVelocity(Vec3d.ZERO);
            player.velocityModified = true;
            player.fallDistance = 0F;
        }
    }


    public static void onPlayerJoin(ServerPlayerEntity player)
    {
        if (player != null && shouldHealOnJoin(player.getUuid(), player.hasNoGravity()))
        {
            player.setNoGravity(false);
            player.fallDistance = 0F;
            BBSLog.info("UI", "SNAPLOCK_HEAL", "player", player.getName().getString());
        }
    }


    public static void onPlayerDisconnect(ServerPlayerEntity player)
    {
        unlock(player);
    }


    public static void onServerStopping(MinecraftServer server)
    {
        if (server != null && server.getPlayerManager() != null)
        {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
            {
                unlock(player);
            }
        }

        clear();
    }


    public static void clear()
    {
        LOCKS.clear();
    }


    private PlayerSnapLock()
    {}
}
