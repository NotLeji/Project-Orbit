package mchorse.bbs_mod.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mchorse.bbs_mod.client.NightVision;
import mchorse.bbs_mod.pov.overlay.PovDarknessHelper;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies POV {@code darkness} overrides and editor fullbright to Minecraft's lightmap.
 */
@Mixin(LightmapTextureManager.class)
public class LightmapTextureManagerPovMixin
{
    @Shadow
    private boolean dirty;

    @Unique
    private boolean bbs$lastEditorNightVision;


    /**
     * Marks lightmap dirty whenever editor night vision flips, even if a caching mod cancels
     * {@code tick()} or the setting changed from the UI without calling {@code tick()}.
     */
    @Inject(method = "update(F)V", at = @At("HEAD"))
    private void bbs$dirtyOnNightVisionChange(float delta, CallbackInfo ci)
    {
        boolean enabled = NightVision.isEnabled();

        if (enabled != this.bbs$lastEditorNightVision)
        {
            this.bbs$lastEditorNightVision = enabled;
            this.dirty = true;
        }
    }


    /**
     * Scopes editor fullbright to the world lightmap so sky and fog colors in
     * {@code BackgroundRenderer} stay dark at night.
     */
    @WrapOperation(
        method = "update(F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;hasStatusEffect(Lnet/minecraft/registry/entry/RegistryEntry;)Z"
        )
    )
    private boolean bbs$hasEditorNightVision(ClientPlayerEntity player, RegistryEntry<StatusEffect> effect, Operation<Boolean> original)
    {
        if (effect == StatusEffects.NIGHT_VISION && NightVision.isEnabled())
        {
            return true;
        }

        return original.call(player, effect);
    }


    @WrapOperation(
        method = "update(F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F"
        )
    )
    private float bbs$editorNightVisionStrength(LivingEntity entity, float delta, Operation<Float> original)
    {
        if (NightVision.isEnabled())
        {
            return 1F;
        }

        return original.call(entity, delta);
    }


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
