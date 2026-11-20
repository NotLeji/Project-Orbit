package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.overlay.ParticleActionRenderer;
import mchorse.bbs_mod.pov.recording.ParticleRecorder;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Suppresses live player/world particles within 4.5 blocks of the camera during active POV
 * playback or editor preview, and forwards burst particle spawns to {@link ParticleRecorder}
 * during active recording.
 */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin
{
    @Inject(
        method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void bbs$suppressLiveParticlesNearPovCamera(ParticleEffect parameters, double x, double y, double z,
        double velocityX, double velocityY, double velocityZ, CallbackInfoReturnable<Particle> cir)
    {
        if (ParticleActionRenderer.shouldSuppressLiveParticle(x, y, z))
        {
            cir.setReturnValue(null);

            return;
        }

        ParticleRecorder.onParticleSpawned(parameters, x, y, z, velocityX, velocityY, velocityZ);
    }
}
