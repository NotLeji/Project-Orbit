package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes active creative tab, scroll position, and search input on {@link CreativeInventoryScreen}.
 */
@Mixin(CreativeInventoryScreen.class)
public interface CreativeInventoryScreenPovAccessor
{
    @Accessor("selectedTab")
    public static ItemGroup bbs$getSelectedTab()
    {
        throw new AssertionError();
    }

    @Accessor("scrollPosition")
    public float bbs$getScrollPosition();

    @Accessor("searchBox")
    public TextFieldWidget bbs$getSearchBox();
}
