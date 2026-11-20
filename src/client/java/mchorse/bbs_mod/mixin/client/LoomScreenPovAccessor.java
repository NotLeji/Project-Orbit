package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.LoomScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes scroll position and dye-pattern validity on {@link LoomScreen}.
 */
@Mixin(LoomScreen.class)
public interface LoomScreenPovAccessor
{
    @Accessor("scrollPosition")
    public float bbs$getScrollPosition();

    @Accessor("canApplyDyePattern")
    public boolean bbs$canApplyDyePattern();
}
