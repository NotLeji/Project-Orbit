package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.pov.hand.HandState;
import mchorse.bbs_mod.pov.hand.PovHandDepthManager;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pathways.HandRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Integrates Iris's {@link HandRenderer} with offscreen/stencil suppression and
 * Form-backed POV hand projection and compressed {@code [0.4375, 0.5625]} depth handling.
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

            return;
        }

        if (PovHandRenderer.isRenderingIrisHand())
        {
            info.setReturnValue(true);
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


    /* ponytail: intermediary descriptor only so Loom remapJar does not strip it to bare "isHandTranslucent" */
    @Inject(method = "isHandTranslucent(Lnet/minecraft/class_1268;)Z", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void onIsHandTranslucentHand(Hand hand, CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);

            return;
        }

        if (PovHandRenderer.shouldRenderInGame())
        {
            info.setReturnValue(PovHandRenderer.isPovHandTranslucent(hand));
        }
    }


    /* ponytail: temporary compatibility for Iris 1.8.14-beta.1 paired with stable Sodium 0.8.13; revisit when stable Iris releases */
    @Inject(method = "isHandTranslucent(Lnet/minecraft/class_1799;)Z", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void onIsHandTranslucentItem(ItemStack stack, CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);

            return;
        }

        if (PovHandRenderer.shouldRenderInGame())
        {
            info.setReturnValue(PovHandRenderer.isPovHandTranslucent(stack));
        }
    }


    @Inject(method = "canRender", at = @At("HEAD"), cancellable = true)
    private void onCanRender(Camera camera, GameRenderer gameRenderer, CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen() || PovHandRenderer.isInHandEditor() || PovHandRenderer.isRenderingStencil())
        {
            info.setReturnValue(false);

            return;
        }

        if (PovHandRenderer.shouldRenderInGame())
        {
            info.setReturnValue(true);
        }
    }


    @Inject(method = "setupGlState", at = @At("HEAD"), cancellable = true)
    private void onSetupGlState(GameRenderer gameRenderer, Camera camera, Matrix4fc modelMatrix, float tickDelta, CallbackInfoReturnable<MatrixStack> info)
    {
        if (PovHandRenderer.shouldRenderInGame())
        {
            Matrix4f projection = new Matrix4f()
                .scale(1F, 1F, HandRenderer.DEPTH)
                .mul(PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect()));

            gameRenderer.loadProjectionMatrix(projection);
            info.setReturnValue(new MatrixStack());
        }
    }


    @Inject(method = "renderSolid", at = @At("HEAD"))
    private void onRenderSolidHead(CallbackInfo info)
    {
        if (PovHandRenderer.shouldRenderInGame() && Iris.isPackInUseQuick())
        {
            PovHandRenderer.RenderTarget target = PovHandRenderer.resolveRenderTarget(0F);

            if (target != null)
            {
                HandState state = HandSampler.sample(target.replay, target.exactTick);

                if (state.visible)
                {
                    PovHandRenderer.setRenderingIrisHand(true);
                    PovHandDepthManager.beginIrisSolidDepth(state.worldInteraction, state.replayInteraction);
                }
            }
        }
    }


    @Inject(method = "renderSolid", at = @At("RETURN"))
    private void onRenderSolidReturn(CallbackInfo info)
    {
        if (PovHandRenderer.isRenderingIrisHand())
        {
            PovHandDepthManager.endIrisSolidDepth();
            PovHandRenderer.setRenderingIrisHand(false);
        }
    }


    @Inject(method = "renderTranslucent", at = @At("HEAD"))
    private void onRenderTranslucentHead(CallbackInfo info)
    {
        if (PovHandRenderer.shouldRenderInGame() && Iris.isPackInUseQuick() && ((HandRenderer) (Object) this).isAnyHandTranslucent())
        {
            PovHandRenderer.RenderTarget target = PovHandRenderer.resolveRenderTarget(0F);

            if (target != null)
            {
                HandState state = HandSampler.sample(target.replay, target.exactTick);

                if (state.visible)
                {
                    PovHandRenderer.setRenderingIrisHand(true);
                    PovHandDepthManager.beginIrisTranslucentDepth(state.worldInteraction, state.replayInteraction);
                }
            }
        }
    }


    @Inject(method = "renderTranslucent", at = @At("RETURN"))
    private void onRenderTranslucentReturn(CallbackInfo info)
    {
        if (PovHandRenderer.isRenderingIrisHand())
        {
            PovHandDepthManager.endIrisTranslucentDepth();
            PovHandRenderer.setRenderingIrisHand(false);
        }
    }
}
