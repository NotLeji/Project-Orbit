package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.recipebook.RecipeBookResults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes current page index on {@link RecipeBookResults}.
 */
@Mixin(RecipeBookResults.class)
public interface RecipeBookResultsPovAccessor
{
    @Accessor("currentPage")
    public int bbs$getCurrentPage();
}
