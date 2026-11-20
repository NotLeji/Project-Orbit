package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.AbstractCookingRecipe;
import net.minecraft.recipe.BlastingRecipe;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.RecipeManager;
import net.minecraft.recipe.SmeltingRecipe;
import net.minecraft.recipe.SmokingRecipe;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * State and recipe-resolution model for the POV fake Recipe Book overlay on
 * {@code inventory}, {@code crafting_table}, {@code furnace}, {@code blast_furnace}, and {@code smoker}.
 */
public class GuiRecipeBook
{
    public static final int RECIPE_OPEN_SHIFT = GuiStandardLayoutRenderer.RECIPE_OPEN_SHIFT;
    public static final int PANEL_WIDTH = 147;
    public static final int PANEL_HEIGHT = 166;
    public static final int GRID_COLS = 5;
    public static final int GRID_ROWS = 4;
    public static final int PAGE_SIZE = GRID_COLS * GRID_ROWS;

    public final boolean supported;
    public final boolean open;
    public final boolean filterCraftable;
    public final int tab;
    public final int page;
    public final String search;
    public final Map<Integer, ItemStack> ghostSlots;


    /**
     * Resolves recipe-book state from {@code clip} at {@code relativeTick}.
     */
    public static GuiRecipeBook fromClip(GuiPovActionClip clip, float relativeTick)
    {
        if (clip == null || !clip.getSchema().supportsRecipeBook())
        {
            return new GuiRecipeBook(false, false, false, 0, 0, "", Map.of());
        }

        boolean open = clip.resolveScreenBool(GuiSlotChannels.RECIPE_BOOK_OPEN, relativeTick, false);
        boolean filter = clip.resolveScreenBool(GuiSlotChannels.RECIPE_BOOK_FILTER, relativeTick, false);
        int tab = Math.max(0, clip.resolveScreenInt(GuiSlotChannels.RECIPE_BOOK_TAB, relativeTick, 0));
        int page = Math.max(0, clip.resolveScreenInt(GuiSlotChannels.RECIPE_BOOK_PAGE, relativeTick, 0));
        String search = clip.resolveScreenString(GuiSlotChannels.RECIPE_BOOK_SEARCH, relativeTick, "");
        String ghostRaw = clip.resolveScreenString(GuiSlotChannels.RECIPE_BOOK_GHOST, relativeTick, "");

        return new GuiRecipeBook(true, open, filter, tab, page, search, parseGhostSlots(ghostRaw));
    }


    /**
     * Parses serialized ghost slot items formatted as {@code "slot:itemId,slot:itemId"}.
     */
    public static Map<Integer, ItemStack> parseGhostSlots(String raw)
    {
        Map<Integer, ItemStack> result = new LinkedHashMap<>();

        if (raw == null || raw.isEmpty())
        {
            return result;
        }

        for (String entry : raw.split(","))
        {
            int sep = entry.indexOf(':');

            if (sep <= 0)
            {
                continue;
            }

            try
            {
                int slotIdx = Integer.parseInt(entry.substring(0, sep).trim());
                Identifier id = Identifier.tryParse(entry.substring(sep + 1).trim());

                if (id != null)
                {
                    Optional<Item> item = Registries.ITEM.getOrEmpty(id);

                    if (item.isPresent())
                    {
                        result.put(slotIdx, new ItemStack(item.get()));
                    }
                }
            }
            catch (NumberFormatException ignored)
            {
                /* Skip invalid slot entry */
            }
        }

        return result;
    }


    /**
     * Collects display recipe result stacks matching {@code guiId} and {@code search}.
     */
    public static List<ItemStack> collectDisplayResults(MinecraftClient mc, String guiId, String search)
    {
        List<ItemStack> results = new ArrayList<>();

        if (mc == null || mc.world == null)
        {
            return results;
        }

        RecipeManager manager = mc.world.getRecipeManager();
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        boolean isFurnace = GuiSlotSchema.GUI_FURNACE.equals(guiId);
        boolean isBlast = GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId);
        boolean isSmoker = GuiSlotSchema.GUI_SMOKER.equals(guiId);

        for (RecipeEntry<?> entry : manager.values())
        {
            Object recipe = entry.value();
            boolean matchesType;

            if (isFurnace)
            {
                matchesType = recipe instanceof SmeltingRecipe;
            }
            else if (isBlast)
            {
                matchesType = recipe instanceof BlastingRecipe;
            }
            else if (isSmoker)
            {
                matchesType = recipe instanceof SmokingRecipe;
            }
            else
            {
                matchesType = recipe instanceof CraftingRecipe;
            }

            if (!matchesType)
            {
                continue;
            }

            ItemStack output = entry.value().getResult(mc.world.getRegistryManager());

            if (output == null || output.isEmpty())
            {
                continue;
            }

            if (!query.isEmpty())
            {
                String name = output.getName().getString().toLowerCase(Locale.ROOT);

                if (!name.contains(query))
                {
                    continue;
                }
            }

            results.add(output);

            if (results.size() >= 200)
            {
                break;
            }
        }

        return results;
    }


    /**
     * Returns representative tab icons for crafting or smelting recipe books.
     */
    public static List<ItemStack> getTabIcons(String guiId)
    {
        boolean cooking = GuiSlotSchema.GUI_FURNACE.equals(guiId)
            || GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId)
            || GuiSlotSchema.GUI_SMOKER.equals(guiId);

        if (cooking)
        {
            return List.of(
                new ItemStack(Items.COMPASS),
                new ItemStack(Items.COOKED_BEEF),
                new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.STONE)
            );
        }

        return List.of(
            new ItemStack(Items.COMPASS),
            new ItemStack(Items.IRON_AXE),
            new ItemStack(Items.BRICKS),
            new ItemStack(Items.LAVA_BUCKET),
            new ItemStack(Items.REDSTONE)
        );
    }


    public GuiRecipeBook(
        boolean supported,
        boolean open,
        boolean filterCraftable,
        int tab,
        int page,
        String search,
        Map<Integer, ItemStack> ghostSlots
    )
    {
        this.supported = supported;
        this.open = open;
        this.filterCraftable = filterCraftable;
        this.tab = tab;
        this.page = page;
        this.search = search == null ? "" : search;
        this.ghostSlots = ghostSlots;
    }
}
