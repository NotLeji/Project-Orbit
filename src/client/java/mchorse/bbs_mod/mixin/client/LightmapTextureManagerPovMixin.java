package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.overlay.PovDarknessHelper;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies POV {@code darkness} intensity and pulse overrides to Minecraft's lightmap.
 */
@Mixin(LightmapTextureManager.class)
public class LightmapTextureManagerPovMixin
{
    @Inject(method = "getDarknessFactor(F)F", at = @At("RETURN"), cancellable = true)
    private void bbs$applyPovDarknessFactor(float delta, CallbackInfoReturnable<Float> cir)
    {
        float pov = PovDarknessHelper.getDarknessIntensity();

        if (pov > 0F)
        {
            cir.setReturnValue(Math.max(cir.getReturnValue(), pov));
        }
    }


    @Inject(method = "getDarkness(Lnet/minecraft/entity/LivingEntity;FF)F", at = @At("RETURN"), cancellable = true)
    private void bbs$applyPovDarknessPulse(LivingEntity entity, float factor, float delta, CallbackInfoReturnable<Float> cir)
    {
        if (PovDarknessHelper.getDarknessIntensity() > 0F)
        {
            float age = entity != null ? entity.age - delta : 0F;
            float povDarkness = PovDarknessHelper.computeEffectiveDarkness(age);

            cir.setReturnValue(Math.max(cir.getReturnValue(), povDarkness));
        }
    }
}
