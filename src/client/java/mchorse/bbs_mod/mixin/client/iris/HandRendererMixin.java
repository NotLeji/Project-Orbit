package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import net.irisshaders.iris.pathways.HandRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Integrates Iris's {@link HandRenderer} with offscreen/stencil suppression and disables
 * Iris's separate hand pass while BBS renders POV hands in 3D world space.
 */
@Mixin(value = HandRenderer.class, remap = false)
public class HandRendererMixin
{
    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true)
    private void onIsActive(CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);
        }
    }


    @Inject(method = "isRenderingSolid", at = @At("HEAD"), cancellable = true)
    private void onIsRenderingSolid(CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);
        }
    }


    @Inject(method = "isHandTranslucent", at = @At("HEAD"), cancellable = true)
    private void onIsHandTranslucent(ItemStack stack, CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);
        }
    }


    @Inject(method = "canRender", at = @At("HEAD"), cancellable = true)
    private void onCanRender(Camera camera, GameRenderer gameRenderer, CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen()
            || PovHandRenderer.isInHandEditor()
            || PovHandRenderer.isRenderingStencil()
            || PovHandRenderer.shouldRenderInGame())
        {
            info.setReturnValue(false);
        }
    }
}
