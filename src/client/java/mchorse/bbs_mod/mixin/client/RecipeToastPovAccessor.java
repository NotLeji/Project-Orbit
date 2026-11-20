package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.RecipeToast;
import net.minecraft.recipe.RecipeEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes unlocked recipes on {@link RecipeToast} for {@code ToastRecorder}.
 */
@Mixin(RecipeToast.class)
public interface RecipeToastPovAccessor
{
    @Accessor("recipes")
    public List<RecipeEntry<?>> bbs$getRecipes();
}
