package mchorse.bbs_mod.lezylight.shadow;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import mchorse.bbs_mod.lezylight.collect.GlassDispersion;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Per-light baked world occluder, cutout, and stained-glass vertex buffers.
 */
public final class OccluderCache
{
    private static final int MAX_BOXES = 20000;
    private static final int MAX_CUTOUTS = 16384;
    private static final int MAX_GLASS = 20000;
    private static final int CELL_SIZE = 4;

    private static final Map<Long, LightSlot> CACHE = new HashMap<>();
    private static final Map<Long, Entry> VOLUMES = new HashMap<>();
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final BlockPos.Mutable NEIGHBOUR = new BlockPos.Mutable();

    private static final LongArrayList CUTOUT_SCRATCH = new LongArrayList();
    private static final LongArrayList GLASS_SCRATCH = new LongArrayList();
    private static final IntArrayList GLASS_TINT_SCRATCH = new IntArrayList();

    private static boolean sawUnloadedChunk;


    /**
     * Marks any cached light occluder volume touching {@code (x, y, z)} for rebuild.
     */
    public static void invalidateAt(int x, int y, int z)
    {
        for (Entry entry : VOLUMES.values())
        {
            int dx = x - entry.centreX;
            int dy = y - entry.centreY;
            int dz = z - entry.centreZ;
            int reach = entry.radius + 1;

            if (dx * dx + dy * dy + dz * dz <= reach * reach)
            {
                entry.key = 0L;
            }
        }
    }


    /**
     * Returns whether a cached volume at {@code (cx, cy, cz, cr)} encloses {@code (bx, by, bz, r)}.
     */
    public static boolean encloses(int bx, int by, int bz, int r, int cx, int cy, int cz, int cr)
    {
        if (r > cr)
        {
            return false;
        }

        int dx = bx - cx;
        int dy = by - cy;
        int dz = bz - cz;
        int margin = cr - r;

        return dx * dx + dy * dy + dz * dz <= margin * margin;
    }


    /**
     * Returns whether obtaining occluders for {@code lightId} requires a synchronous world scan.
     */
    public static boolean needsBuild(long lightId, double x, double y, double z, float radius)
    {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        int r = (int) Math.ceil(radius);
        LightSlot slot = CACHE.get(lightId);

        if (enclosedBySlot(slot, bx, by, bz, r))
        {
            return false;
        }

        long vKey = volumeKey(bx, by, bz, r);
        Entry entry = VOLUMES.get(vKey);

        return entry == null || !entry.built || entry.key != vKey;
    }


    /**
     * Returns baked occluders for {@code lightId}, reusing shared quantized volumes with hysteresis.
     */
    public static Entry get(long lightId, World world, double x, double y, double z, float radius, int frame)
    {
        return get(lightId, world, x, y, z, radius, frame, true);
    }


    /**
     * Returns baked occluders for {@code lightId}, optionally skipping uncached builds when over budget.
     */
    public static Entry get(long lightId, World world, double x, double y, double z, float radius,
        int frame, boolean allowBuild)
    {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        int r = (int) Math.ceil(radius);
        LightSlot slot = CACHE.get(lightId);

        if (enclosedBySlot(slot, bx, by, bz, r))
        {
            slot.lastUsed = frame;
            slot.volume.lastUsed = frame;

            return slot.volume;
        }

        int qx = Math.floorDiv(bx, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int qy = Math.floorDiv(by, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int qz = Math.floorDiv(bz, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int bucketR = ((r + CELL_SIZE - 1) / CELL_SIZE) * CELL_SIZE + CELL_SIZE;
        long vKey = key(qx, qy, qz, bucketR);

        if (vKey == 0L)
        {
            vKey = 1L;
        }

        Entry entry = VOLUMES.get(vKey);

        if (entry == null || !entry.built || entry.key != vKey)
        {
            if (!allowBuild)
            {
                if (slot != null && slot.volume != null && slot.volume.built)
                {
                    slot.lastUsed = frame;
                    slot.volume.lastUsed = frame;

                    return slot.volume;
                }

                return null;
            }

            if (entry == null)
            {
                entry = new Entry();
                VOLUMES.put(vKey, entry);
            }

            entry.key = vKey;
            entry.originX = qx;
            entry.originY = qy;
            entry.originZ = qz;
            entry.centreX = qx;
            entry.centreY = qy;
            entry.centreZ = qz;
            entry.radius = bucketR;
            build(entry, world, qx, qy, qz, bucketR);
            entry.builtFrame = frame;
        }

        entry.lastUsed = frame;

        if (slot == null)
        {
            slot = new LightSlot();
            CACHE.put(lightId, slot);
        }

        slot.volume = entry;
        slot.lastUsed = frame;

        return entry;
    }


    private static boolean enclosedBySlot(LightSlot slot, int bx, int by, int bz, int r)
    {
        return slot != null && slot.volume != null && slot.volume.built && slot.volume.key != 0L
            && encloses(bx, by, bz, r, slot.volume.centreX, slot.volume.centreY, slot.volume.centreZ,
                slot.volume.radius);
    }


    private static long volumeKey(int bx, int by, int bz, int r)
    {
        int qx = Math.floorDiv(bx, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int qy = Math.floorDiv(by, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int qz = Math.floorDiv(bz, CELL_SIZE) * CELL_SIZE + CELL_SIZE / 2;
        int bucketR = ((r + CELL_SIZE - 1) / CELL_SIZE) * CELL_SIZE + CELL_SIZE;
        long vKey = key(qx, qy, qz, bucketR);

        return vKey == 0L ? 1L : vKey;
    }


    private static void build(Entry entry, World world, int bx, int by, int bz, int radius)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int boxes = 0;

        sawUnloadedChunk = false;
        CUTOUT_SCRATCH.clear();
        GLASS_SCRATCH.clear();
        GLASS_TINT_SCRATCH.clear();

        /* Concentric outward shells so budget caps clip far edges uniformly rather than one axis side. */
        for (int shell = 0; shell <= radius; shell++)
        {
            int inner = shell - 1;

            for (int dx = -shell; dx <= shell; dx++)
            {
                for (int dz = -shell; dz <= shell; dz++)
                {
                    boolean rim = Math.abs(dx) == shell || Math.abs(dz) == shell;

                    for (int dy = -shell; dy <= shell; dy++)
                    {
                        if (!rim && Math.abs(dy) <= inner)
                        {
                            continue;
                        }

                        if (dx * dx + dy * dy + dz * dz > radius * radius)
                        {
                            continue;
                        }

                        boxes = emitBlock(builder, world, pos, bx, by, bz, dx, dy, dz, boxes);
                    }
                }
            }
        }

        if (boxes >= MAX_BOXES || CUTOUT_SCRATCH.size() >= MAX_CUTOUTS || GLASS_SCRATCH.size() >= MAX_GLASS)
        {
            LOG.warn("Occluder budget hit near {} {} {} (boxes {}/{}, cutouts {}/{}, glass {}/{})",
                bx, by, bz, boxes, MAX_BOXES, CUTOUT_SCRATCH.size(), MAX_CUTOUTS,
                GLASS_SCRATCH.size(), MAX_GLASS);
        }

        entry.boxes = boxes;
        entry.empty = boxes == 0 && CUTOUT_SCRATCH.isEmpty();

        BuiltBuffer built = builder.endNullable();

        if (boxes == 0)
        {
            if (built != null)
            {
                built.close();
            }
        }
        else if (built != null)
        {
            if (entry.buffer == null)
            {
                entry.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            }

            entry.buffer.bind();
            entry.buffer.upload(built);
            VertexBuffer.unbind();
        }

        buildCutout(entry, world, bx, by, bz);
        buildGlass(entry, bx, by, bz);
        entry.built = true;

        if (sawUnloadedChunk)
        {
            entry.key = 0L;
        }
    }


    private static void buildGlass(Entry entry, int bx, int by, int bz)
    {
        entry.glassEmpty = GLASS_SCRATCH.isEmpty();

        if (entry.glassEmpty)
        {
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        for (int i = 0; i < GLASS_SCRATCH.size(); i++)
        {
            long packed = GLASS_SCRATCH.getLong(i);
            int tint = GLASS_TINT_SCRATCH.getInt(i);
            float x0 = BlockPos.unpackLongX(packed) - bx;
            float y0 = BlockPos.unpackLongY(packed) - by;
            float z0 = BlockPos.unpackLongZ(packed) - bz;
            int r = (tint >> 16) & 0xFF;
            int g = (tint >> 8) & 0xFF;
            int b = tint & 0xFF;

            emitColoredBox(builder, x0 - 0.01F, y0 - 0.01F, z0 - 0.01F,
                x0 + 1.01F, y0 + 1.01F, z0 + 1.01F, r, g, b);
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        if (entry.glassBuffer == null)
        {
            entry.glassBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        }

        entry.glassBuffer.bind();
        entry.glassBuffer.upload(built);
        VertexBuffer.unbind();
    }


    /**
     * Emits six coloured quads for an axis-aligned glass box.
     */
    public static void emitColoredBox(BufferBuilder builder, float x0, float y0, float z0,
        float x1, float y1, float z1, int r, int g, int b)
    {
        builder.vertex(x0, y0, z0).color(r, g, b, 255);
        builder.vertex(x1, y0, z0).color(r, g, b, 255);
        builder.vertex(x1, y1, z0).color(r, g, b, 255);
        builder.vertex(x0, y1, z0).color(r, g, b, 255);

        builder.vertex(x0, y0, z1).color(r, g, b, 255);
        builder.vertex(x0, y1, z1).color(r, g, b, 255);
        builder.vertex(x1, y1, z1).color(r, g, b, 255);
        builder.vertex(x1, y0, z1).color(r, g, b, 255);

        builder.vertex(x0, y0, z0).color(r, g, b, 255);
        builder.vertex(x0, y0, z1).color(r, g, b, 255);
        builder.vertex(x1, y0, z1).color(r, g, b, 255);
        builder.vertex(x1, y0, z0).color(r, g, b, 255);

        builder.vertex(x0, y1, z0).color(r, g, b, 255);
        builder.vertex(x1, y1, z0).color(r, g, b, 255);
        builder.vertex(x1, y1, z1).color(r, g, b, 255);
        builder.vertex(x0, y1, z1).color(r, g, b, 255);

        builder.vertex(x0, y0, z0).color(r, g, b, 255);
        builder.vertex(x0, y1, z0).color(r, g, b, 255);
        builder.vertex(x0, y1, z1).color(r, g, b, 255);
        builder.vertex(x0, y0, z1).color(r, g, b, 255);

        builder.vertex(x1, y0, z0).color(r, g, b, 255);
        builder.vertex(x1, y0, z1).color(r, g, b, 255);
        builder.vertex(x1, y1, z1).color(r, g, b, 255);
        builder.vertex(x1, y1, z0).color(r, g, b, 255);
    }


    private static void buildCutout(Entry entry, World world, int bx, int by, int bz)
    {
        entry.cutoutEmpty = CUTOUT_SCRATCH.isEmpty();

        if (entry.cutoutEmpty)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        BufferBuilder builder = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL);
        MatrixStack matrices = new MatrixStack();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        Random random = Random.create();

        for (int i = 0; i < CUTOUT_SCRATCH.size(); i++)
        {
            long packed = CUTOUT_SCRATCH.getLong(i);

            pos.set(BlockPos.unpackLongX(packed), BlockPos.unpackLongY(packed), BlockPos.unpackLongZ(packed));

            BlockState state = world.getBlockState(pos);

            matrices.push();
            matrices.translate(pos.getX() - bx, pos.getY() - by, pos.getZ() - bz);
            random.setSeed(state.getRenderingSeed(pos));

            try
            {
                mc.getBlockRenderManager().renderBlock(state, pos, world, matrices, builder, false, random);
            }
            catch (Throwable ignored)
            {}

            matrices.pop();
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            entry.cutoutEmpty = true;

            return;
        }

        if (entry.cutoutBuffer == null)
        {
            entry.cutoutBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        }

        entry.cutoutBuffer.bind();
        entry.cutoutBuffer.upload(built);
        VertexBuffer.unbind();
    }


    private static int emitBlock(BufferBuilder builder, World world, BlockPos.Mutable pos,
        int bx, int by, int bz, int dx, int dy, int dz, int boxes)
    {
        pos.set(bx + dx, by + dy, bz + dz);

        if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
        {
            sawUnloadedChunk = true;

            return boxes;
        }

        BlockState state = world.getBlockState(pos);

        if (state.isAir() || state.getRenderType() == BlockRenderType.INVISIBLE)
        {
            return boxes;
        }

        boolean sealed = true;

        for (Direction d : DIRECTIONS)
        {
            NEIGHBOUR.set(pos, d);

            if (!world.getBlockState(NEIGHBOUR).isOpaqueFullCube(world, NEIGHBOUR))
            {
                sealed = false;

                break;
            }
        }

        if (sealed)
        {
            return boxes;
        }

        Block block = state.getBlock();
        float[] glassTint = GlassDispersion.tintOf(block);

        if (glassTint != null)
        {
            if (GLASS_SCRATCH.size() < MAX_GLASS)
            {
                GLASS_SCRATCH.add(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()));
                GLASS_TINT_SCRATCH.add(((int) (glassTint[0] * 255F) << 16)
                    | ((int) (glassTint[1] * 255F) << 8)
                    | (int) (glassTint[2] * 255F));
            }

            return boxes;
        }

        RenderLayer layer = RenderLayers.getBlockLayer(state);
        boolean cutout = layer == RenderLayer.getCutout() || layer == RenderLayer.getCutoutMipped();
        VoxelShape culling = shapeOf(state, world, pos);
        boolean fullCube = culling != null && Block.isShapeFullCube(culling);

        if (cutout || !fullCube)
        {
            if (CUTOUT_SCRATCH.size() < MAX_CUTOUTS)
            {
                CUTOUT_SCRATCH.add(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()));
            }

            return boxes;
        }

        VoxelShape shape = culling;

        if (shape == null || shape.isEmpty() || boxes >= MAX_BOXES)
        {
            return boxes;
        }

        for (Box box : shape.getBoundingBoxes())
        {
            emitBox(builder,
                (float) (dx + box.minX), (float) (dy + box.minY), (float) (dz + box.minZ),
                (float) (dx + box.maxX), (float) (dy + box.maxY), (float) (dz + box.maxZ));

            if (++boxes >= MAX_BOXES)
            {
                return boxes;
            }
        }

        return boxes;
    }


    private static VoxelShape shapeOf(BlockState state, World world, BlockPos pos)
    {
        try
        {
            VoxelShape shape = state.getCullingShape(world, pos);

            if (!shape.isEmpty())
            {
                return shape;
            }

            shape = state.getOutlineShape(world, pos);

            if (!shape.isEmpty())
            {
                return shape;
            }

            return state.getCollisionShape(world, pos);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }


    private static void emitBox(BufferBuilder b, float x1, float y1, float z1, float x2, float y2, float z2)
    {
        b.vertex(x1, y1, z1);
        b.vertex(x1, y2, z1);
        b.vertex(x2, y2, z1);
        b.vertex(x2, y1, z1);

        b.vertex(x2, y1, z2);
        b.vertex(x2, y2, z2);
        b.vertex(x1, y2, z2);
        b.vertex(x1, y1, z2);

        b.vertex(x1, y1, z2);
        b.vertex(x1, y2, z2);
        b.vertex(x1, y2, z1);
        b.vertex(x1, y1, z1);

        b.vertex(x2, y1, z1);
        b.vertex(x2, y2, z1);
        b.vertex(x2, y2, z2);
        b.vertex(x2, y1, z2);

        b.vertex(x1, y2, z1);
        b.vertex(x1, y2, z2);
        b.vertex(x2, y2, z2);
        b.vertex(x2, y2, z1);

        b.vertex(x1, y1, z2);
        b.vertex(x1, y1, z1);
        b.vertex(x2, y1, z1);
        b.vertex(x2, y1, z2);
    }


    /**
     * Releases buffers and shadow leases for lights idle past {@code maxAge} frames.
     */
    public static void prune(int frame, int maxAge)
    {
        Iterator<Map.Entry<Long, LightSlot>> slotIt = CACHE.entrySet().iterator();

        while (slotIt.hasNext())
        {
            Map.Entry<Long, LightSlot> e = slotIt.next();

            if (frame - e.getValue().lastUsed > maxAge)
            {
                ShadowAtlas.release(e.getKey());
                ShadowMapper.forget(e.getKey());
                slotIt.remove();
            }
        }

        Iterator<Map.Entry<Long, Entry>> volIt = VOLUMES.entrySet().iterator();

        while (volIt.hasNext())
        {
            Map.Entry<Long, Entry> e = volIt.next();

            if (frame - e.getValue().lastUsed > maxAge)
            {
                closeEntry(e.getValue(), true);
                volIt.remove();
            }
        }
    }


    /**
     * Closes and clears all cached occluder buffers on world unload.
     */
    public static void clear()
    {
        for (Entry entry : VOLUMES.values())
        {
            closeEntry(entry, false);
        }

        VOLUMES.clear();
        CACHE.clear();
    }


    private static void closeEntry(Entry entry, boolean deferToRender)
    {
        VertexBuffer buffer = entry.buffer;
        VertexBuffer cutout = entry.cutoutBuffer;
        VertexBuffer glass = entry.glassBuffer;

        if (buffer != null)
        {
            if (deferToRender)
            {
                RenderSystem.recordRenderCall(buffer::close);
            }
            else
            {
                buffer.close();
            }
        }

        if (cutout != null)
        {
            if (deferToRender)
            {
                RenderSystem.recordRenderCall(cutout::close);
            }
            else
            {
                cutout.close();
            }
        }

        if (glass != null)
        {
            if (deferToRender)
            {
                RenderSystem.recordRenderCall(glass::close);
            }
            else
            {
                glass.close();
            }
        }
    }


    private static long key(int x, int y, int z, int radius)
    {
        long h = 1469598103934665603L;

        h = (h ^ x) * 1099511628211L;
        h = (h ^ y) * 1099511628211L;
        h = (h ^ z) * 1099511628211L;
        h = (h ^ radius) * 1099511628211L;

        return h;
    }


    private OccluderCache()
    {}


    private static final class LightSlot
    {
        Entry volume;
        int lastUsed;
    }


    /**
     * Cached occluder, cutout, and stained-glass buffers shared by lights in the same cell.
     */
    public static class Entry
    {
        public VertexBuffer buffer;
        public VertexBuffer cutoutBuffer;
        public boolean cutoutEmpty = true;
        public VertexBuffer glassBuffer;
        public boolean glassEmpty = true;
        public int originX;
        public int originY;
        public int originZ;
        long key;
        boolean built;
        public int builtFrame = -1;
        int lastUsed;
        public boolean empty;
        public int boxes;
        int centreX;
        int centreY;
        int centreZ;
        int radius;
    }
}
