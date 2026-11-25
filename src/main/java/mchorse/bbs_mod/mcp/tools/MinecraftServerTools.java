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

/**
 * Common and server-side Minecraft MCP tools.
 */
public class MinecraftServerTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_get_status",
            "Get Minecraft server/world status, players, time, and weather.",
            false,
            objectSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> getStatusJson(requireServer())).toString())
        ));

        registry.register(new McpTool(
            "mc_run_command",
            "Execute a Minecraft server command and return captured output lines.",
            true,
            schemaWithProps(new String[]{"command"}, "command", "string", "Command string without leading slash"),
            (args) ->
            {
                String command = requireString(args, "command");
                JsonObject res = McpDispatcher.runOnServer(() -> runCommand(requireServer(), command));

                return McpProtocol.textResult(res.toString());
            }
        ));

        registry.register(new McpTool(
            "mc_get_block",
            "Inspect block state and block entity NBT at coordinates.",
            false,
            coordsSchema(false),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> getBlock(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_set_block",
            "Set a block state at coordinates.",
            true,
            coordsSchema(true),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> setBlock(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_list_entities",
            "List entities within a radius around coordinates or the first player.",
            false,
            entityQuerySchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> listEntities(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_spawn_entity",
            "Summon an entity at coordinates with optional SNBT.",
            true,
            spawnEntitySchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> spawnEntity(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_modify_entity",
            "Move, rotate, merge NBT, or remove an entity by UUID.",
            true,
            modifyEntitySchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> modifyEntity(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_teleport_player",
            "Teleport a player to coordinates and optional yaw/pitch.",
            true,
            teleportSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> teleportPlayer(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_get_logs",
            "Read the last N lines of logs/latest.log.",
            false,
            schemaWithProps(new String[]{}, "lines", "integer", "Number of tail lines (default 100, max 500)"),
            (args) -> getLogs(args)
        ));

        registry.register(new McpTool(
            "mc_set_time",
            "Set world time of day (day, noon, night, midnight, or integer ticks).",
            true,
            setTimeSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> setTime(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_set_weather",
            "Set world weather (clear, rain, thunder) and optional duration in ticks.",
            true,
            setWeatherSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> setWeather(requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_player_hide",
            "Toggle player invisibility so the local player does not photobomb film renders.",
            true,
            hidePlayerSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> hidePlayer(requireServer(), args)).toString())
        ));

        MinecraftWorldMcpTools.register(registry);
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


    private static JsonObject hidePlayerSchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "hidden", "boolean", "True to hide player, false to show (default true)");
        addProp(props, "player", "string", "Optional player name");

        return schema;
    }


    private static JsonObject setTimeSchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "time", "string", "day | noon | night | midnight | ticks");
        addProp(props, "dimension", "string", "Optional dimension ID");
        setRequired(schema, "time");

        return schema;
    }


    private static JsonObject setWeatherSchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "weather", "string", "clear | rain | thunder");
        addProp(props, "duration", "integer", "Duration in ticks (default 6000)");
        addProp(props, "dimension", "string", "Optional dimension ID");
        setRequired(schema, "weather");

        return schema;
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


    private static JsonObject schemaWithProps(String[] required, String name, String type, String desc)
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, name, type, desc);
        setRequired(schema, required);

        return schema;
    }


    private static JsonObject coordsSchema(boolean withBlock)
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "x", "integer", "X coordinate");
        addProp(props, "y", "integer", "Y coordinate");
        addProp(props, "z", "integer", "Z coordinate");
        addProp(props, "dimension", "string", "Dimension ID (default minecraft:overworld)");

        if (withBlock)
        {
            addProp(props, "block", "string", "Block state string (e.g. minecraft:stone)");
            setRequired(schema, "x", "y", "z", "block");
        }
        else
        {
            setRequired(schema, "x", "y", "z");
        }

        return schema;
    }


    private static JsonObject entityQuerySchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "x", "number", "Center X");
        addProp(props, "y", "number", "Center Y");
        addProp(props, "z", "number", "Center Z");
        addProp(props, "radius", "number", "Search radius (default 32)");
        addProp(props, "limit", "integer", "Max entities (default 50)");
        addProp(props, "dimension", "string", "Dimension ID");

        return schema;
    }


    private static JsonObject spawnEntitySchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "type", "string", "Entity type ID (e.g. minecraft:pig)");
        addProp(props, "x", "number", "Spawn X");
        addProp(props, "y", "number", "Spawn Y");
        addProp(props, "z", "number", "Spawn Z");
        addProp(props, "dimension", "string", "Dimension ID");
        addProp(props, "nbt", "string", "Optional SNBT compound");
        setRequired(schema, "type", "x", "y", "z");

        return schema;
    }


    private static JsonObject modifyEntitySchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "uuid", "string", "Entity UUID");
        addProp(props, "x", "number", "New X");
        addProp(props, "y", "number", "New Y");
        addProp(props, "z", "number", "New Z");
        addProp(props, "yaw", "number", "New yaw");
        addProp(props, "pitch", "number", "New pitch");
        addProp(props, "nbt", "string", "SNBT patch");
        addProp(props, "remove", "boolean", "Discard entity if true");
        setRequired(schema, "uuid");

        return schema;
    }


    private static JsonObject teleportSchema()
    {
        JsonObject schema = objectSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        addProp(props, "player", "string", "Player name (optional, defaults to first online player)");
        addProp(props, "x", "number", "Target X");
        addProp(props, "y", "number", "Target Y");
        addProp(props, "z", "number", "Target Z");
        addProp(props, "yaw", "number", "Target yaw");
        addProp(props, "pitch", "number", "Target pitch");
        addProp(props, "dimension", "string", "Target dimension ID");
        setRequired(schema, "x", "y", "z");

        return schema;
    }
}
