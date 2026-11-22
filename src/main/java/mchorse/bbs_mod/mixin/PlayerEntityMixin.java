package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.IMorphProvider;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * For some unknown reason to me, if these methods are used in {@link PlayerEntityMorphMixin}
 * then the world will be locked for some reason... by extracting write/read NBT method to
 * a separate mixin fixes it...
 */
@Mixin(PlayerEntity.class)
public class PlayerEntityMixin
{
    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    public void onWriteCustomDataToNbt(NbtCompound nbt, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            nbt.put("BBSMorph", provider.getMorph().toNbt());
        }
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    public void onReadCustomDataFromNbt(NbtCompound nbt, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            if (nbt.contains("BBSMorph"))
            {
                provider.getMorph().fromNbt(nbt.getCompound("BBSMorph"));
            }
        }
    }


    @Inject(method = "applyDamage", at = @At("TAIL"))
    public void onApplyDamage(DamageSource source, float amount, CallbackInfo info)
    {
        Entity attacker = source.getAttacker();

        if (source.isDirect() && attacker != null && attacker.getClass() == ServerPlayerEntity.class && amount > 0F)
        {
            boolean critical = AttackActionClip.isRecordingCrit();

            BBSMod.getActions().addAction((ServerPlayerEntity) attacker, () ->
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(amount);
                clip.critical.set(critical);

                return clip;
            });
        }

        if ((Object) this instanceof ServerPlayerEntity victim && victim.getClass() == ServerPlayerEntity.class && amount > 0F)
        {
            boolean fatal = victim.isDead() || victim.getHealth() <= 0F;
            boolean critical = AttackActionClip.isRecordingCrit();
            float recordedDamage = Math.min(amount, 10000F);
            String attackerName = DamageActionClip.resolveAttackerName(source);

            BBSMod.getActions().addAction(victim, () ->
            {
                DamageActionClip clip = new DamageActionClip();

                clip.damage.set(recordedDamage);
                clip.fatal.set(fatal);
                clip.critical.set(critical);
                clip.attackerName.set(attackerName);

                return clip;
            });
        }
    }


    @Inject(method = "attack", at = @At("HEAD"))
    public void onAttackHead(Entity target, CallbackInfo info)
    {
        if ((Object) this instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            boolean critical = AttackActionClip.evaluateVanillaCrit(
                player.getAttackCooldownProgress(0.5F),
                player.fallDistance,
                player.isOnGround(),
                player.isClimbing(),
                player.isTouchingWater(),
                player.hasStatusEffect(StatusEffects.BLINDNESS),
                player.hasVehicle(),
                target instanceof LivingEntity,
                player.isSprinting()
            );

            AttackActionClip.setRecordingCrit(critical);
        }
    }

    @Inject(method = "attack", at = @At("RETURN"))
    public void onAttackReturn(Entity target, CallbackInfo info)
    {
        if ((Object) this instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            AttackActionClip.clearRecordingCrit();
        }
    }

    @Inject(method = "getBaseDimensions", at = @At("RETURN"), cancellable = true)
    public void onGetDimensions(CallbackInfoReturnable<EntityDimensions> info)
    {
        if (this instanceof IMorphProvider provider)
        {
            Form form = provider.getMorph().getForm();

            if (form != null && form.hitbox.get())
            {
                PlayerEntity player = (PlayerEntity) (Object) this;
                EntityDimensions dimensions = info.getReturnValue();
                float height = form.hitboxHeight.get() * (player.isSneaking() ? form.hitboxSneakMultiplier.get() : 1F);

                if (dimensions.fixed())
                {
                    info.setReturnValue(EntityDimensions.fixed(form.hitboxWidth.get(), height));
                }
                else
                {
                    info.setReturnValue(EntityDimensions.changing(form.hitboxWidth.get(), height));
                }
            }
        }
    }

}