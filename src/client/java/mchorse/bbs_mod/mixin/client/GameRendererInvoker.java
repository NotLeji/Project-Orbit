package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.lezylight.render.VolumetricPass;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@code GameRenderer.getFov} for bob-transform recovery in {@link VolumetricPass}.
 */
@Mixin(GameRenderer.class)
public interface GameRendererInvoker
{
    @Invoker("getFov")
    double bbs$getFov(Camera camera, float tickDelta, boolean changingFov);
}
