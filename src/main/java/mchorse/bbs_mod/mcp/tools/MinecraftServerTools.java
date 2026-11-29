package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.StringReader;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Consolidated common/server Minecraft MCP tools: mc_world, mc_entity, and mc_command.
 */
public class MinecraftServerTools
{
    private static volatile Supplier<JsonObject> clientStatusFallback;


    public static void setClientStatusFallback(Supplier<JsonObject> fallback)
    {
        clientStatusFallback = fallback;
    }


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_world",
            "Inspect, edit, scan, or build in the Minecraft world (status, get_block, set_block, fill, hollow_box, replace, clone, clear, sphere, heightmap, find_blocks, slice, biome, set_time, set_weather, logs).",
            true,
            mcWorldSchema(),
            (args) -> dispatchWorld(args)
        ));

        registry.register(new McpTool(
            "mc_entity",
            "Query, spawn, modify, remove entities, or teleport/hide players (list, spawn, modify, remove, teleport_player, hide_player).",
            true,
            mcEntitySchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleEntity(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_command",
            "Execute a Minecraft server command and return captured output lines.",
            true,
            schema(new String[]{"command"}, "command", "string", "Command string without leading slash"),
            (args) ->
            {
                String command = requireString(args, "command");
                JsonObject res = McpDispatcher.runOnServer(() -> runCommand(requireServer(), command));

                return McpProtocol.textResult(res.toString());
            }
        ));
    }


    private static JsonObject dispatchWorld(JsonObject args)
    {
        String action = McpToolHelpers.optionalString(args, "action", "status").toLowerCase();

        if ("logs".equals(action))
        {
            return getLogs(args);
        }

        if ("status".equals(action) && McpDispatcher.getServer() == null && clientStatusFallback != null)
        {
            return McpProtocol.textResult(McpDispatcher.runOnClient(clientStatusFallback).toString());
        }

        return McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleWorld(requireServer(), action, args)).toString());
    }


    private static JsonObject handleWorld(MinecraftServer server, String action, JsonObject args)
    {
        return switch (action)
        {
            case "status" -> getStatusJson(server);
            case "get_block" -> getBlock(server, args);
            case "set_block" -> setBlock(server, args);
            case "set_time" -> setTime(server, args);
            case "set_weather" -> setWeather(server, args);
            case "fill", "hollow_box", "replace", "clone", "clear", "sphere" -> MinecraftWorldMcpTools.handleWorldBuild(server, args);
            case "heightmap", "find_blocks", "slice", "biome" -> MinecraftWorldMcpTools.handleWorldScan(server, args);
            default -> throw new IllegalArgumentException("Unknown mc_world action: " + action);
        };
    }


    private static JsonObject handleEntity(MinecraftServer server, JsonObject args)
    {
        String action = requireString(args, "action").toLowerCase();

        return switch (action)
        {
            case "list" -> listEntities(server, args);
            case "spawn" -> spawnEntity(server, args);
            case "modify" -> modifyEntity(server, args);
            case "remove" ->
            {
                JsonObject rmArgs = args.deepCopy();
                rmArgs.addProperty("remove", true);
                yield modifyEntity(server, rmArgs);
            }
            case "teleport_player" -> teleportPlayer(server, args);
            case "hide_player" -> hidePlayer(server, args);
            default -> throw new IllegalArgumentException("Unknown mc_entity action: " + action);
        };
    }


    public static MinecraftServer requireServer()
    {
        MinecraftServer server = McpDispatcher.getServer();

        if (server == null)
        {
            throw new IllegalStateException("Minecraft server is not running");
        }

        return server;
    }


    public static JsonObject getStatusJson(MinecraftServer server)
    {
        ServerWorld overworld = server.getOverworld();
        JsonObject out = new JsonObject();
        out.addProperty("running", true);
        out.addProperty("playerCount", server.getCurrentPlayerCount());
        out.addProperty("maxPlayers", server.getMaxPlayerCount());
        out.addProperty("ticks", server.getTicks());

        if (overworld != null)
        {
            out.addProperty("timeOfDay", overworld.getTimeOfDay());
            out.addProperty("raining", overworld.isRaining());
            out.addProperty("thundering", overworld.isThundering());
        }

        JsonArray players = new JsonArray();

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
        {
            JsonObject po = new JsonObject();
            po.addProperty("name", p.getName().getString());
            po.addProperty("uuid", p.getUuidAsString());
            po.addProperty("dimension", p.getWorld().getRegistryKey().getValue().toString());
            po.addProperty("x", p.getX());
            po.addProperty("y", p.getY());
            po.addProperty("z", p.getZ());
            po.addProperty("yaw", p.getYaw());
            po.addProperty("pitch", p.getPitch());
            po.addProperty("gamemode", p.interactionManager.getGameMode().getName());
            players.add(po);
        }

        out.add("players", players);
        out.add("aiPlayer", McpAiPlayerTools.buildAiPlayerStatus(server));

        return out;
    }


    private static JsonObject runCommand(MinecraftServer server, String command)
    {
        List<String> lines = new ArrayList<>();
        CommandOutput capture = new CommandOutput()
        {
            @Override
            public void sendMessage(Text message)
            {
                lines.add(message.getString());
            }


            @Override
            public boolean shouldReceiveFeedback()
            {
                return true;
            }


            @Override
            public boolean shouldTrackOutput()
            {
                return true;
            }


            @Override
            public boolean shouldBroadcastConsoleToOps()
            {
                return false;
            }
        };

        ServerWorld world = server.getOverworld();
        ServerCommandSource source = new ServerCommandSource(
            capture,
            Vec3d.ZERO,
            Vec2f.ZERO,
            world,
            4,
            "BBS-MCP",
            Text.literal("BBS-MCP"),
            server,
            null
        );

        String normalized = command.startsWith("/") ? command.substring(1) : command;
        server.getCommandManager().executeWithPrefix(source, normalized);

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


    private static JsonObject getBlock(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        BlockPos pos = new BlockPos(requireInt(args, "x"), requireInt(args, "y"), requireInt(args, "z"));
        BlockState state = world.getBlockState(pos);
        BlockEntity be = world.getBlockEntity(pos);

        JsonObject out = new JsonObject();
        out.addProperty("block", Registries.BLOCK.getId(state.getBlock()).toString());
        out.addProperty("state", state.toString());

        if (be != null)
        {
            out.addProperty("nbt", be.createNbt(world.getRegistryManager()).toString());
        }

        return out;
    }


    private static JsonObject setBlock(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        BlockPos pos = new BlockPos(requireInt(args, "x"), requireInt(args, "y"), requireInt(args, "z"));
        String blockStr = requireString(args, "block");

        try
        {
            BlockArgumentParser.BlockResult parsed = BlockArgumentParser.block(
                world.createCommandRegistryWrapper(RegistryKeys.BLOCK),
                new StringReader(blockStr),
                true
            );
            boolean changed = world.setBlockState(pos, parsed.blockState(), Block.NOTIFY_ALL);

            if (parsed.nbt() != null)
            {
                BlockEntity be = world.getBlockEntity(pos);

                if (be != null)
                {
                    be.read(parsed.nbt(), world.getRegistryManager());
                    be.markDirty();
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("changed", changed);
            out.addProperty("block", Registries.BLOCK.getId(parsed.blockState().getBlock()).toString());

            return out;
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("Invalid block specification: " + e.getMessage(), e);
        }
    }


    private static JsonObject listEntities(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        double radius = args.has("radius") ? args.get("radius").getAsDouble() : 32D;
        int limit = args.has("limit") ? Math.min(200, Math.max(1, args.get("limit").getAsInt())) : 50;

        Vec3d center = resolveCenter(server, args);
        Box box = new Box(
            center.x - radius, center.y - radius, center.z - radius,
            center.x + radius, center.y + radius, center.z + radius
        );

        List<Entity> entities = world.getOtherEntities(null, box);
        JsonArray arr = new JsonArray();
        int count = 0;

        for (Entity e : entities)
        {
            if (count >= limit)
            {
                break;
            }

            JsonObject eo = new JsonObject();
            eo.addProperty("uuid", e.getUuidAsString());
            eo.addProperty("type", Registries.ENTITY_TYPE.getId(e.getType()).toString());
            eo.addProperty("name", e.getName().getString());
            eo.addProperty("x", e.getX());
            eo.addProperty("y", e.getY());
            eo.addProperty("z", e.getZ());
            eo.addProperty("yaw", e.getYaw());
            eo.addProperty("pitch", e.getPitch());
            arr.add(eo);
            count++;
        }

        JsonObject out = new JsonObject();
        out.addProperty("count", arr.size());
        out.add("entities", arr);

        return out;
    }


    private static JsonObject spawnEntity(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        String typeId = requireString(args, "type");
        double x = requireDouble(args, "x");
        double y = requireDouble(args, "y");
        double z = requireDouble(args, "z");

        NbtCompound nbt = new NbtCompound();

        if (args.has("nbt") && !args.get("nbt").getAsString().isEmpty())
        {
            try
            {
                nbt = StringNbtReader.parse(args.get("nbt").getAsString());
            }
            catch (Exception e)
            {
                throw new IllegalArgumentException("Invalid SNBT: " + e.getMessage(), e);
            }
        }

        nbt.putString("id", typeId);
        Entity entity = EntityType.loadEntityWithPassengers(nbt, world, (e) ->
        {
            e.refreshPositionAndAngles(x, y, z, e.getYaw(), e.getPitch());
            return e;
        });

        if (entity == null || !world.spawnNewEntityAndPassengers(entity))
        {
            throw new IllegalArgumentException("Failed to spawn entity: " + typeId);
        }

        JsonObject out = new JsonObject();
        out.addProperty("uuid", entity.getUuidAsString());
        out.addProperty("type", Registries.ENTITY_TYPE.getId(entity.getType()).toString());

        return out;
    }


    private static JsonObject modifyEntity(MinecraftServer server, JsonObject args)
    {
        UUID uuid = UUID.fromString(requireString(args, "uuid"));
        Entity target = null;

        for (ServerWorld w : server.getWorlds())
        {
            Entity found = w.getEntity(uuid);

            if (found != null)
            {
                target = found;
                break;
            }
        }

        if (target == null)
        {
            throw new IllegalArgumentException("Entity not found: " + uuid);
        }

        if (args.has("remove") && args.get("remove").getAsBoolean())
        {
            target.discard();
            JsonObject out = new JsonObject();
            out.addProperty("removed", true);

            return out;
        }

        double x = args.has("x") ? args.get("x").getAsDouble() : target.getX();
        double y = args.has("y") ? args.get("y").getAsDouble() : target.getY();
        double z = args.has("z") ? args.get("z").getAsDouble() : target.getZ();
        float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : target.getYaw();
        float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : target.getPitch();

        target.refreshPositionAndAngles(x, y, z, yaw, pitch);

        if (args.has("nbt") && !args.get("nbt").getAsString().isEmpty())
        {
            try
            {
                NbtCompound existing = target.writeNbt(new NbtCompound());
                NbtCompound patch = StringNbtReader.parse(args.get("nbt").getAsString());
                existing.copyFrom(patch);
                target.readNbt(existing);
            }
            catch (Exception e)
            {
                throw new IllegalArgumentException("Invalid SNBT: " + e.getMessage(), e);
            }
        }

        JsonObject out = new JsonObject();
        out.addProperty("uuid", target.getUuidAsString());
        out.addProperty("x", target.getX());
        out.addProperty("y", target.getY());
        out.addProperty("z", target.getZ());

        return out;
    }


    public static void assertTargetPlayerAllowed(ServerPlayerEntity player, boolean allowUserControl)
    {
        if (allowUserControl)
        {
            return;
        }

        if (player == null || !McpAgentManager.getInstance().isAgentPlayer(player))
        {
            throw new IllegalStateException("Targeting real players is disabled by default (enable mcpAllowUserControl in settings)");
        }
    }


    private static ServerPlayerEntity resolvePlayer(MinecraftServer server, JsonObject args)
    {
        McpAgentManager manager = McpAgentManager.getInstance();

        if (args.has("player") && !args.get("player").isJsonNull() && !args.get("player").getAsString().isEmpty())
        {
            String requested = args.get("player").getAsString();

            if (requested.equals(manager.getDefaultSession().getConfig().getAgentName()))
            {
                return manager.getOrSpawnAgent(server);
            }

            ServerPlayerEntity player = server.getPlayerManager().getPlayer(requested);

            if (player == null)
            {
                throw new IllegalStateException("No matching online player found: " + requested);
            }

            return player;
        }

        return manager.getOrSpawnAgent(server);
    }


    private static JsonObject teleportPlayer(MinecraftServer server, JsonObject args)
    {
        ServerPlayerEntity player = resolvePlayer(server, args);
        assertTargetPlayerAllowed(player, McpAgentManager.isUserControlAllowed());

        ServerWorld world = args.has("dimension") ? resolveWorld(server, args) : player.getServerWorld();
        double x = requireDouble(args, "x");
        double y = requireDouble(args, "y");
        double z = requireDouble(args, "z");
        float yaw = args.has("yaw") ? args.get("yaw").getAsFloat() : player.getYaw();
        float pitch = args.has("pitch") ? args.get("pitch").getAsFloat() : player.getPitch();

        if (player instanceof McpAgentPlayer agent)
        {
            agent.teleportTo(world, x, y, z, yaw, pitch);
        }
        else
        {
            player.teleport(world, x, y, z, yaw, pitch);
        }

        JsonObject out = new JsonObject();
        out.addProperty("player", player.getName().getString());
        out.addProperty("x", x);
        out.addProperty("y", y);
        out.addProperty("z", z);

        return out;
    }


    private static JsonObject setTime(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        long ticks;

        if (!args.has("time") || args.get("time").isJsonNull() || !args.get("time").isJsonPrimitive())
        {
            throw new IllegalArgumentException("Missing required parameter: time");
        }

        if (args.get("time").getAsJsonPrimitive().isNumber())
        {
            ticks = args.get("time").getAsLong();
        }
        else
        {
            String preset = args.get("time").getAsString().toLowerCase();
            ticks = switch (preset)
            {
                case "day" -> 1000L;
                case "noon" -> 6000L;
                case "night" -> 13000L;
                case "midnight" -> 18000L;
                default -> throw new IllegalArgumentException("Unknown time preset: " + preset);
            };
        }

        world.setTimeOfDay(ticks);

        JsonObject out = new JsonObject();
        out.addProperty("timeOfDay", world.getTimeOfDay());

        return out;
    }


    private static JsonObject setWeather(MinecraftServer server, JsonObject args)
    {
        ServerWorld world = resolveWorld(server, args);
        String weather = requireString(args, "weather").toLowerCase();
        int duration = args.has("duration") && !args.get("duration").isJsonNull()
            ? args.get("duration").getAsInt()
            : 6000;

        switch (weather)
        {
            case "clear" -> world.setWeather(duration, 0, false, false);
            case "rain" -> world.setWeather(0, duration, true, false);
            case "thunder" -> world.setWeather(0, duration, true, true);
            default -> throw new IllegalArgumentException("Unknown weather: " + weather);
        }

        JsonObject out = new JsonObject();
        out.addProperty("weather", weather);
        out.addProperty("duration", duration);

        return out;
    }


    private static JsonObject hidePlayer(MinecraftServer server, JsonObject args)
    {
        boolean hidden = !args.has("hidden") || args.get("hidden").isJsonNull() || args.get("hidden").getAsBoolean();
        ServerPlayerEntity player = resolvePlayer(server, args);
        assertTargetPlayerAllowed(player, McpAgentManager.isUserControlAllowed());

        if (player instanceof McpAgentPlayer agent)
        {
            McpAgentManager.getInstance().getDefaultSession().getConfig().setGhostMode(hidden);
            agent.setGhostMode(hidden);
        }
        else
        {
            player.setInvisible(hidden);
        }

        JsonObject out = new JsonObject();
        out.addProperty("player", player.getName().getString());
        out.addProperty("hidden", player.isInvisible());

        return out;
    }


    private static JsonObject getLogs(JsonObject args)
    {
        int lines = args.has("lines") ? Math.min(500, Math.max(1, args.get("lines").getAsInt())) : 100;
        File gameDir = BBSMod.getGameFolder();
        Path logPath = gameDir != null ? gameDir.toPath().resolve("logs/latest.log") : Path.of("logs/latest.log");

        if (!Files.exists(logPath))
        {
            return McpProtocol.textResult("Log file not found: " + logPath);
        }

        try
        {
            List<String> all = Files.readAllLines(logPath, StandardCharsets.UTF_8);
            int start = Math.max(0, all.size() - lines);
            String joined = String.join("\n", all.subList(start, all.size()));

            return McpProtocol.textResult(joined);
        }
        catch (Exception e)
        {
            throw new RuntimeException("Failed to read logs: " + e.getMessage(), e);
        }
    }


    public static ServerWorld resolveWorld(MinecraftServer server, JsonObject args)
    {
        if (args.has("dimension") && !args.get("dimension").getAsString().isEmpty())
        {
            Identifier id = Identifier.tryParse(args.get("dimension").getAsString());

            if (id != null)
            {
                RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, id);
                ServerWorld world = server.getWorld(key);

                if (world != null)
                {
                    return world;
                }
            }

            throw new IllegalArgumentException("Unknown dimension: " + args.get("dimension").getAsString());
        }

        return server.getOverworld();
    }


    public static Vec3d resolveCenter(MinecraftServer server, JsonObject args)
    {
        if (args.has("x") && args.has("y") && args.has("z"))
        {
            return new Vec3d(args.get("x").getAsDouble(), args.get("y").getAsDouble(), args.get("z").getAsDouble());
        }

        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();

        if (!players.isEmpty())
        {
            return players.get(0).getPos();
        }

        return Vec3d.ZERO;
    }


    public static String requireString(JsonObject args, String key)
    {
        if (!args.has(key) || args.get(key).isJsonNull() || !args.get(key).isJsonPrimitive()
            || !args.get(key).getAsJsonPrimitive().isString())
        {
            throw new IllegalArgumentException("Missing required string parameter: " + key);
        }

        return args.get(key).getAsString();
    }


    public static int requireInt(JsonObject args, String key)
    {
        if (!args.has(key) || args.get(key).isJsonNull() || !args.get(key).isJsonPrimitive()
            || !args.get(key).getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException("Missing required integer parameter: " + key);
        }

        return args.get(key).getAsInt();
    }


    public static float requireFloat(JsonObject args, String key)
    {
        if (!args.has(key) || args.get(key).isJsonNull() || !args.get(key).isJsonPrimitive()
            || !args.get(key).getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException("Missing required number parameter: " + key);
        }

        return args.get(key).getAsFloat();
    }


    public static double requireDouble(JsonObject args, String key)
    {
        if (!args.has(key) || args.get(key).isJsonNull() || !args.get(key).isJsonPrimitive()
            || !args.get(key).getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException("Missing required number parameter: " + key);
        }

        return args.get(key).getAsDouble();
    }


    public static JsonObject objectSchema()
    {
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", new JsonObject());

        return schema;
    }


    public static void addProp(JsonObject props, String name, String type, String description)
    {
        JsonObject p = new JsonObject();
        p.addProperty("type", type);
        p.addProperty("description", description);
        props.add(name, p);
    }


    public static void setRequired(JsonObject schema, String... required)
    {
        if (required.length > 0)
        {
            JsonArray req = new JsonArray();

            for (String r : required)
            {
                req.add(r);
            }

            schema.add("required", req);
        }
    }


    public static JsonObject schema(String[] required, String... triplets)
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");

        for (int i = 0; i + 2 < triplets.length; i += 3)
        {
            addProp(props, triplets[i], triplets[i + 1], triplets[i + 2]);
        }

        if (required != null && required.length > 0)
        {
            setRequired(schema, required);
        }

        return schema;
    }


    private static JsonObject mcWorldSchema()
    {
        return schema(new String[] {"action"},
            "action", "string", "status | get_block | set_block | fill | hollow_box | replace | clone | clear | sphere | heightmap | find_blocks | slice | biome | set_time | set_weather | logs",
            "dimension", "string", "Optional dimension ID (default minecraft:overworld)",
            "x", "integer", "Block/center X",
            "y", "integer", "Block/center Y",
            "z", "integer", "Block/center Z",
            "x1", "integer", "Box corner 1 X (build/slice)",
            "y1", "integer", "Box corner 1 Y",
            "z1", "integer", "Box corner 1 Z",
            "x2", "integer", "Box corner 2 X",
            "y2", "integer", "Box corner 2 Y",
            "z2", "integer", "Box corner 2 Z",
            "destX", "integer", "Clone destination X",
            "destY", "integer", "Clone destination Y",
            "destZ", "integer", "Clone destination Z",
            "block", "string", "Block state string (e.g. minecraft:stone)",
            "filterBlock", "string", "Source block to replace (for replace)",
            "radius", "integer", "Radius (sphere/heightmap/find_blocks)",
            "step", "integer", "Heightmap grid step (default 2)",
            "hollow", "boolean", "Hollow sphere flag",
            "skipAir", "boolean", "Skip air blocks when cloning",
            "query", "string", "Block ID substring (find_blocks)",
            "maxResults", "integer", "Max scan matches (default 100)",
            "time", "string", "day | noon | night | midnight | ticks (set_time)",
            "weather", "string", "clear | rain | thunder (set_weather)",
            "duration", "integer", "Weather duration in ticks (default 6000)",
            "lines", "integer", "Tail line count for logs (default 100, max 500)"
        );
    }


    private static JsonObject mcEntitySchema()
    {
        return schema(new String[] {"action"},
            "action", "string", "list | spawn | modify | remove | teleport_player | hide_player",
            "dimension", "string", "Dimension ID",
            "x", "number", "X coordinate",
            "y", "number", "Y coordinate",
            "z", "number", "Z coordinate",
            "yaw", "number", "Yaw degrees",
            "pitch", "number", "Pitch degrees",
            "radius", "number", "Query radius (list, default 32)",
            "limit", "integer", "Max entities (list, default 50)",
            "type", "string", "Entity type ID (spawn)",
            "uuid", "string", "Entity UUID (modify/remove)",
            "nbt", "string", "Optional SNBT compound (spawn/modify)",
            "remove", "boolean", "Discard entity if true",
            "player", "string", "Player name (teleport_player/hide_player)",
            "hidden", "boolean", "Hide player flag (default true)"
        );
    }
}
