package mchorse.bbs_mod.vfx.wind;

import mchorse.bbs_mod.vfx.destruction.DestructionCapture;
import mchorse.bbs_mod.vfx.forms.DestructionBlock;
import mchorse.bbs_mod.vfx.forms.DestructionBlockList;
import mchorse.bbs_mod.vfx.forms.WindForm;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Non-destructive foliage sway for a directly-placed {@link WindForm}. Removes the zone's foliage
 * from the client render only ({@code ClientWorld.setBlockState}) and draws swaying proxies in its place.
 */
public final class WindFoliage
{
    private static final DestructionBlockList PROXY = new DestructionBlockList("wind_proxy");
    private static final List<BlockPos> CUT_POS = new ArrayList<>();
    private static final List<BlockState> CUT_OLD = new ArrayList<>();

    private static boolean scanned;
    private static boolean provisional;
    private static int lastLoadedChunks;
    private static int rescanCooldown;
    private static int scanCx;
    private static int scanCy;
    private static int scanCz;
    private static double sx;
    private static double sy;
    private static double sz;
    private static int sRadius;
    private static int unseen;
    private static int healCooldown;


    public static void tick()
    {
        if (isActive() && ++unseen > 15)
        {
            restore();
        }
    }


    public static boolean isActive()
    {
        return !CUT_POS.isEmpty();
    }


    public static int scanCx()
    {
        return scanCx;
    }


    public static int scanCy()
    {
        return scanCy;
    }


    public static int scanCz()
    {
        return scanCz;
    }


    public static List<DestructionBlock> proxyBlocks()
    {
        return PROXY.getAllTyped();
    }


    public static void ensure(WindForm form, double ox, double oy, double oz, int radius)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;

        if (world == null)
        {
            return;
        }

        unseen = 0;

        if (scanned && (radius != sRadius
            || Math.abs(ox - sx) > 1.0D || Math.abs(oy - sy) > 1.0D || Math.abs(oz - sz) > 1.0D))
        {
            replaceClient(world, CUT_POS, CUT_OLD);
            reset();
        }

        int cx = (int) Math.round(ox);
        int cy = (int) Math.round(oy);
        int cz = (int) Math.round(oz);

        if (scanned && provisional && ++rescanCooldown >= 5)
        {
            rescanCooldown = 0;

            if (countLoadedChunks(world, scanCx, scanCz, sRadius) > lastLoadedChunks)
            {
                replaceClient(world, CUT_POS, CUT_OLD);
                reset();
                WindLeaves.reset();
            }
        }

        if (!scanned)
        {
            scanCx = cx;
            scanCy = cy;
            scanCz = cz;
            sx = ox;
            sy = oy;
            sz = oz;
            sRadius = radius;

            int rSq = radius * radius;
            int minChunkX = (cx - radius) >> 4;
            int maxChunkX = (cx + radius) >> 4;
            int minChunkZ = (cz - radius) >> 4;
            int maxChunkZ = (cz + radius) >> 4;
            int minY = Math.max(world.getBottomY(), cy - 8);
            int maxY = Math.min(world.getTopY() - 1, cy + 48);
            int loadedChunks = 0;
            int unloadedChunks = 0;

            List<BlockPos> cand = new ArrayList<>();
            List<BlockState> candState = new ArrayList<>();
            Set<Long> logs = new HashSet<>();
            Set<Long> leaves = new HashSet<>();

            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
            {
                int blockX0 = chunkX << 4;
                int blockX1 = blockX0 + 15;
                int nearX = Math.max(blockX0, Math.min(cx, blockX1));
                int cdx = nearX - cx;

                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
                {
                    int blockZ0 = chunkZ << 4;
                    int blockZ1 = blockZ0 + 15;
                    int nearZ = Math.max(blockZ0, Math.min(cz, blockZ1));
                    int cdz = nearZ - cz;

                    if (cdx * cdx + cdz * cdz > rSq)
                    {
                        continue;
                    }

                    WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ);

                    if (chunk == null)
                    {
                        unloadedChunks++;

                        continue;
                    }

                    loadedChunks++;

                    int minSec = chunk.getSectionIndex(minY);
                    int maxSec = chunk.getSectionIndex(maxY);
                    int xStart = Math.max(blockX0, cx - radius);
                    int xEnd = Math.min(blockX1, cx + radius);
                    int zStart = Math.max(blockZ0, cz - radius);
                    int zEnd = Math.min(blockZ1, cz + radius);

                    for (int secIdx = minSec; secIdx <= maxSec; secIdx++)
                    {
                        ChunkSection section = chunk.getSection(secIdx);

                        if (section == null || section.isEmpty())
                        {
                            continue;
                        }

                        int secBaseY = chunk.sectionIndexToCoord(secIdx) << 4;
                        int yStart = Math.max(secBaseY, minY);
                        int yEnd = Math.min(secBaseY + 15, maxY);

                        for (int y = yStart; y <= yEnd; y++)
                        {
                            int ly = y & 15;

                            for (int x = xStart; x <= xEnd; x++)
                            {
                                int lx = x & 15;
                                int ddx = x - cx;
                                int ddxSq = ddx * ddx;

                                for (int z = zStart; z <= zEnd; z++)
                                {
                                    int ddz = z - cz;

                                    if (ddxSq + ddz * ddz > rSq)
                                    {
                                        continue;
                                    }

                                    BlockState state = section.getBlockState(lx, ly, z & 15);

                                    if (state.isAir() || !DestructionCapture.isFoliage(state))
                                    {
                                        continue;
                                    }

                                    BlockPos pos = new BlockPos(x, y, z);

                                    cand.add(pos);
                                    candState.add(state);

                                    if (state.isIn(BlockTags.LOGS))
                                    {
                                        logs.add(pos.asLong());
                                    }
                                    else if (state.isIn(BlockTags.LEAVES))
                                    {
                                        leaves.add(pos.asLong());
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Set<Long> treeLogs = treeLogs(logs, leaves);

            for (int i = 0; i < cand.size(); i++)
            {
                BlockPos pos = cand.get(i);
                BlockState state = candState.get(i);

                if (state.isIn(BlockTags.LOGS) && !treeLogs.contains(pos.asLong()))
                {
                    continue;
                }

                int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                int light = DestructionCapture.captureLight(world, pos);

                PROXY.addBlock(pos.getX() - cx, pos.getY() - cy, pos.getZ() - cz, state, tint, light);
                CUT_POS.add(pos);
                CUT_OLD.add(state);
                world.setBlockState(pos, fillFor(state), 2);
            }

            provisional = unloadedChunks > 0;
            lastLoadedChunks = loadedChunks;
            rescanCooldown = 0;
            scanned = true;
            WindLeaves.reset();

            return;
        }

        if (++healCooldown >= 20)
        {
            healCooldown = 0;

            for (int i = 0; i < CUT_POS.size(); i++)
            {
                BlockPos pos = CUT_POS.get(i);
                BlockState fill = fillFor(CUT_OLD.get(i));

                if (world.getBlockState(pos) != fill)
                {
                    world.setBlockState(pos, fill, 2);
                }
            }
        }
    }


    private static BlockState fillFor(BlockState cut)
    {
        return DestructionCapture.fillFor(cut);
    }


    private static Set<Long> treeLogs(Set<Long> logs, Set<Long> leaves)
    {
        Set<Long> tree = new HashSet<>();

        if (leaves.isEmpty() || logs.isEmpty())
        {
            return tree;
        }

        Set<Long> seen = new HashSet<>();
        List<Long> body = new ArrayList<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();

        for (Long start : logs)
        {
            if (!seen.add(start))
            {
                continue;
            }

            body.clear();
            queue.clear();
            queue.add(start);
            body.add(start);

            boolean leafy = false;

            while (!queue.isEmpty())
            {
                long cur = queue.poll();
                int bx = BlockPos.unpackLongX(cur);
                int by = BlockPos.unpackLongY(cur);
                int bz = BlockPos.unpackLongZ(cur);

                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dy = -1; dy <= 1; dy++)
                    {
                        for (int dz = -1; dz <= 1; dz++)
                        {
                            if (dx == 0 && dy == 0 && dz == 0)
                            {
                                continue;
                            }

                            long nb = BlockPos.asLong(bx + dx, by + dy, bz + dz);

                            if (leaves.contains(nb))
                            {
                                leafy = true;
                            }
                            else if (logs.contains(nb) && seen.add(nb))
                            {
                                queue.add(nb);
                                body.add(nb);
                            }
                        }
                    }
                }
            }

            if (leafy)
            {
                tree.addAll(body);
            }
        }

        return tree;
    }


    public static void restore()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world != null)
        {
            replaceClient(mc.world, CUT_POS, CUT_OLD);
        }

        reset();
    }


    private static void replaceClient(ClientWorld world, List<BlockPos> pos, List<BlockState> old)
    {
        for (int i = 0; i < pos.size(); i++)
        {
            if (world.getBlockState(pos.get(i)) == fillFor(old.get(i)))
            {
                world.setBlockState(pos.get(i), old.get(i), 2);
            }
        }
    }


    private static int countLoadedChunks(ClientWorld world, int cx, int cz, int radius)
    {
        int rSq = radius * radius;
        int loaded = 0;

        for (int chunkX = (cx - radius) >> 4; chunkX <= (cx + radius) >> 4; chunkX++)
        {
            int nearX = Math.max(chunkX << 4, Math.min(cx, (chunkX << 4) + 15));
            int cdx = nearX - cx;

            for (int chunkZ = (cz - radius) >> 4; chunkZ <= (cz + radius) >> 4; chunkZ++)
            {
                int nearZ = Math.max(chunkZ << 4, Math.min(cz, (chunkZ << 4) + 15));
                int cdz = nearZ - cz;

                if (cdx * cdx + cdz * cdz <= rSq && world.getChunkManager().getWorldChunk(chunkX, chunkZ) != null)
                {
                    loaded++;
                }
            }
        }

        return loaded;
    }


    private static void reset()
    {
        PROXY.clearBlocks();
        CUT_POS.clear();
        CUT_OLD.clear();
        scanned = false;
        provisional = false;
        lastLoadedChunks = 0;
        rescanCooldown = 0;
    }


    private WindFoliage()
    {}
}
