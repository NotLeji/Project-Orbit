package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.List;

/**
 * Generates one virtual coloured bounce light where a directional lamp's axis strikes a solid surface.
 */
public final class BounceLight
{
    /**
     * Evaluates single-bounce indirect fill lights for the current frame.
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
            boolean directional = light.type == Light.Type.SPOT || light.type == Light.Type.AREA;

            if (!directional || light.bounce <= 0.001F || light.intensity <= 0F)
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


    private static void processLight(ClientWorld world, MinecraftClient mc, Light light)
    {
        Vec3d origin = new Vec3d(light.x, light.y, light.z);
        Vec3d direction = new Vec3d(light.dirX, light.dirY, light.dirZ).normalize();
        BlockHitResult hit = GlassDispersion.raycastThroughHousing(world, mc, origin, direction,
            light.range, RaycastContext.FluidHandling.NONE, true, 4);

        if (hit == null || hit.getType() != HitResult.Type.BLOCK)
        {
            return;
        }

        double distance = origin.distanceTo(hit.getPos());

        if (distance >= light.range)
        {
            return;
        }

        BlockState state = world.getBlockState(hit.getBlockPos());
        int surface = state.getMapColor(world, hit.getBlockPos()).color;
        float surfaceR = ((surface >> 16) & 0xFF) / 255F;
        float surfaceG = ((surface >> 8) & 0xFF) / 255F;
        float surfaceB = (surface & 0xFF) / 255F;
        float window = 1F - (float) distance / light.range;
        float arriving = window * window;
        Light child = LightRegistry.submit(GlassDispersion.childKey("lezybounce", light));

        if (child == null)
        {
            return;
        }

        Vec3d normal = Vec3d.of(hit.getSide().getVector());
        Vec3d position = hit.getPos().add(normal.multiply(0.4D));

        child.type = Light.Type.POINT;
        child.x = position.x;
        child.y = position.y;
        child.z = position.z;
        child.r = light.r * surfaceR;
        child.g = light.g * surfaceG;
        child.b = light.b * surfaceB;
        child.intensity = light.intensity * arriving * light.bounce * 1.2F;
        child.range = Math.max(6F, light.range * 0.5F);
        child.sourceRadius = 1.4F;
        child.shadows = false;
        child.volumetric = 0F;
        child.affectBlocks = light.affectBlocks;
        child.affectEntities = light.affectEntities;
    }


    private BounceLight()
    {}
}
