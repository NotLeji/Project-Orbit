package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.screen.HorseScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the mount entity on {@link HorseScreenHandler}.
 */
@Mixin(HorseScreenHandler.class)
public interface HorseScreenHandlerPovAccessor
{
    @Accessor("entity")
    public AbstractHorseEntity bbs$getEntity();
}
