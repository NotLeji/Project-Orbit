package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Computes water-surface entry distances and spawns mirrored water-surface reflection lights.
 */
public final class WaterLight
{
    private static final float TRACE_RANGE = 48F;
    private static final int CACHE_TTL = 4;
    private static final Map<Object, CacheEntry> CACHE = new HashMap<>();

    private static int frame;


    /**
     * Evaluates water entry and surface reflections for all lights in the current frame.
     */
    public static void process(WorldRenderContext context)
    {
        ClientWorld world = context.world();
        MinecraftClient mc = MinecraftClient.getInstance();

        if (world == null || mc.player == null)
        {
            return;
        }

        frame++;

        Vec3d cam = context.camera().getPos();
        List<Light> lights = LightRegistry.getLights(cam.x, cam.y, cam.z, Integer.MAX_VALUE);
        int count = lights.size();
        int budget = LezyLightAPI.effectLights();

        for (int i = 0; i < count; i++)
        {
            Light light = lights.get(i);

            if (light.type == Light.Type.AMBIENT || light.intensity <= 0F || light.reflected)
            {
                continue;
            }

            if (budget-- <= 0)
            {
                break;
            }

            processLight(world, mc, light);
        }

        pruneCache();
    }


    private static void processLight(ClientWorld world, MinecraftClient mc, Light light)
    {
        if (light.type == Light.Type.AMBIENT || light.intensity <= 0F || light.reflected)
        {
            return;
        }

        BlockPos lampPos = BlockPos.ofFloored(light.x, light.y, light.z);

        if (!world.getFluidState(lampPos).isEmpty())
        {
            light.waterDist = 0F;
            light.waterY = smoothWaterY(light, findWaterSurface(world, lampPos));

            return;
        }

        Vec3d direction = light.type == Light.Type.POINT
            ? new Vec3d(0D, -1D, 0D)
            : new Vec3d(light.dirX, light.dirY, light.dirZ).normalize();

        if (light.type != Light.Type.POINT && direction.y >= 0D)
        {
            return;
        }

        CacheEntry cached = cacheFor(light);

        if (cached != null && frame - cached.frame < CACHE_TTL)
        {
            light.waterDist = cached.waterDist;
            light.waterY = cached.waterY;
            submitReflected(light);

            return;
        }

        Vec3d origin = new Vec3d(light.x, light.y, light.z);
        Vec3d start = origin.add(direction.multiply(0.05D));
        Vec3d end = origin.add(direction.multiply(Math.min(light.range, TRACE_RANGE)));
        BlockHitResult hit = null;

        for (int attempt = 0; attempt < 4; attempt++)
        {
            hit = world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.ANY, mc.player));

            if (hit.getType() != HitResult.Type.BLOCK)
            {
                break;
            }

            boolean housing = origin.distanceTo(hit.getPos()) < 1D && world.getFluidState(hit.getBlockPos()).isEmpty();
            boolean glass = GlassDispersion.tintOf(world.getBlockState(hit.getBlockPos()).getBlock()) != null;

            if (!housing && !glass)
            {
                break;
            }

            start = origin.add(direction.multiply(GlassDispersion.exitDistance(origin, direction, hit) + 0.02D));
        }

        if (hit == null || hit.getType() != HitResult.Type.BLOCK || world.getFluidState(hit.getBlockPos()).isEmpty())
        {
            if (cached != null && cached.waterDist >= 0F && frame - cached.frame < CACHE_TTL * 4)
            {
                light.waterDist = cached.waterDist;
                light.waterY = cached.waterY;
                submitReflected(light);
            }

            return;
        }

        light.waterDist = (float) origin.distanceTo(hit.getPos());
        light.waterY = (float) hit.getPos().y;
        cache(light, light.waterDist, light.waterY);
        submitReflected(light);
    }


    private static void submitReflected(Light light)
    {
        if (System.getProperty("lezylight.water.noreflect") != null || light.waterDist < 0.25F)
        {
            return;
        }

        Light reflected = LightRegistry.submit(GlassDispersion.childKey("lezywref", light));

        if (reflected == null)
        {
            return;
        }

        reflected.type = light.type;
        reflected.x = light.x;
        reflected.y = 2D * light.waterY - light.y;
        reflected.z = light.z;
        reflected.dirX = light.dirX;
        reflected.dirY = -light.dirY;
        reflected.dirZ = light.dirZ;
        reflected.upX = light.upX;
        reflected.upY = -light.upY;
        reflected.upZ = light.upZ;
        reflected.r = light.r;
        reflected.g = light.g;
        reflected.b = light.b;
        reflected.intensity = light.intensity * 0.3F;
        reflected.range = light.range;
        reflected.sourceRadius = Math.max(light.sourceRadius, 0.3F);
        reflected.cosOuter = light.cosOuter;
        reflected.cosInner = light.cosInner;
        reflected.areaShape = light.areaShape;
        reflected.width = light.width;
        reflected.height = light.height;
        reflected.thickness = light.thickness;
        reflected.twoSided = light.twoSided;
        reflected.spread = light.spread;
        reflected.barnTop = light.barnTop;
        reflected.barnBottom = light.barnBottom;
        reflected.barnLeft = light.barnLeft;
        reflected.barnRight = light.barnRight;
        reflected.barnSoftness = light.barnSoftness;
        reflected.shadows = false;
        reflected.volumetric = light.volumetric * 0.35F;
        reflected.affectBlocks = light.affectBlocks;
        reflected.affectEntities = light.affectEntities;
        reflected.waterDist = -2F;
        reflected.reflected = true;
    }


    private static float findWaterSurface(ClientWorld world, BlockPos lampPos)
    {
        for (int up = 1; up <= 32; up++)
        {
            if (world.getFluidState(lampPos.up(up)).isEmpty())
            {
                return lampPos.getY() + up;
            }
        }

        return lampPos.getY() + 32F;
    }


    private static float smoothWaterY(Light light, float target)
    {
        CacheEntry entry = CACHE.computeIfAbsent(keyOf(light), k -> new CacheEntry());

        if (Float.isNaN(entry.smoothY))
        {
            entry.smoothY = target;
        }
        else
        {
            entry.smoothY += (target - entry.smoothY) * 0.3F;
        }

        entry.frame = frame;

        return entry.smoothY;
    }


    private static Object keyOf(Light light)
    {
        if (light.formId != null && !light.formId.isEmpty())
        {
            return light.formId;
        }

        return light.key != null ? light.key
            : Math.round(light.x * 2D) + ":" + Math.round(light.y * 2D) + ":" + Math.round(light.z * 2D);
    }


    private static CacheEntry cacheFor(Light light)
    {
        CacheEntry entry = CACHE.get(keyOf(light));

        if (entry == null)
        {
            return null;
        }

        if (entry.waterDist < -0.5F
            || Math.abs(entry.x - light.x) > 0.05D
            || Math.abs(entry.y - light.y) > 0.05D
            || Math.abs(entry.z - light.z) > 0.05D
            || Math.abs(entry.dirX - light.dirX) > 0.01D
            || Math.abs(entry.dirY - light.dirY) > 0.01D
            || Math.abs(entry.dirZ - light.dirZ) > 0.01D
            || Math.abs(entry.range - light.range) > 0.05D)
        {
            return null;
        }

        return entry;
    }


    private static void cache(Light light, float waterDist, float waterY)
    {
        CacheEntry entry = CACHE.computeIfAbsent(keyOf(light), k -> new CacheEntry());

        entry.x = light.x;
        entry.y = light.y;
        entry.z = light.z;
        entry.dirX = light.dirX;
        entry.dirY = light.dirY;
        entry.dirZ = light.dirZ;
        entry.range = light.range;
        entry.waterDist = waterDist;
        entry.waterY = waterY;
        entry.frame = frame;
    }


    private static void pruneCache()
    {
        Iterator<Map.Entry<Object, CacheEntry>> it = CACHE.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<Object, CacheEntry> entry = it.next();

            if (frame - entry.getValue().frame > CACHE_TTL * 8)
            {
                it.remove();
            }
        }
    }


    private WaterLight()
    {}


    private static final class CacheEntry
    {
        double x;
        double y;
        double z;
        double dirX;
        double dirY;
        double dirZ;
        double range;
        float waterDist = -1F;
        float waterY;
        float smoothY = Float.NaN;
        int frame;
    }
}
