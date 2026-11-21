package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.item.ReleaseUseItemActionClip;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class LivingEntityMixin
{
    @Inject(method = "applyDamage", at = @At("HEAD"))
    public void onApplyDamage(DamageSource source, float amount, CallbackInfo info)
    {
        Entity attacker = source.getAttacker();

        if (source.isDirect() && attacker != null && attacker.getClass() == ServerPlayerEntity.class)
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
            boolean directPlayerMelee = source.isDirect() && attacker instanceof ServerPlayerEntity && attacker != victim;

            if (!directPlayerMelee)
            {
                boolean bypasses = source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
                boolean fatal = DamageActionClip.isFatalDamage(amount, victim.getHealth(), victim.getAbsorptionAmount(), bypasses);
                float recordedDamage = Math.min(amount, 10000F);

                BBSMod.getActions().addAction(victim, () ->
                {
                    DamageActionClip clip = new DamageActionClip();

                    clip.damage.set(recordedDamage);
                    clip.fatal.set(fatal);

                    return clip;
                });
            }
        }
    }

    /**
     * The exact vanilla moment a drawn bow fires or a trident launches:
     * stopUsingItem() calls onStoppedUsing() with the remaining use ticks, so
     * this is where the release is recorded - with the very charge the take
     * had. The getClass() check keeps the playback fake player out.
     */
    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    public void onStopUsingItem(CallbackInfo info)
    {
        if ((Object) this instanceof ServerPlayerEntity player && player.getClass() == ServerPlayerEntity.class)
        {
            ItemStack active = player.getActiveItem();

            if (active.isEmpty())
            {
                return;
            }

            boolean mainHand = player.getActiveHand() == Hand.MAIN_HAND;
            int charge = active.getMaxUseTime(player) - player.getItemUseTimeLeft();
            ItemStack stack = active.copy();
            ItemStack recordedProjectile = player.getProjectileType(active).copy();

            /* Creative players shoot without ammo and vanilla substitutes a
             * plain arrow, but the fake player has no creative mode - so the
             * substitute is baked into the clip instead */
            if (recordedProjectile.isEmpty() && stack.getItem() instanceof RangedWeaponItem && player.getAbilities().creativeMode)
            {
                recordedProjectile = new ItemStack(Items.ARROW);
            }

            ItemStack projectile = recordedProjectile;

            /* TridentItem.onStoppedUsing's own fork, evaluated here because it
             * asks the WORLD, not the item: a riptide trident released in water
             * or rain launches its owner and is never thrown. The playback fake
             * player always stands dry, so the answer has to be recorded. */
            boolean riptide = charge >= 10 && EnchantmentHelper.getTridentSpinAttackStrength(active, player) > 0F && player.isTouchingWaterOrRain();

            BBSMod.getActions().addAction(player, () ->
            {
                ReleaseUseItemActionClip clip = new ReleaseUseItemActionClip();

                clip.itemStack.set(stack);
                clip.hand.set(mainHand);
                clip.charge.set(charge);
                clip.projectile.set(projectile);
                clip.riptide.set(riptide);

                return clip;
            });
        }
    }

    /* @Inject(method = "swingHand(Lnet/minecraft/util/Hand;Z)V", at = @At("HEAD"), cancellable = true)
    public void onSwingHand(Hand hand, boolean fromServerPlayer, CallbackInfo info)
    {
        info.cancel();
    } */
}