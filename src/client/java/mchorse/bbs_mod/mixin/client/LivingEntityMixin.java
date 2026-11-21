package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.NightVision;
import mchorse.bbs_mod.pov.overlay.PovDarknessHelper;
import mchorse.bbs_mod.pov.overlay.PovNauseaApplier;
import mchorse.bbs_mod.selectors.ISelectorOwnerProvider;
import mchorse.bbs_mod.selectors.SelectorOwner;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity implements ISelectorOwnerProvider
{
    public SelectorOwner selector = new SelectorOwner((LivingEntity) (Object) this);

    protected LivingEntityMixin(EntityType<?> type, World world)
    {
        super(type, world);
    }

    @Override
    public SelectorOwner getOwner()
    {
        return this.selector;
    }

    /**
     * The editor's fullbright, for the paths that ask the player directly: the player and the
     * entity the camera is on can see in the dark, and nothing has been added to either.
     */
    @Inject(method = "hasStatusEffect", at = @At("HEAD"), cancellable = true)
    private void bbs$hasNightVision(RegistryEntry<StatusEffect> effect, CallbackInfoReturnable<Boolean> cir)
    {
        if (effect == StatusEffects.NIGHT_VISION && PovDarknessHelper.getNightVisionStrength() > 0F && this.bbs$isCameraSubject())
        {
            cir.setReturnValue(true);

            return;
        }

        if (effect == StatusEffects.NAUSEA && PovNauseaApplier.getIntensity() > 0.001F && this.bbs$isCameraSubject())
        {
            cir.setReturnValue(true);

            return;
        }

        if (!NightVision.isEnabled() || !this.bbs$isCameraSubject())
        {
            return;
        }

        if (effect == StatusEffects.NIGHT_VISION)
        {
            cir.setReturnValue(true);
        }
        else if (effect == StatusEffects.DARKNESS)
        {
            cir.setReturnValue(false);
        }
    }

    /**
     * Darkness is what the darkness fog and the lightmap fade are drawn from; a fullbright scene
     * has no darkness to render, so the query answers nothing.
     */
    @Inject(method = "getStatusEffect", at = @At("HEAD"), cancellable = true)
    private void bbs$getNightVision(RegistryEntry<StatusEffect> effect, CallbackInfoReturnable<StatusEffectInstance> cir)
    {
        if (effect == StatusEffects.DARKNESS && NightVision.isEnabled() && this.bbs$isCameraSubject())
        {
            cir.setReturnValue(null);
        }
    }

    private boolean bbs$isCameraSubject()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc != null && ((Object) this == mc.player || (Object) this == mc.cameraEntity);
    }
}
