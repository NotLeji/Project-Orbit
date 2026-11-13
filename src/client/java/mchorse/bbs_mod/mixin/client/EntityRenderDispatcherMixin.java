package mchorse.bbs_mod.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.forms.CurveForm;
import mchorse.bbs_mod.forms.forms.WindForm;
import org.apache.logging.log4j.LogManager;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin
{
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void bbs$shouldRenderSnapPlayer(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir)
    {
        if (PreviewSnap.shouldHidePlayer(entity))
        {
            cir.setReturnValue(false);

            return;
        }

        EntityRenderer<?> renderer = ((EntityRenderDispatcher) (Object) this).getRenderer(entity);

        if (renderer == null)
        {
            LogManager.getLogger("bbs").warn("[shadow] entity without renderer (skipped): {} ({})",
                entity.getType().toString(), entity.getUuid());
            cir.setReturnValue(false);

            return;
        }

        if (entity instanceof ActorEntity actor && (actor.getForm() instanceof CurveForm || actor.getForm() instanceof WindForm))
        {
            cir.setReturnValue(true);
        }
    }


    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void bbs$cancelRenderSnapPlayer(E entity, double x, double y, double z, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci)
    {
        if (PreviewSnap.shouldHidePlayer(entity))
        {
            ci.cancel();
        }
    }


    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/EntityRenderer;render(Lnet/minecraft/entity/Entity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"
        )
    )
    private <E extends Entity> void wrapRender(EntityRenderer<E> renderer, E entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light, Operation<Void> original)
    {
        if (entity instanceof LivingEntity livingEntity)
        {
            float whiteOverlayProgress = 0;

            if (renderer instanceof LivingEntityRendererInvoker invoker)
            {
                whiteOverlayProgress = invoker.bbs$getAnimationCounter(livingEntity, tickDelta);
            }

            int o = LivingEntityRenderer.getOverlay(livingEntity, whiteOverlayProgress);

            if (MorphRenderer.renderLivingEntity(livingEntity, yaw, tickDelta, matrices, vcp, light, o))
            {
                return;
            }
        }

        original.call(renderer, entity, yaw, tickDelta, matrices, vcp, light);
    }
}