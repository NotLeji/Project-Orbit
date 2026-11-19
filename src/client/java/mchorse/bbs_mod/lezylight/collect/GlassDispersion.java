package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.StainedGlassBlock;
import net.minecraft.block.StainedGlassPaneBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Arrays;
import java.util.List;

/**
 * Splits dispersive directional beams passing through glass blocks or forms into a spectral fan.
 */
public final class GlassDispersion
{
    private static final int WAVES = 6;
    private static final float IOR_BASE = 1.45F;
    private static final float IOR_SPREAD = 0.14F;
    private static final float FAN_GAIN = 4F;
    private static final float TRACE_RANGE = 48F;


    /**
     * Evaluates spectral dispersion for active directional lights in the current frame.
     */
    public static void process(WorldRenderContext context)
    {
        ClientWorld world = context.world();
        MinecraftClient mc = MinecraftClient.getInstance();

        if (world == null || mc.player == null)
        {
            return;
        }

        Vec3d cam = context.camera().getPos();
        List<Light> lights = LightRegistry.getLights(cam.x, cam.y, cam.z, Integer.MAX_VALUE);
        int count = lights.size();
        int budget = LezyLightAPI.effectLights();

        for (int i = 0; i < count; i++)
        {
            Light light = lights.get(i);

            if ((light.type != Light.Type.SPOT && light.type != Light.Type.AREA)
                || light.dispersion <= 0.001F || light.intensity <= 0F)
            {
                continue;
            }

            if (budget-- <= 0)
            {
                break;
            }

            processLight(world, mc, light);
        }
    }


    /**
     * Returns the transmitted glass tint RGB for {@code block}, or {@code null} if not glass.
     */
    public static float[] tintOf(Block block)
    {
        if (block == Blocks.GLASS || block == Blocks.GLASS_PANE)
        {
            return new float[] {1F, 1F, 1F};
        }

        if (block instanceof StainedGlassBlock stained)
        {
            return vivid(rgbFromArgb(stained.getColor().getEntityColor()));
        }

        if (block instanceof StainedGlassPaneBlock stainedPane)
        {
            return vivid(rgbFromArgb(stainedPane.getColor().getEntityColor()));
        }

        return null;
    }


    static Object childKey(String role, Light light)
    {
        Object parent = light.formId != null && !light.formId.isEmpty() ? light.formId
            : Math.round(light.x * 2D) + ":" + Math.round(light.y * 2D) + ":" + Math.round(light.z * 2D);

        return Arrays.asList(role, parent);
    }


    static double exitDistance(Vec3d origin, Vec3d direction, BlockHitResult hit)
    {
        double exit = Double.MAX_VALUE;

        for (int axis = 0; axis < 3; axis++)
        {
            double d = axis == 0 ? direction.x : (axis == 1 ? direction.y : direction.z);

            if (Math.abs(d) < 1.0E-6D)
            {
                continue;
            }

            double o = axis == 0 ? origin.x : (axis == 1 ? origin.y : origin.z);
            double lo = axis == 0 ? hit.getBlockPos().getX()
                : (axis == 1 ? hit.getBlockPos().getY() : hit.getBlockPos().getZ());
            double far = Math.max((lo - o) / d, (lo + 1D - o) / d);

            exit = Math.min(exit, far);
        }

        return exit == Double.MAX_VALUE ? 1.75D : Math.max(exit, 0.05D);
    }


    static BlockHitResult raycastThroughHousing(ClientWorld world, MinecraftClient mc, Vec3d origin,
        Vec3d direction, float range, RaycastContext.FluidHandling fluid, boolean skipGlass, int attempts)
    {
        Vec3d start = origin.add(direction.multiply(0.05D));
        Vec3d end = origin.add(direction.multiply(Math.min(range, TRACE_RANGE)));
        BlockHitResult hit = null;

        for (int attempt = 0; attempt < attempts; attempt++)
        {
            hit = world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.OUTLINE, fluid, mc.player));

            if (hit.getType() != HitResult.Type.BLOCK)
            {
                break;
            }

            boolean housing = origin.distanceTo(hit.getPos()) < 1D
                && (fluid == RaycastContext.FluidHandling.NONE || world.getFluidState(hit.getBlockPos()).isEmpty());
            boolean glass = skipGlass && tintOf(world.getBlockState(hit.getBlockPos()).getBlock()) != null;

            if (!housing && !glass)
            {
                break;
            }

            start = origin.add(direction.multiply(exitDistance(origin, direction, hit) + 0.02D));
        }

        return hit;
    }


    private static void processLight(ClientWorld world, MinecraftClient mc, Light light)
    {
        Vec3d origin = new Vec3d(light.x, light.y, light.z);
        Vec3d direction = new Vec3d(light.dirX, light.dirY, light.dirZ).normalize();
        BlockHitResult hit = raycastThroughHousing(world, mc, origin, direction, light.range,
            RaycastContext.FluidHandling.NONE, false, 3);
        double worldDistance = hit != null && hit.getType() == HitResult.Type.BLOCK
            ? origin.distanceTo(hit.getPos()) : Double.MAX_VALUE;
        float[] worldTint = null;

        if (hit != null && hit.getType() == HitResult.Type.BLOCK)
        {
            BlockState state = world.getBlockState(hit.getBlockPos());

            worldTint = tintOf(state.getBlock());
        }

        GlassFormCollector.FormHit formHit = GlassFormCollector.intersect(origin, direction,
            Math.min(Math.min(light.range, TRACE_RANGE), worldDistance));

        Vec3d hitPosition;
        Vec3d normal;
        float[] glassTint;
        double distance;

        if (formHit != null)
        {
            hitPosition = formHit.position();
            normal = formHit.normal();
            glassTint = formHit.tint();
            distance = formHit.distance();
        }
        else if (worldTint != null)
        {
            hitPosition = hit.getPos();
            normal = Vec3d.of(hit.getSide().getVector());
            glassTint = worldTint;
            distance = worldDistance;
        }
        else
        {
            return;
        }

        double cosIncident = -direction.dotProduct(normal);

        if (cosIncident < 0.001D)
        {
            return;
        }

        float parentRange = light.range;

        light.range = (float) Math.min(light.range, distance + 0.2D);

        Vec3d meanRefracted = refract(direction, normal, IOR_BASE + IOR_SPREAD * 0.5D, cosIncident);

        for (int w = 0; w < WAVES; w++)
        {
            submitSpectralChild(light, hitPosition, direction, normal, glassTint, distance, parentRange, meanRefracted, w);
        }

        submitBypassChild(light, hitPosition, direction, distance, parentRange);
    }


    private static void submitSpectralChild(Light light, Vec3d hitPosition, Vec3d direction, Vec3d normal,
        float[] glassTint, double distance, float parentRange, Vec3d meanRefracted, int w)
    {
        float t = w / (float) (WAVES - 1);
        double cosIncident = -direction.dotProduct(normal);
        Vec3d refracted = refract(direction, normal, IOR_BASE + IOR_SPREAD * t, cosIncident);
        Vec3d childDir = meanRefracted.add(refracted.subtract(meanRefracted).multiply(FAN_GAIN)).normalize();
        Light child = LightRegistry.submit(childKey("lezydisp:" + w, light));

        if (child == null)
        {
            return;
        }

        Vec3d exit = hitPosition.add(childDir.multiply(0.75D));
        float[] spectral = spectrum(t);

        child.type = Light.Type.SPOT;
        child.x = exit.x;
        child.y = exit.y;
        child.z = exit.z;
        child.dirX = (float) childDir.x;
        child.dirY = (float) childDir.y;
        child.dirZ = (float) childDir.z;

        Vec3d up = normal.subtract(childDir.multiply(normal.dotProduct(childDir)));

        if (up.lengthSquared() < 1.0E-6D)
        {
            up = Math.abs(childDir.y) > 0.9D
                ? new Vec3d(1D, 0D, 0D).crossProduct(childDir)
                : new Vec3d(0D, 1D, 0D).crossProduct(childDir);
        }

        up = up.normalize();
        child.upX = (float) up.x;
        child.upY = (float) up.y;
        child.upZ = (float) up.z;

        child.r = spectral[0] * glassTint[0];
        child.g = spectral[1] * glassTint[1];
        child.b = spectral[2] * glassTint[2];
        child.intensity = light.intensity * 1.6F;
        child.range = Math.max(4F, parentRange - (float) distance);
        child.sourceRadius = 0.05F;
        child.setCone(11F, 4F);
        child.shadows = w == WAVES / 2;
        child.volumetric = light.volumetric * 2F;
        child.affectBlocks = light.affectBlocks;
        child.affectEntities = light.affectEntities;
    }


    private static void submitBypassChild(Light light, Vec3d hitPosition, Vec3d direction, double distance, float parentRange)
    {
        Vec3d bypassStart = hitPosition.add(direction.multiply(0.75D));
        Light bypass = LightRegistry.submit(childKey("lezybypass", light));

        if (bypass == null)
        {
            return;
        }

        bypass.type = Light.Type.SPOT;
        bypass.x = bypassStart.x;
        bypass.y = bypassStart.y;
        bypass.z = bypassStart.z;
        bypass.dirX = light.dirX;
        bypass.dirY = light.dirY;
        bypass.dirZ = light.dirZ;
        bypass.upX = light.upX;
        bypass.upY = light.upY;
        bypass.upZ = light.upZ;
        bypass.r = light.r;
        bypass.g = light.g;
        bypass.b = light.b;
        bypass.intensity = light.intensity * 0.2F;
        bypass.range = Math.max(4F, parentRange - (float) distance);
        bypass.sourceRadius = light.sourceRadius;
        bypass.cosOuter = light.cosOuter;
        bypass.cosInner = light.cosInner;
        bypass.shadows = false;
        bypass.volumetric = light.volumetric * 0.5F;
        bypass.affectBlocks = light.affectBlocks;
        bypass.affectEntities = light.affectEntities;
    }


    private static Vec3d refract(Vec3d incident, Vec3d normal, double ior, double cosIncident)
    {
        double eta = 1D / ior;
        double k = 1D - eta * eta * (1D - cosIncident * cosIncident);

        return incident.multiply(eta)
            .add(normal.multiply(eta * cosIncident - Math.sqrt(Math.max(k, 0D)))).normalize();
    }


    private static float[] rgbFromArgb(int argb)
    {
        return new float[] {((argb >> 16) & 0xFF) / 255F, ((argb >> 8) & 0xFF) / 255F, (argb & 0xFF) / 255F};
    }


    private static float[] vivid(float[] c)
    {
        float lum = c[0] * 0.3F + c[1] * 0.59F + c[2] * 0.11F;
        float sat = 1.8F;
        float r = Math.max(0F, lum + (c[0] - lum) * sat);
        float g = Math.max(0F, lum + (c[1] - lum) * sat);
        float b = Math.max(0F, lum + (c[2] - lum) * sat);
        float mx = Math.max(r, Math.max(g, b));

        if (mx > 1.0E-4F)
        {
            float scale = 0.88F / mx;

            r *= scale;
            g *= scale;
            b *= scale;
        }

        return new float[] {Math.min(1F, r), Math.min(1F, g), Math.min(1F, b)};
    }


    private static float[] spectrum(float t)
    {
        float h = t * 0.78F;

        return new float[] {hueChannel(h), hueChannel(h + 0.6667F), hueChannel(h + 0.3333F)};
    }


    private static float hueChannel(float h)
    {
        float f = h - (float) Math.floor(h);

        return Math.max(0F, Math.min(1F, Math.abs(f * 6F - 3F) - 1F));
    }


    private GlassDispersion()
    {}
}
