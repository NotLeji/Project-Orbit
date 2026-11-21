package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.ItemUseEffects;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Keeps close-range player action sounds listener-centered while moving during film/POV playback.
 */
@Mixin(SoundManager.class)
public class SoundManagerMixin
{
    @ModifyVariable(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"), argsOnly = true)
    private SoundInstance bbs$centerMovingPlayerSound(SoundInstance sound)
    {
        return ItemUseEffects.rewriteSoundIfCentered(sound);
    }


    @ModifyVariable(method = "play(Lnet/minecraft/client/sound/SoundInstance;I)V", at = @At("HEAD"), argsOnly = true)
    private SoundInstance bbs$centerDelayedMovingPlayerSound(SoundInstance sound)
    {
        return ItemUseEffects.rewriteSoundIfCentered(sound);
    }
}
