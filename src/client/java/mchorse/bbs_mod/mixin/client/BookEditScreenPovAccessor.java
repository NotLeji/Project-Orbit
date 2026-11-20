package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes writable pages, signing mode, title, and page index on {@link BookEditScreen}.
 */
@Mixin(BookEditScreen.class)
public interface BookEditScreenPovAccessor
{
    @Accessor("signing")
    public boolean bbs$isSigning();

    @Accessor("currentPage")
    public int bbs$getCurrentPage();

    @Accessor("pages")
    public List<String> bbs$getPages();

    @Accessor("title")
    public String bbs$getTitle();
}
