package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.sound.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes raw configured volume and pitch fields before {@code AbstractSoundInstance#getSoundSet}
 * resolves {@code this.sound}.
 */
@Mixin(AbstractSoundInstance.class)
public interface AbstractSoundInstanceAccessor
{
    @Accessor("volume")
    public float bbs$getVolume();


    @Accessor("pitch")
    public float bbs$getPitch();
}
