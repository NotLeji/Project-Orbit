package mchorse.bbs_mod.lezylight.shadow;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.collect.ActorCategories;
import mchorse.bbs_mod.lezylight.collect.ProjectLightTracker;
import mchorse.bbs_mod.lezylight.collect.GlassFormCollector;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dynamic shadow caster gathering, group filtering, face bitmasks, and tile-space dirty rectangle bounds.
 */
final class ShadowCasters
{
    private static final int MAX_CASTERS = 64;
    private static final int RECT_PAD = 4;
    private static final boolean NO_PARTIAL = System.getProperty("lezylight.shadow.nopartial") != null;

    private static final List<Entity> FRAME_ENTITIES = new ArrayList<>(256);
    private static final List<ActorEntry> FRAME_ACTORS = new ArrayList<>(32);
    private static final List<EntityEntry> LIGHT_ENTITIES = new ArrayList<>(32);
    private static final List<ActorEntry> LIGHT_ACTORS = new ArrayList<>(16);
    private static final List<ModelBlockEntry> LIGHT_MODEL_BLOCKS = new ArrayList<>(32);
    private static final Map<Long, List<ModelBlockEntry>> MB_CACHE = new HashMap<>();
    private static final double[][] CASTERS = new double[MAX_CASTERS][4];
    private static final Vector4f RECT_CORNER = new Vector4f();

    private static int mbCacheFrame = -1;
    private static int casterCount;
    private static boolean casterOverflow;


    static void collectFrame(ClientWorld world, float tickDelta)
    {
        FRAME_ENTITIES.clear();
        world.getEntities().forEach(FRAME_ENTITIES::add);
        FRAME_ACTORS.clear();

        for (BaseProjectController controller : ProjectLightTracker.controllers())
        {
            for (Map.Entry<String, IEntity> entry : controller.getEntities().entrySet())
            {
                IEntity actor = entry.getValue();
                Form form = actor == null ? null : actor.getForm();

                if (form == null || LodEngine.isCulledForCpu(controller, form))
                {
                    continue;
                }

                float transition = controller.getRenderTransition(actor, tickDelta);
                Transform actorTransform = form.transform.get();
                double x = MathHelper.lerp(transition, actor.getPrevX(), actor.getX());
                double y = MathHelper.lerp(transition, actor.getPrevY(), actor.getY());
                double z = MathHelper.lerp(transition, actor.getPrevZ(), actor.getZ());
                double maxScale = maxAbsScale(actorTransform);
                double margin = Math.max(1.8D, maxScale * 2.2D);
                String category = ActorCategories.categoryOf(controller, entry.getKey());

                FRAME_ACTORS.add(new ActorEntry(actor, form, category, transition,
                    x, y, z,
                    x + actorTransform.translate.x,
                    y + 0.9D + actorTransform.translate.y,
                    z + actorTransform.translate.z,
                    margin));
            }
        }
    }


    static void gatherForLight(ClientWorld world, Light light, float tickDelta, int frame)
    {
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;
        float range = light.range;
        double rangeSq = (double) range * range;
        double candReach = range + 1.2D;
        double candReachSq = candReach * candReach;
        boolean groupFiltered = light.isGroupFiltered();
        Set<Integer> allowedIds = groupFiltered ? allowedEntityIds(light.groups) : null;

        LIGHT_ENTITIES.clear();

        for (Entity entity : FRAME_ENTITIES)
        {
            if (entity.isSpectator()
                || (allowedIds != null && !allowedIds.contains(entity.getId())))
            {
                continue;
            }

            double ex = MathHelper.lerp(tickDelta, entity.prevX, entity.getX());
            double ey = MathHelper.lerp(tickDelta, entity.prevY, entity.getY());
            double ez = MathHelper.lerp(tickDelta, entity.prevZ, entity.getZ());
            double cy = ey + entity.getHeight() * 0.5D;
            double dx = ex - lightX;
            double dy = ey - lightY;
            double dcy = cy - lightY;
            double dz = ez - lightZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            double centerDistSq = dx * dx + dcy * dcy + dz * dz;

            if (distSq <= rangeSq || centerDistSq <= candReachSq)
            {
                double margin = Math.max(entity.getWidth(), entity.getHeight()) + 0.5D;

                LIGHT_ENTITIES.add(new EntityEntry(entity, ex, ey, ez, cy, margin, distSq, centerDistSq));
            }
        }

        LIGHT_ACTORS.clear();

        for (ActorEntry actor : FRAME_ACTORS)
        {
            if (groupFiltered && !ActorCategories.allowed(light.groups, actor.category))
            {
                continue;
            }

            double dx = actor.tx - lightX;
            double dy = actor.ty - lightY;
            double dz = actor.tz - lightZ;
            double reach = range + actor.margin;

            if (dx * dx + dy * dy + dz * dz <= reach * reach)
            {
                LIGHT_ACTORS.add(actor);
            }
        }

        LIGHT_MODEL_BLOCKS.clear();

        int minChunkX = ((int) Math.floor(lightX - range)) >> 4;
        int maxChunkX = ((int) Math.floor(lightX + range)) >> 4;
        int minChunkZ = ((int) Math.floor(lightZ - range)) >> 4;
        int maxChunkZ = ((int) Math.floor(lightZ + range)) >> 4;

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
        {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
            {
                for (ModelBlockEntry entry : modelBlocksInChunk(world, chunkX, chunkZ, frame))
                {
                    double dx = entry.x - lightX;
                    double dy = entry.y - lightY;
                    double dz = entry.z - lightZ;
                    double reach = range + entry.margin;

                    if (dx * dx + dy * dy + dz * dz <= reach * reach)
                    {
                        LIGHT_MODEL_BLOCKS.add(entry);
                    }
                }
            }
        }
    }


    static List<EntityEntry> entities()
    {
        return LIGHT_ENTITIES;
    }


    static List<ActorEntry> actors()
    {
        return LIGHT_ACTORS;
    }


    static List<ModelBlockEntry> modelBlocks()
    {
        return LIGHT_MODEL_BLOCKS;
    }


    static int dynamicFaceMask(Light light, Vector3f[] faceDirs)
    {
        double lightX = light.x;
        double lightY = light.y;
        double lightZ = light.z;
        float range = light.range;
        double rangeSq = (double) range * range;
        int mask = 0;

        casterCount = 0;
        casterOverflow = false;

        for (EntityEntry entity : LIGHT_ENTITIES)
        {
            if (entity.distSq <= rangeSq)
            {
                double dx = entity.x - lightX;
                double dy = entity.y - lightY;
                double dz = entity.z - lightZ;

                mask |= faceBits(dx, dy, dz, entity.margin, faceDirs);
                recordCaster(entity.x, entity.y, entity.z, entity.margin);
            }
        }

        for (ActorEntry actor : LIGHT_ACTORS)
        {
            double dx = actor.tx - lightX;
            double dy = actor.ty - lightY;
            double dz = actor.tz - lightZ;
            double actorReach = range + actor.margin;

            if (dx * dx + dy * dy + dz * dz <= actorReach * actorReach)
            {
                mask |= faceBits(dx, dy, dz, actor.margin, faceDirs);
                recordCaster(actor.tx, actor.ty, actor.tz, actor.margin);
            }
        }

        double glassReach = range + 2D;
        double glassReachSq = glassReach * glassReach;

        for (GlassFormCollector.GlassBox box : GlassFormCollector.getBoxes())
        {
            double dx = box.matrix.m30() - lightX;
            double dy = box.matrix.m31() - lightY;
            double dz = box.matrix.m32() - lightZ;
            double glassMargin = 2D;

            if (dx * dx + dy * dy + dz * dz <= glassReachSq)
            {
                mask |= faceBits(dx, dy, dz, glassMargin, faceDirs);
                recordCaster(box.matrix.m30(), box.matrix.m31(), box.matrix.m32(), glassMargin);
            }
        }

        for (ModelBlockEntry entry : LIGHT_MODEL_BLOCKS)
        {
            double dx = entry.x - lightX;
            double dy = entry.y - lightY;
            double dz = entry.z - lightZ;
            double blockReach = range + entry.margin;

            if (dx * dx + dy * dy + dz * dz <= blockReach * blockReach)
            {
                mask |= faceBits(dx, dy, dz, entry.margin, faceDirs);
                recordCaster(entry.x, entry.y, entry.z, entry.margin);
            }
        }

        return mask;
    }


    static int[] computeDynRects(Matrix4f[] views, Matrix4f[] projections,
        OccluderCache.Entry occluders, int baseTiles)
    {
        if (NO_PARTIAL || casterOverflow || casterCount == 0)
        {
            return null;
        }

        int[] rects = new int[24];
        int tile = ShadowAtlas.TILE_SIZE;

        for (int f = 0; f < 6; f++)
        {
            rects[f * 4 + 2] = tile;
            rects[f * 4 + 3] = tile;
        }

        for (int f = 0; f < baseTiles; f++)
        {
            float minU = tile;
            float minV = tile;
            float maxU = 0F;
            float maxV = 0F;
            boolean full = false;

            for (int c = 0; c < casterCount && !full; c++)
            {
                double cx = CASTERS[c][0] - occluders.originX;
                double cy = CASTERS[c][1] - occluders.originY;
                double cz = CASTERS[c][2] - occluders.originZ;
                double r = CASTERS[c][3];

                for (int corner = 0; corner < 8; corner++)
                {
                    RECT_CORNER.set(
                        (float) (cx + ((corner & 1) == 0 ? -r : r)),
                        (float) (cy + ((corner & 2) == 0 ? -r : r)),
                        (float) (cz + ((corner & 4) == 0 ? -r : r)),
                        1F);
                    views[f].transform(RECT_CORNER);
                    projections[f].transform(RECT_CORNER);

                    if (RECT_CORNER.w < 0.001F)
                    {
                        full = true;

                        break;
                    }

                    float u = (RECT_CORNER.x / RECT_CORNER.w * 0.5F + 0.5F) * tile;
                    float v = (RECT_CORNER.y / RECT_CORNER.w * 0.5F + 0.5F) * tile;

                    minU = Math.min(minU, u);
                    minV = Math.min(minV, v);
                    maxU = Math.max(maxU, u);
                    maxV = Math.max(maxV, v);
                }
            }

            if (!full)
            {
                int x0 = Math.max(0, (int) Math.floor(minU) - RECT_PAD);
                int y0 = Math.max(0, (int) Math.floor(minV) - RECT_PAD);
                int x1 = Math.min(tile, (int) Math.ceil(maxU) + RECT_PAD);
                int y1 = Math.min(tile, (int) Math.ceil(maxV) + RECT_PAD);

                if (x1 <= x0 || y1 <= y0)
                {
                    rects[f * 4] = 0;
                    rects[f * 4 + 1] = 0;
                    rects[f * 4 + 2] = 0;
                    rects[f * 4 + 3] = 0;
                }
                else if ((long) (x1 - x0) * (y1 - y0) < (long) tile * tile * 15L / 16L)
                {
                    rects[f * 4] = x0;
                    rects[f * 4 + 1] = y0;
                    rects[f * 4 + 2] = x1;
                    rects[f * 4 + 3] = y1;
                }
            }
        }

        return rects;
    }


    static int[] mergeRectsWithTile(int[] cur, int curMask, int[] saved, int savedMask, int baseTiles, int tile)
    {
        if (cur == null)
        {
            return null;
        }

        int[] out = new int[24];

        for (int f = 0; f < 6; f++)
        {
            out[f * 4 + 2] = tile;
            out[f * 4 + 3] = tile;
        }

        for (int f = 0; f < baseTiles; f++)
        {
            boolean hasCur = (curMask & (1 << f)) != 0;
            boolean hasSaved = saved != null && (savedMask & (1 << f)) != 0;

            if (hasCur && hasSaved)
            {
                out[f * 4] = Math.min(cur[f * 4], saved[f * 4]);
                out[f * 4 + 1] = Math.min(cur[f * 4 + 1], saved[f * 4 + 1]);
                out[f * 4 + 2] = Math.max(cur[f * 4 + 2], saved[f * 4 + 2]);
                out[f * 4 + 3] = Math.max(cur[f * 4 + 3], saved[f * 4 + 3]);
            }
            else if (hasCur)
            {
                System.arraycopy(cur, f * 4, out, f * 4, 4);
            }
            else if (hasSaved)
            {
                System.arraycopy(saved, f * 4, out, f * 4, 4);
            }
        }

        return out;
    }


    static boolean facesDir(double dx, double dy, double dz, double margin, Vector3f dir)
    {
        return dir == null || dx * dir.x + dy * dir.y + dz * dir.z > -margin;
    }


    private static void recordCaster(double x, double y, double z, double margin)
    {
        if (casterCount >= MAX_CASTERS)
        {
            casterOverflow = true;

            return;
        }

        CASTERS[casterCount][0] = x;
        CASTERS[casterCount][1] = y;
        CASTERS[casterCount][2] = z;
        CASTERS[casterCount][3] = margin;
        casterCount++;
    }


    private static int faceBits(double dx, double dy, double dz, double margin, Vector3f[] faceDirs)
    {
        int bits = 0;

        for (int f = 0; f < 6; f++)
        {
            Vector3f dir = faceDirs[f];

            if (dx * dir.x + dy * dir.y + dz * dir.z > -margin)
            {
                bits |= 1 << f;
            }
        }

        return bits;
    }


    private static double maxAbsScale(Transform t)
    {
        return Math.max(Math.abs(t.scale.x), Math.max(Math.abs(t.scale.y), Math.abs(t.scale.z)));
    }


    private static Set<Integer> allowedEntityIds(Set<String> groups)
    {
        Set<Integer> ids = new HashSet<>();

        for (BaseProjectController controller : ProjectLightTracker.controllers())
        {
            if (controller == null || controller.film == null)
            {
                continue;
            }

            Map<String, Integer> actors = controller.getActors();

            if (actors == null)
            {
                continue;
            }

            for (Map.Entry<String, Integer> entry : actors.entrySet())
            {
                String cat = ActorCategories.categoryOf(controller, entry.getKey());

                if (!cat.isEmpty() && ActorCategories.allowed(groups, cat))
                {
                    ids.add(entry.getValue());
                }
            }
        }

        return ids;
    }


    private static List<ModelBlockEntry> modelBlocksInChunk(ClientWorld world, int chunkX, int chunkZ, int frame)
    {
        if (mbCacheFrame != frame)
        {
            MB_CACHE.clear();
            mbCacheFrame = frame;
        }

        long key = ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);

        return MB_CACHE.computeIfAbsent(key, (k) -> scanModelBlocks(world, chunkX, chunkZ));
    }


    private static List<ModelBlockEntry> scanModelBlocks(ClientWorld world, int chunkX, int chunkZ)
    {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ, false);

        if (chunk == null)
        {
            return Collections.emptyList();
        }

        List<ModelBlockEntry> out = new ArrayList<>();

        for (BlockEntity blockEntity : chunk.getBlockEntities().values())
        {
            if (!(blockEntity instanceof ModelBlockEntity modelBlock))
            {
                continue;
            }

            ModelProperties properties = modelBlock.getProperties();

            if (properties == null || properties.getForm() == null || !properties.isEnabled())
            {
                continue;
            }

            BlockPos pos = modelBlock.getPos();
            Transform t = properties.getTransform();
            double margin = Math.max(2D, maxAbsScale(t) * 2.5D);

            out.add(new ModelBlockEntry(modelBlock, properties,
                pos.getX() + 0.5D + t.translate.x, pos.getY() + 0.5D + t.translate.y,
                pos.getZ() + 0.5D + t.translate.z, margin));
        }

        return out;
    }


    private ShadowCasters()
    {}


    static final class EntityEntry
    {
        final Entity entity;
        final double x;
        final double y;
        final double z;
        final double centerY;
        final double margin;
        final double distSq;
        final double centerDistSq;


        EntityEntry(Entity entity, double x, double y, double z, double centerY,
            double margin, double distSq, double centerDistSq)
        {
            this.entity = entity;
            this.x = x;
            this.y = y;
            this.z = z;
            this.centerY = centerY;
            this.margin = margin;
            this.distSq = distSq;
            this.centerDistSq = centerDistSq;
        }
    }


    static final class ActorEntry
    {
        final IEntity actor;
        final Form form;
        final String category;
        final float transition;
        final double x;
        final double y;
        final double z;
        final double tx;
        final double ty;
        final double tz;
        final double margin;


        ActorEntry(IEntity actor, Form form, String category, float transition,
            double x, double y, double z, double tx, double ty, double tz, double margin)
        {
            this.actor = actor;
            this.form = form;
            this.category = category;
            this.transition = transition;
            this.x = x;
            this.y = y;
            this.z = z;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.margin = margin;
        }
    }


    static final class ModelBlockEntry
    {
        final ModelBlockEntity block;
        final ModelProperties props;
        final double x;
        final double y;
        final double z;
        final double margin;


        ModelBlockEntry(ModelBlockEntity block, ModelProperties props,
            double x, double y, double z, double margin)
        {
            this.block = block;
            this.props = props;
            this.x = x;
            this.y = y;
            this.z = z;
            this.margin = margin;
        }
    }
}
