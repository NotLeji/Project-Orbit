package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.pov.camera.PovPlayerProtection;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cancels damage on live server players while protected by active borrowed-equipment film playback.
 */
@Mixin(ServerPlayerEntity.class)
public class ServerPlayerEntityPovMixin
{
    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    public void bbs$cancelDamageDuringPov(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir)
    {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;

        if (PovPlayerProtection.isProtected(player))
        {
            cir.setReturnValue(false);
        }
    }
}
