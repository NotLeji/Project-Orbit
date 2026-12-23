package mchorse.bbs_mod.mixin.client.vfx;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 timing fix: re-fire {@code CustomVertexConsumerProvider.drawLayer} right after
 * {@code RenderLayer.startDrawing()} so fixed-function blend modes survive into the draw.
 */
@Mixin(RenderLayer.class)
public class RenderLayerBlendReapplyMixin
{
    @Inject(
        method = "draw(Lnet/minecraft/client/render/BuiltBuffer;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderLayer;startDrawing()V", shift = At.Shift.AFTER),
        require = 0)
    private void vfx$reapplyBlendAfterStartDrawing(CallbackInfo ci)
    {
        CustomVertexConsumerProvider.drawLayer((RenderLayer) (Object) this);
    }
}
