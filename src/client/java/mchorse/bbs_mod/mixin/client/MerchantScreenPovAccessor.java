package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes selected trade index and scroll offset on {@link MerchantScreen}.
 */
@Mixin(MerchantScreen.class)
public interface MerchantScreenPovAccessor
{
    @Accessor("selectedIndex")
    public int bbs$getSelectedIndex();

    @Accessor("indexStartOffset")
    public int bbs$getIndexStartOffset();
}
