package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.camera.PovEffectSuppression;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla underwater, in-wall suffocation, and fire overlays while BBS POV is active.
 */
@Mixin(InGameOverlayRenderer.class)
public class InGameOverlayRendererPovMixin
{
    @Inject(method = "renderOverlays", at = @At("HEAD"), cancellable = true)
    private static void bbs$cancelVanillaOverlays(MinecraftClient client, MatrixStack matrices, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }
}
