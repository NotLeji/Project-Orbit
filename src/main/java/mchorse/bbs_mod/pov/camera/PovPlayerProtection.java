package mchorse.bbs_mod.pov.camera;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ref-counted damage immunity tracker for server players participating in first-person film playback.
 */
public class PovPlayerProtection
{
    private static final Map<UUID, Integer> PROTECTED = new ConcurrentHashMap<>();


    public static void acquire(ServerPlayerEntity player)
    {
        if (player != null)
        {
            acquire(player.getUuid());
        }
    }


    public static void acquire(UUID uuid)
    {
        if (uuid != null)
        {
            PROTECTED.merge(uuid, 1, Integer::sum);
        }
    }


    public static void release(ServerPlayerEntity player)
    {
        if (player != null)
        {
            release(player.getUuid());
        }
    }


    public static void release(UUID uuid)
    {
        if (uuid == null)
        {
            return;
        }

        PROTECTED.compute(uuid, (key, count) ->
        {
            if (count == null || count <= 1)
            {
                return null;
            }

            return count - 1;
        });
    }


    public static boolean isProtected(ServerPlayerEntity player)
    {
        return player != null && isProtected(player.getUuid());
    }


    public static boolean isProtected(UUID uuid)
    {
        return uuid != null && PROTECTED.getOrDefault(uuid, 0) > 0;
    }


    public static void clear(UUID uuid)
    {
        if (uuid != null)
        {
            PROTECTED.remove(uuid);
        }
    }
}
