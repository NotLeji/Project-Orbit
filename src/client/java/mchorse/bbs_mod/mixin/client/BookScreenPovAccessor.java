package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes page contents and current page index on {@link BookScreen}.
 */
@Mixin(BookScreen.class)
public interface BookScreenPovAccessor
{
    @Accessor("contents")
    public BookScreen.Contents bbs$getContents();

    @Accessor("pageIndex")
    public int bbs$getPageIndex();
}
