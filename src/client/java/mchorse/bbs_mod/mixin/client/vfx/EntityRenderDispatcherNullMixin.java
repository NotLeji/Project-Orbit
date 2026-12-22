package mchorse.bbs_mod.mixin.client.vfx;

import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.forms.WindForm;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Null-safe {@code shouldRender} for Iris shadow passes and frustum bypass for large VFX forms.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherNullMixin
{
    private static final Logger LOG = LoggerFactory.getLogger("bbs");


    @Inject(method = "shouldRender(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/Frustum;DDD)Z",
        at = @At("HEAD"), cancellable = true)
    private void bbs$nullSafeShouldRender(Entity entity, Frustum frustum,
        double x, double y, double z, CallbackInfoReturnable<Boolean> cir)
    {
        EntityRenderer<?> renderer = ((EntityRenderDispatcher) (Object) this).getRenderer(entity);

        if (renderer == null)
        {
            LOG.warn("[shadow] entity without renderer (skipped): {} ({})", entity.getType(), entity.getUuid());
            cir.setReturnValue(false);

            return;
        }

        if (entity instanceof ActorEntity actor)
        {
            if (actor.getForm() instanceof WindForm || actor.getForm() instanceof CurveForm)
            {
                cir.setReturnValue(true);
            }
        }
    }
}
