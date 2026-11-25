package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.StringReader;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentConfig;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.mcp.agent.McpAgentSession;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.command.argument.ItemStringReader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Consolidated MCP tools for controlling the autonomous AI player, world interactions, and inventory.
 */
public class McpAiPlayerTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_ai_player",
            "Control the autonomous [BBS AI] player (spawn, despawn, status, set_visible, move, teleport, look_at, fly, chat, command, chunk_ticket).",
            true,
            aiPlayerSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleAiPlayer(MinecraftServerTools.requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_ai_interact",
            "Make the [BBS AI] player interact with blocks, items, entities, redstone, containers, and signs (use_block, place_block, break_block, use_item, interact_entity, redstone_toggle, container_get, container_set, sign_get, sign_set).",
            true,
            aiInteractSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleAiInteract(MinecraftServerTools.requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_ai_inventory",
            "Inspect and manage the [BBS AI] player inventory and equipment (list, give, set_slot, select_slot, equip, clear).",
            true,
            aiInventorySchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleAiInventory(MinecraftServerTools.requireServer(), args)).toString())
        ));
    }


    public static JsonObject buildAiPlayerStatus(MinecraftServer server)
    {
        McpAgentManager manager = McpAgentManager.getInstance();
        McpAgentSession session = manager.getDefaultSession();
        McpAgentConfig config = session.getConfig();
        McpAgentPlayer agent = manager.getAgentIfPresent();

        JsonObject out = new JsonObject();
        out.addProperty("sessionId", session.getSessionId());
        out.addProperty("name", config.getAgentName());
        out.addProperty("uuid", session.getAgentUuid().toString());
        out.addProperty("paused", config.isPaused());
        out.addProperty("spawned", agent != null);
        out.addProperty("ghostMode", agent != null ? agent.isGhostMode() : config.isGhostMode());
        out.addProperty("avatarVisible", config.isAvatarVisible());
        out.addProperty("allowUserControl", McpAgentManager.isUserControlAllowed());

        if (agent != null)
        {
            out.addProperty("dimension", agent.getServerWorld().getRegistryKey().getValue().toString());
            out.addProperty("x", agent.getX());
            out.addProperty("y", agent.getY());
            out.addProperty("z", agent.getZ());
            out.addProperty("yaw", agent.getYaw());
            out.addProperty("pitch", agent.getPitch());
            out.addProperty("flying", agent.getAbilities().flying);
            out.addProperty("selectedSlot", agent.getInventory().selectedSlot);
            out.addProperty("ticketRadius", agent.getTicketRadius());

            if (agent.getTicketChunk() != null)
            {
                out.addProperty("ticketChunkX", agent.getTicketChunk().x);
                out.addProperty("ticketChunkZ", agent.getTicketChunk().z);
            }
        }

        return out;
    }


    private static JsonObject handleAiPlayer(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        McpAgentManager manager = McpAgentManager.getInstance();
        manager.getDefaultSession().recordToolActivity("mc_ai_player:" + action);

        switch (action)
        {
            case "status":
                return buildAiPlayerStatus(server);
            case "spawn":
                return spawnAiPlayer(server, args);
            case "despawn":
            {
                boolean removed = manager.despawnAgent();
                JsonObject out = new JsonObject();
                out.addProperty("despawned", removed);

                return out;
            }
            case "set_visible":
            {
                boolean visible = !args.has("visible") || args.get("visible").getAsBoolean();
                boolean ghost = !visible;
                manager.getDefaultSession().getConfig().setGhostMode(ghost);
                McpAgentPlayer agent = manager.getAgentIfPresent();

                if (agent != null)
                {
                    agent.setGhostMode(ghost);
                }

                JsonObject out = new JsonObject();
                out.addProperty("visible", visible);
                out.addProperty("ghostMode", ghost);

                return out;
            }
            case "move":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                double dx = args.has("dx") ? args.get("dx").getAsDouble() : 0D;
                double dy = args.has("dy") ? args.get("dy").getAsDouble() : 0D;
                double dz = args.has("dz") ? args.get("dz").getAsDouble() : 0D;
                Float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : null;
                Float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : null;
                int steps = args.has("steps") ? args.get("steps").getAsInt() : 1;

                agent.moveStep(dx, dy, dz, yaw, pitch, steps);

                return buildAiPlayerStatus(server);
            }
            case "teleport":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                ServerWorld world = args.has("dimension") ? MinecraftServerTools.resolveWorld(server, args) : agent.getServerWorld();
                double x = MinecraftServerTools.requireDouble(args, "x");
                double y = MinecraftServerTools.requireDouble(args, "y");
                double z = MinecraftServerTools.requireDouble(args, "z");
                float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : agent.getYaw();
                float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : agent.getPitch();

                agent.teleportTo(world, x, y, z, yaw, pitch);

                return buildAiPlayerStatus(server);
            }
            case "look_at":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                double x = MinecraftServerTools.requireDouble(args, "x");
                double y = MinecraftServerTools.requireDouble(args, "y");
                double z = MinecraftServerTools.requireDouble(args, "z");

                agent.lookAt(x, y, z);

                return buildAiPlayerStatus(server);
            }
            case "fly":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                boolean flying = !args.has("flying") || args.get("flying").getAsBoolean();
                agent.setFlying(flying);

                JsonObject out = new JsonObject();
                out.addProperty("flying", agent.getAbilities().flying);

                return out;
            }
            case "chat":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                String message = MinecraftServerTools.requireString(args, "message");
                agent.sendChat(message);

                JsonObject out = new JsonObject();
                out.addProperty("sent", true);
                out.addProperty("message", message);

                return out;
            }
            case "command":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                String command = MinecraftServerTools.requireString(args, "command");
                List<String> lines = agent.runCommandAsAgent(command);

                JsonArray arr = new JsonArray();

                for (String line : lines)
                {
                    arr.add(line);
                }

                JsonObject out = new JsonObject();
                out.addProperty("executed", true);
                out.add("output", arr);

                return out;
            }
            case "chunk_ticket":
            {
                McpAgentPlayer agent = manager.getOrSpawnAgent(server);
                int radius = args.has("radius") ? args.get("radius").getAsInt() : 2;
                agent.updateChunkTicket(agent.getServerWorld(), radius);

                return buildAiPlayerStatus(server);
            }
            default:
                throw new IllegalArgumentException("Unknown mc_ai_player action: " + action);
        }
    }


    private static JsonObject spawnAiPlayer(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = args.has("dimension") ? MinecraftServerTools.resolveWorld(server, args) : null;
        Double x = args.has("x") ? args.get("x").getAsDouble() : null;
        Double y = args.has("y") ? args.get("y").getAsDouble() : null;
        Double z = args.has("z") ? args.get("z").getAsDouble() : null;
        Float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : null;
        Float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : null;

        McpAgentPlayer agent = McpAgentManager.getInstance().spawnAgent(server, world, x, y, z, yaw, pitch);

        if (args.has("visible"))
        {
            boolean ghost = !args.get("visible").getAsBoolean();
            McpAgentManager.getInstance().getDefaultSession().getConfig().setGhostMode(ghost);
            agent.setGhostMode(ghost);
        }

        return buildAiPlayerStatus(server);
    }


    private static JsonObject handleAiInteract(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("mc_ai_interact:" + action);
        McpAgentPlayer agent = McpAgentManager.getInstance().getOrSpawnAgent(server);
        Hand hand = parseHand(args);

        switch (action)
        {
            case "use_block":
            {
                BlockPos pos = readBlockPos(args);
                Direction face = parseDirection(args);
                boolean sneak = args.has("sneak") && args.get("sneak").getAsBoolean();
                ActionResult res = agent.useBlock(pos, face, hand, sneak);

                return actionResultJson(pos, res);
            }
            case "place_block":
            {
                BlockPos pos = readBlockPos(args);
                Direction face = parseDirection(args);
                ActionResult res = agent.placeBlock(pos, face, hand);
                JsonObject out = actionResultJson(pos, res);
                BlockState placed = agent.getServerWorld().getBlockState(pos);
                out.addProperty("block", Registries.BLOCK.getId(placed.getBlock()).toString());

                return out;
            }
            case "break_block":
            {
                BlockPos pos = readBlockPos(args);
                boolean broke = agent.breakBlock(pos);
                JsonObject out = new JsonObject();
                out.addProperty("broken", broke);
                out.addProperty("x", pos.getX());
                out.addProperty("y", pos.getY());
                out.addProperty("z", pos.getZ());

                return out;
            }
            case "use_item":
            {
                ActionResult res = agent.useItem(hand);
                JsonObject out = new JsonObject();
                out.addProperty("result", res.name());
                out.addProperty("hand", hand.name().toLowerCase());

                return out;
            }
            case "interact_entity":
            {
                UUID uuid = UUID.fromString(MinecraftServerTools.requireString(args, "uuid"));
                Entity target = agent.getServerWorld().getEntity(uuid);

                if (target == null)
                {
                    throw new IllegalArgumentException("Entity not found in AI player world: " + uuid);
                }

                boolean attack = args.has("attack") && args.get("attack").getAsBoolean();
                ActionResult res = agent.interactEntity(target, hand, attack);
                JsonObject out = new JsonObject();
                out.addProperty("uuid", uuid.toString());
                out.addProperty("attack", attack);
                out.addProperty("result", res.name());

                return out;
            }
            case "redstone_toggle":
            {
                BlockPos pos = readBlockPos(args);
                ActionResult res = agent.toggleRedstone(pos);
                JsonObject out = actionResultJson(pos, res);
                out.addProperty("state", agent.getServerWorld().getBlockState(pos).toString());

                return out;
            }
            case "container_get":
                return readContainerJson(agent, readBlockPos(args));
            case "container_set":
                return writeContainerJson(agent, args);
            case "sign_get":
                return readSignJson(agent, readBlockPos(args));
            case "sign_set":
                return writeSignJson(agent, args);
            default:
                throw new IllegalArgumentException("Unknown mc_ai_interact action: " + action);
        }
    }


    private static JsonObject readContainerJson(McpAgentPlayer agent, BlockPos pos)
    {
        Inventory inv = agent.resolveContainer(pos);

        if (inv == null)
        {
            throw new IllegalArgumentException("No container inventory at " + pos.toShortString());
        }

        JsonArray slots = new JsonArray();

        for (int i = 0; i < inv.size(); i++)
        {
            ItemStack stack = inv.getStack(i);

            if (!stack.isEmpty())
            {
                slots.add(serializeItemStack(i, stack));
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("size", inv.size());
        out.add("items", slots);

        return out;
    }


    private static JsonObject writeContainerJson(McpAgentPlayer agent, JsonObject args)
    {
        BlockPos pos = readBlockPos(args);
        Inventory inv = agent.resolveContainer(pos);

        if (inv == null)
        {
            throw new IllegalArgumentException("No container inventory at " + pos.toShortString());
        }

        int slot = MinecraftServerTools.requireInt(args, "slot");

        if (slot < 0 || slot >= inv.size())
        {
            throw new IllegalArgumentException("Slot out of range (0.." + (inv.size() - 1) + "): " + slot);
        }

        ItemStack stack = parseItemArg(agent.getServerWorld(), args);
        inv.setStack(slot, stack);
        inv.markDirty();

        JsonObject out = new JsonObject();
        out.addProperty("slot", slot);
        out.addProperty("item", Registries.ITEM.getId(stack.getItem()).toString());
        out.addProperty("count", stack.getCount());

        return out;
    }


    private static JsonObject readSignJson(McpAgentPlayer agent, BlockPos pos)
    {
        SignBlockEntity sign = agent.requireSign(pos);
        JsonObject out = new JsonObject();
        out.add("front", signTextToJson(sign.getFrontText()));
        out.add("back", signTextToJson(sign.getBackText()));
        out.addProperty("waxed", sign.isWaxed());

        return out;
    }


    private static JsonObject signTextToJson(SignText text)
    {
        JsonArray lines = new JsonArray();

        for (int i = 0; i < 4; i++)
        {
            lines.add(text.getMessage(i, false).getString());
        }

        JsonObject out = new JsonObject();
        out.add("lines", lines);
        out.addProperty("color", text.getColor().getName());
        out.addProperty("glowing", text.isGlowing());

        return out;
    }


    private static JsonObject writeSignJson(McpAgentPlayer agent, JsonObject args)
    {
        BlockPos pos = readBlockPos(args);
        boolean front = !args.has("front") || args.get("front").getAsBoolean();
        List<String> lines = new ArrayList<>();

        if (args.has("lines") && args.get("lines").isJsonArray())
        {
            for (JsonElement elem : args.getAsJsonArray("lines"))
            {
                lines.add(elem.getAsString());
            }
        }

        String color = args.has("color") ? args.get("color").getAsString() : null;
        Boolean glowing = args.has("glowing") ? args.get("glowing").getAsBoolean() : null;

        agent.writeSign(pos, front, lines, color, glowing);

        return readSignJson(agent, pos);
    }


    private static JsonObject handleAiInventory(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("mc_ai_inventory:" + action);
        McpAgentPlayer agent = McpAgentManager.getInstance().getOrSpawnAgent(server);

        switch (action)
        {
            case "list":
                return listInventoryJson(agent);
            case "give":
            {
                ItemStack stack = parseItemArg(agent.getServerWorld(), args);
                boolean inserted = agent.getInventory().insertStack(stack);
                JsonObject out = new JsonObject();
                out.addProperty("inserted", inserted);
                out.addProperty("remaining", stack.getCount());

                return out;
            }
            case "set_slot":
            {
                int slot = MinecraftServerTools.requireInt(args, "slot");

                if (slot < 0 || slot >= agent.getInventory().size())
                {
                    throw new IllegalArgumentException("Inventory slot out of range: " + slot);
                }

                ItemStack stack = parseItemArg(agent.getServerWorld(), args);
                agent.getInventory().setStack(slot, stack);

                return listInventoryJson(agent);
            }
            case "select_slot":
            {
                int slot = MinecraftServerTools.requireInt(args, "slot");

                if (slot < 0 || slot > 8)
                {
                    throw new IllegalArgumentException("Hotbar slot must be 0..8: " + slot);
                }

                agent.getInventory().selectedSlot = slot;
                JsonObject out = new JsonObject();
                out.addProperty("selectedSlot", agent.getInventory().selectedSlot);
                out.addProperty("mainHand", Registries.ITEM.getId(agent.getMainHandStack().getItem()).toString());

                return out;
            }
            case "equip":
            {
                String slotName = MinecraftServerTools.requireString(args, "equipSlot").toLowerCase();
                EquipmentSlot equipSlot = parseEquipmentSlot(slotName);
                ItemStack stack = parseItemArg(agent.getServerWorld(), args);
                agent.equipStack(equipSlot, stack);

                JsonObject out = new JsonObject();
                out.addProperty("equipSlot", equipSlot.getName());
                out.addProperty("item", Registries.ITEM.getId(stack.getItem()).toString());
                out.addProperty("count", stack.getCount());

                return out;
            }
            case "clear":
            {
                agent.clearAllInventory();
                JsonObject out = new JsonObject();
                out.addProperty("cleared", true);

                return out;
            }
            default:
                throw new IllegalArgumentException("Unknown mc_ai_inventory action: " + action);
        }
    }


    private static JsonObject listInventoryJson(McpAgentPlayer agent)
    {
        JsonArray items = new JsonArray();

        for (int i = 0; i < agent.getInventory().size(); i++)
        {
            ItemStack stack = agent.getInventory().getStack(i);

            if (!stack.isEmpty())
            {
                items.add(serializeItemStack(i, stack));
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("selectedSlot", agent.getInventory().selectedSlot);
        out.add("items", items);

        return out;
    }


    private static JsonObject serializeItemStack(int slot, ItemStack stack)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("slot", slot);
        obj.addProperty("item", Registries.ITEM.getId(stack.getItem()).toString());
        obj.addProperty("count", stack.getCount());

        return obj;
    }


    private static ItemStack parseItemArg(ServerWorld world, JsonObject args)
    {
        if (!args.has("item") || args.get("item").isJsonNull() || args.get("item").getAsString().isEmpty())
        {
            return ItemStack.EMPTY;
        }

        String itemSpec = args.get("item").getAsString();
        int count = args.has("count") ? Math.max(0, Math.min(64, args.get("count").getAsInt())) : 1;

        if (count == 0 || "minecraft:air".equals(itemSpec) || "air".equals(itemSpec))
        {
            return ItemStack.EMPTY;
        }

        try
        {
            ItemStringReader reader = new ItemStringReader(world.getRegistryManager());
            ItemStringReader.ItemResult parsed = reader.consume(new StringReader(itemSpec));
            ItemStack stack = new ItemStack(parsed.item(), count);
            stack.applyChanges(parsed.components());

            return stack;
        }
        catch (Exception e)
        {
            Identifier id = Identifier.tryParse(itemSpec);
            Item item = id == null ? null : Registries.ITEM.getOrEmpty(id).orElse(null);

            if (item == null)
            {
                throw new IllegalArgumentException("Invalid item specification: " + itemSpec, e);
            }

            return new ItemStack(item, count);
        }
    }


    private static EquipmentSlot parseEquipmentSlot(String name)
    {
        return switch (name)
        {
            case "mainhand", "main_hand" -> EquipmentSlot.MAINHAND;
            case "offhand", "off_hand" -> EquipmentSlot.OFFHAND;
            case "head", "helmet" -> EquipmentSlot.HEAD;
            case "chest", "chestplate" -> EquipmentSlot.CHEST;
            case "legs", "leggings" -> EquipmentSlot.LEGS;
            case "feet", "boots" -> EquipmentSlot.FEET;
            default -> throw new IllegalArgumentException("Unknown equipSlot: " + name);
        };
    }


    private static BlockPos readBlockPos(JsonObject args)
    {
        return new BlockPos(
            MinecraftServerTools.requireInt(args, "x"),
            MinecraftServerTools.requireInt(args, "y"),
            MinecraftServerTools.requireInt(args, "z")
        );
    }


    private static Hand parseHand(JsonObject args)
    {
        if (args.has("hand") && "off".equalsIgnoreCase(args.get("hand").getAsString()))
        {
            return Hand.OFF_HAND;
        }

        return Hand.MAIN_HAND;
    }


    private static Direction parseDirection(JsonObject args)
    {
        if (!args.has("face") || args.get("face").getAsString().isEmpty())
        {
            return Direction.UP;
        }

        Direction dir = Direction.byName(args.get("face").getAsString().toLowerCase());

        if (dir == null)
        {
            throw new IllegalArgumentException("Invalid block face: " + args.get("face").getAsString());
        }

        return dir;
    }


    private static JsonObject actionResultJson(BlockPos pos, ActionResult res)
    {
        JsonObject out = new JsonObject();
        out.addProperty("result", res.name());
        out.addProperty("x", pos.getX());
        out.addProperty("y", pos.getY());
        out.addProperty("z", pos.getZ());

        return out;
    }


    private static JsonObject aiPlayerSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "spawn | despawn | status | set_visible | move | teleport | look_at | fly | chat | command | chunk_ticket",
            "x", "number", "Target X (spawn, teleport, look_at)",
            "y", "number", "Target Y (spawn, teleport, look_at)",
            "z", "number", "Target Z (spawn, teleport, look_at)",
            "dx", "number", "Delta X (move)",
            "dy", "number", "Delta Y (move)",
            "dz", "number", "Delta Z (move)",
            "yaw", "number", "Yaw degrees",
            "pitch", "number", "Pitch degrees",
            "steps", "integer", "Interpolation tick steps for move (default 1)",
            "dimension", "string", "Target dimension ID",
            "visible", "boolean", "Avatar visibility (false enables ghost mode)",
            "flying", "boolean", "Flying toggle (fly)",
            "message", "string", "Chat message (chat)",
            "command", "string", "Server command without leading slash (command)",
            "radius", "integer", "Chunk ticket radius 0..8 (chunk_ticket)"
        );
    }


    private static JsonObject aiInteractSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "use_block | place_block | break_block | use_item | interact_entity | redstone_toggle | container_get | container_set | sign_get | sign_set",
            "x", "integer", "Block X",
            "y", "integer", "Block Y",
            "z", "integer", "Block Z",
            "face", "string", "Block face: up | down | north | south | east | west",
            "hand", "string", "main | off",
            "sneak", "boolean", "Sneak while interacting",
            "uuid", "string", "Target entity UUID (interact_entity)",
            "attack", "boolean", "Attack entity instead of interact",
            "slot", "integer", "Container slot (container_set)",
            "item", "string", "Item ID or item string (container_set)",
            "count", "integer", "Stack count (container_set)",
            "front", "boolean", "Sign side front=true / back=false (sign_set)",
            "color", "string", "Sign dye color (sign_set)",
            "glowing", "boolean", "Sign glowing ink (sign_set)"
        );
        JsonObject lines = new JsonObject();
        lines.addProperty("type", "array");
        lines.addProperty("description", "Up to 4 sign lines (sign_set)");
        schema.getAsJsonObject("properties").add("lines", lines);

        return schema;
    }


    private static JsonObject aiInventorySchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "list | give | set_slot | select_slot | equip | clear",
            "slot", "integer", "Inventory slot (set_slot) or hotbar 0..8 (select_slot)",
            "equipSlot", "string", "mainhand | offhand | head | chest | legs | feet (equip)",
            "item", "string", "Item ID or item string (give, set_slot, equip)",
            "count", "integer", "Stack count 0..64"
        );
    }
}
