package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.StringReader;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.utils.StructureSaver;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-side Minecraft world building and spatial scanning MCP tools.
 */
public class MinecraftWorldMcpTools
{
    public static final int MAX_BUILD_BLOCKS = 65_536;
    public static final int MAX_SCAN_BLOCKS = 32_768;


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "mc_world_build",
            "Bulk set-building in a Minecraft world (fill, hollow_box, replace, clone, clear, sphere; capped at 65,536 blocks).",
            true,
            worldBuildSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleWorldBuild(MinecraftServerTools.requireServer(), args)).toString())
        ));

        registry.register(new McpTool(
            "mc_world_scan",
            "Scan terrain heightmap, find blocks by ID substring, slice a bounded 3D region, or inspect biome (capped at 32,768 blocks).",
            false,
            worldScanSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnServer(() -> handleWorldScan(MinecraftServerTools.requireServer(), args)).toString())
        ));
    }


    public static long validateBoxVolume(int x1, int y1, int z1, int x2, int y2, int z2, int maxBlocks)
    {
        long dx = Math.abs((long) x2 - x1) + 1L;
        long dy = Math.abs((long) y2 - y1) + 1L;
        long dz = Math.abs((long) z2 - z1) + 1L;
        long vol = dx * dy * dz;

        if (vol > maxBlocks)
        {
            throw new IllegalArgumentException("Region volume " + vol + " exceeds limit of " + maxBlocks + " blocks");
        }

        return vol;
    }


    private static JsonObject handleWorldBuild(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        ServerWorld world = MinecraftServerTools.resolveWorld(server, args);

        if ("sphere".equals(action))
        {
            return buildSphere(world, args);
        }

        int x1 = MinecraftServerTools.requireInt(args, "x1");
        int y1 = MinecraftServerTools.requireInt(args, "y1");
        int z1 = MinecraftServerTools.requireInt(args, "z1");
        int x2 = MinecraftServerTools.requireInt(args, "x2");
        int y2 = MinecraftServerTools.requireInt(args, "y2");
        int z2 = MinecraftServerTools.requireInt(args, "z2");
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        validateBoxVolume(minX, minY, minZ, maxX, maxY, maxZ, MAX_BUILD_BLOCKS);

        if ("clear".equals(action))
        {
            int cleared = StructureSaver.clear(world, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));

            return countResult(action, "cleared", cleared);
        }

        if ("clone".equals(action))
        {
            return cloneRegion(world, args, minX, minY, minZ, maxX, maxY, maxZ);
        }

        BlockState state = parseBlockState(world, MinecraftServerTools.requireString(args, "block"));

        if ("fill".equals(action) || "hollow_box".equals(action))
        {
            return fillOrHollowBox(world, action, state, minX, minY, minZ, maxX, maxY, maxZ);
        }

        if ("replace".equals(action))
        {
            BlockState filter = parseBlockState(world, MinecraftServerTools.requireString(args, "filterBlock"));

            return replaceBlocks(world, state, filter, minX, minY, minZ, maxX, maxY, maxZ);
        }

        throw new IllegalArgumentException("Unsupported world_build action: " + action);
    }


    private static JsonObject buildSphere(ServerWorld world, JsonObject args)
    {
        int cx = MinecraftServerTools.requireInt(args, "x");
        int cy = MinecraftServerTools.requireInt(args, "y");
        int cz = MinecraftServerTools.requireInt(args, "z");
        int r = MinecraftServerTools.requireInt(args, "radius");
        boolean hollow = BbsAnimationMcpTools.optionalBool(args, "hollow", false);
        validateBoxVolume(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, MAX_BUILD_BLOCKS);
        BlockState state = parseBlockState(world, MinecraftServerTools.requireString(args, "block"));
        int placed = 0;
        int r2 = r * r;
        int inner2 = hollow ? Math.max(0, (r - 1) * (r - 1)) : -1;

        for (int x = cx - r; x <= cx + r; x++)
        {
            for (int y = cy - r; y <= cy + r; y++)
            {
                for (int z = cz - r; z <= cz + r; z++)
                {
                    int d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz);

                    if (d2 <= r2 && (!hollow || d2 >= inner2))
                    {
                        world.setBlockState(new BlockPos(x, y, z), state, Block.NOTIFY_ALL);
                        placed++;
                    }
                }
            }
        }

        return countResult("sphere", "placed", placed);
    }


    private static JsonObject cloneRegion(ServerWorld world, JsonObject args, int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
    {
        int destX = MinecraftServerTools.requireInt(args, "destX");
        int destY = MinecraftServerTools.requireInt(args, "destY");
        int destZ = MinecraftServerTools.requireInt(args, "destZ");
        boolean skipAir = BbsAnimationMcpTools.optionalBool(args, "skipAir", false);
        int dx = maxX - minX + 1;
        int dy = maxY - minY + 1;
        int dz = maxZ - minZ + 1;
        BlockState[] snapshot = new BlockState[dx * dy * dz];
        int idx = 0;

        for (int x = minX; x <= maxX; x++)
        {
            for (int y = minY; y <= maxY; y++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    snapshot[idx++] = world.getBlockState(new BlockPos(x, y, z));
                }
            }
        }

        idx = 0;
        int copied = 0;

        for (int ox = 0; ox < dx; ox++)
        {
            for (int oy = 0; oy < dy; oy++)
            {
                for (int oz = 0; oz < dz; oz++)
                {
                    BlockState st = snapshot[idx++];

                    if (skipAir && st.isAir())
                    {
                        continue;
                    }

                    world.setBlockState(new BlockPos(destX + ox, destY + oy, destZ + oz), st, Block.NOTIFY_ALL);
                    copied++;
                }
            }
        }

        return countResult("clone", "copied", copied);
    }


    private static JsonObject fillOrHollowBox(ServerWorld world, String action, BlockState state, int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
    {
        boolean hollow = "hollow_box".equals(action);
        int placed = 0;

        for (int x = minX; x <= maxX; x++)
        {
            for (int y = minY; y <= maxY; y++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    if (hollow && x > minX && x < maxX && y > minY && y < maxY && z > minZ && z < maxZ)
                    {
                        continue;
                    }

                    world.setBlockState(new BlockPos(x, y, z), state, Block.NOTIFY_ALL);
                    placed++;
                }
            }
        }

        return countResult(action, "placed", placed);
    }


    private static JsonObject replaceBlocks(ServerWorld world, BlockState state, BlockState filter, int minX, int minY, int minZ, int maxX, int maxY, int maxZ)
    {
        int replaced = 0;

        for (int x = minX; x <= maxX; x++)
        {
            for (int y = minY; y <= maxY; y++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    BlockPos pos = new BlockPos(x, y, z);

                    if (world.getBlockState(pos).isOf(filter.getBlock()))
                    {
                        world.setBlockState(pos, state, Block.NOTIFY_ALL);
                        replaced++;
                    }
                }
            }
        }

        return countResult("replace", "replaced", replaced);
    }


    private static JsonObject countResult(String action, String field, int count)
    {
        JsonObject out = new JsonObject();
        out.addProperty("action", action);
        out.addProperty(field, count);

        return out;
    }


    private static JsonObject handleWorldScan(MinecraftServer server, JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action");
        ServerWorld world = MinecraftServerTools.resolveWorld(server, args);

        if ("biome".equals(action))
        {
            BlockPos pos = new BlockPos(
                MinecraftServerTools.requireInt(args, "x"),
                MinecraftServerTools.requireInt(args, "y"),
                MinecraftServerTools.requireInt(args, "z")
            );
            String biome = world.getBiome(pos).getKey().map((k) -> k.getValue().toString()).orElse("unknown");
            JsonObject out = new JsonObject();
            out.addProperty("biome", biome);
            out.addProperty("topY", world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos.getX(), pos.getZ()));

            return out;
        }

        if ("heightmap".equals(action))
        {
            int cx = MinecraftServerTools.requireInt(args, "x");
            int cz = MinecraftServerTools.requireInt(args, "z");
            int radius = args.has("radius") && !args.get("radius").isJsonNull() ? Math.min(64, Math.max(1, args.get("radius").getAsInt())) : 8;
            int step = args.has("step") && !args.get("step").isJsonNull() ? Math.max(1, args.get("step").getAsInt()) : 2;
            JsonArray samples = new JsonArray();

            for (int x = cx - radius; x <= cx + radius; x += step)
            {
                for (int z = cz - radius; z <= cz + radius; z += step)
                {
                    int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                    BlockState topState = world.getBlockState(new BlockPos(x, topY - 1, z));
                    JsonObject s = new JsonObject();
                    s.addProperty("x", x);
                    s.addProperty("y", topY);
                    s.addProperty("z", z);
                    s.addProperty("surface", Registries.BLOCK.getId(topState.getBlock()).toString());
                    samples.add(s);
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("count", samples.size());
            out.add("samples", samples);

            return out;
        }

        if ("find_blocks".equals(action))
        {
            int cx = MinecraftServerTools.requireInt(args, "x");
            int cy = MinecraftServerTools.requireInt(args, "y");
            int cz = MinecraftServerTools.requireInt(args, "z");
            int r = Math.min(15, Math.max(1, BbsAnimationMcpTools.optInt(args, "radius", 8)));
            int maxResults = args.has("maxResults") && !args.get("maxResults").isJsonNull() ? Math.min(500, args.get("maxResults").getAsInt()) : 100;
            String query = MinecraftServerTools.requireString(args, "query").toLowerCase();
            validateBoxVolume(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, MAX_SCAN_BLOCKS);
            JsonArray matches = new JsonArray();

            for (int x = cx - r; x <= cx + r && matches.size() < maxResults; x++)
            {
                for (int y = cy - r; y <= cy + r && matches.size() < maxResults; y++)
                {
                    for (int z = cz - r; z <= cz + r && matches.size() < maxResults; z++)
                    {
                        BlockState st = world.getBlockState(new BlockPos(x, y, z));
                        String id = Registries.BLOCK.getId(st.getBlock()).toString();

                        if (id.toLowerCase().contains(query))
                        {
                            JsonObject m = new JsonObject();
                            m.addProperty("x", x);
                            m.addProperty("y", y);
                            m.addProperty("z", z);
                            m.addProperty("block", id);
                            matches.add(m);
                        }
                    }
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("count", matches.size());
            out.add("matches", matches);

            return out;
        }

        if ("slice".equals(action))
        {
            int x1 = MinecraftServerTools.requireInt(args, "x1");
            int y1 = MinecraftServerTools.requireInt(args, "y1");
            int z1 = MinecraftServerTools.requireInt(args, "z1");
            int x2 = MinecraftServerTools.requireInt(args, "x2");
            int y2 = MinecraftServerTools.requireInt(args, "y2");
            int z2 = MinecraftServerTools.requireInt(args, "z2");
            int minX = Math.min(x1, x2);
            int maxX = Math.max(x1, x2);
            int minY = Math.min(y1, y2);
            int maxY = Math.max(y1, y2);
            int minZ = Math.min(z1, z2);
            int maxZ = Math.max(z1, z2);
            validateBoxVolume(minX, minY, minZ, maxX, maxY, maxZ, Math.min(4096, MAX_SCAN_BLOCKS));

            Map<String, Integer> paletteMap = new LinkedHashMap<>();
            JsonArray palette = new JsonArray();
            JsonArray indices = new JsonArray();

            for (int y = minY; y <= maxY; y++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    for (int x = minX; x <= maxX; x++)
                    {
                        String id = Registries.BLOCK.getId(world.getBlockState(new BlockPos(x, y, z)).getBlock()).toString();
                        Integer pIdx = paletteMap.get(id);

                        if (pIdx == null)
                        {
                            pIdx = palette.size();
                            paletteMap.put(id, pIdx);
                            palette.add(id);
                        }

                        indices.add(pIdx);
                    }
                }
            }

            JsonObject out = new JsonObject();
            out.addProperty("sizeX", maxX - minX + 1);
            out.addProperty("sizeY", maxY - minY + 1);
            out.addProperty("sizeZ", maxZ - minZ + 1);
            out.add("palette", palette);
            out.add("blocks", indices);

            return out;
        }

        throw new IllegalArgumentException("Unsupported world_scan action: " + action);
    }


    private static BlockState parseBlockState(ServerWorld world, String blockStr)
    {
        try
        {
            return BlockArgumentParser.block(
                world.createCommandRegistryWrapper(RegistryKeys.BLOCK),
                new StringReader(blockStr),
                true
            ).blockState();
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("Invalid block state: " + blockStr + " (" + e.getMessage() + ")", e);
        }
    }


    private static JsonObject worldBuildSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "fill | hollow_box | replace | clone | clear | sphere",
            "dimension", "string", "Optional dimension ID (default minecraft:overworld)",
            "x1", "integer", "Corner 1 X",
            "y1", "integer", "Corner 1 Y",
            "z1", "integer", "Corner 1 Z",
            "x2", "integer", "Corner 2 X",
            "y2", "integer", "Corner 2 Y",
            "z2", "integer", "Corner 2 Z",
            "x", "integer", "Sphere center X",
            "y", "integer", "Sphere center Y",
            "z", "integer", "Sphere center Z",
            "radius", "integer", "Sphere radius",
            "hollow", "boolean", "Hollow sphere flag",
            "block", "string", "Block state string (e.g. minecraft:smooth_quartz)",
            "filterBlock", "string", "For replace: source block to replace",
            "destX", "integer", "For clone: destination X",
            "destY", "integer", "For clone: destination Y",
            "destZ", "integer", "For clone: destination Z",
            "skipAir", "boolean", "For clone: skip air blocks"
        );
    }


    private static JsonObject worldScanSchema()
    {
        return MinecraftServerTools.schema(new String[] {"action"},
            "action", "string", "heightmap | find_blocks | slice | biome",
            "dimension", "string", "Optional dimension ID",
            "x", "integer", "Center X",
            "y", "integer", "Center Y",
            "z", "integer", "Center Z",
            "radius", "integer", "Search radius",
            "step", "integer", "Heightmap grid step (default 2)",
            "query", "string", "For find_blocks: block ID substring",
            "maxResults", "integer", "For find_blocks: max results (default 100)",
            "x1", "integer", "For slice: corner 1 X",
            "y1", "integer", "For slice: corner 1 Y",
            "z1", "integer", "For slice: corner 1 Z",
            "x2", "integer", "For slice: corner 2 X",
            "y2", "integer", "For slice: corner 2 Y",
            "z2", "integer", "For slice: corner 2 Z"
        );
    }
}
