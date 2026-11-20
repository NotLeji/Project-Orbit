package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.StonecutterScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes scroll amount on {@link StonecutterScreen}.
 */
@Mixin(StonecutterScreen.class)
public interface StonecutterScreenPovAccessor
{
    @Accessor("scrollAmount")
    public float bbs$getScrollAmount();
}
