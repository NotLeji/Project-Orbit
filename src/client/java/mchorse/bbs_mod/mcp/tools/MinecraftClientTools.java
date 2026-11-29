package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Client-side Minecraft status bridge (used when no integrated server is running, e.g. multiplayer).
 */
public class MinecraftClientTools
{
    public static void register(McpToolRegistry registry)
    {
        MinecraftServerTools.setClientStatusFallback(MinecraftClientTools::getClientStatus);
    }


    private static JsonObject getClientStatus()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        JsonObject out = new JsonObject();
        out.addProperty("running", true);
        out.addProperty("client", true);

        if (mc.world != null)
        {
            out.addProperty("dimension", mc.world.getRegistryKey().getValue().toString());
            out.addProperty("timeOfDay", mc.world.getTimeOfDay());
            out.addProperty("raining", mc.world.isRaining());
            out.addProperty("thundering", mc.world.isThundering());
        }

        ClientPlayerEntity player = mc.player;

        if (player != null)
        {
            JsonObject po = new JsonObject();
            po.addProperty("name", player.getName().getString());
            po.addProperty("x", player.getX());
            po.addProperty("y", player.getY());
            po.addProperty("z", player.getZ());
            po.addProperty("yaw", player.getYaw());
            po.addProperty("pitch", player.getPitch());
            out.add("player", po);
        }

        return out;
    }
}
