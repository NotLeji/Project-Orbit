package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.recipebook.RecipeBookResults;
import net.minecraft.client.gui.screen.recipebook.RecipeBookWidget;
import net.minecraft.client.gui.screen.recipebook.RecipeGroupButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.ToggleButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes recipe book tab, filter, search, and results page on {@link RecipeBookWidget}.
 */
@Mixin(RecipeBookWidget.class)
public interface RecipeBookWidgetPovAccessor
{
    @Accessor("currentTab")
    public RecipeGroupButtonWidget bbs$getCurrentTab();

    @Accessor("tabButtons")
    public List<RecipeGroupButtonWidget> bbs$getTabButtons();

    @Accessor("toggleCraftableButton")
    public ToggleButtonWidget bbs$getToggleCraftableButton();

    @Accessor("searchField")
    public TextFieldWidget bbs$getSearchField();

    @Accessor("recipesArea")
    public RecipeBookResults bbs$getRecipesArea();
}
