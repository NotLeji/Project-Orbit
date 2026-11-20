package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Map;

/**
 * Renders the vanilla {@code 147x166} Recipe Book side panel, toggle button, tabs,
 * 5x4 recipe slot grid, search text, page indicators, and ghost ingredient overlays.
 */
public final class GuiRecipeBookRenderer
{
    private static final Identifier RECIPE_BOOK_TEX = Identifier.ofVanilla("textures/gui/recipe_book.png");
    private static final Identifier BUTTON_TEX = Identifier.ofVanilla("recipe_book/button");
    private static final Identifier TAB_TEX = Identifier.ofVanilla("recipe_book/tab");
    private static final Identifier TAB_SELECTED_TEX = Identifier.ofVanilla("recipe_book/tab_selected");
    private static final Identifier FILTER_ENABLED_TEX = Identifier.ofVanilla("recipe_book/filter_enabled");
    private static final Identifier FILTER_DISABLED_TEX = Identifier.ofVanilla("recipe_book/filter_disabled");
    private static final Identifier FURNACE_FILTER_ENABLED_TEX = Identifier.ofVanilla("recipe_book/furnace_filter_enabled");
    private static final Identifier FURNACE_FILTER_DISABLED_TEX = Identifier.ofVanilla("recipe_book/furnace_filter_disabled");
    private static final Identifier SLOT_CRAFTABLE_TEX = Identifier.ofVanilla("recipe_book/slot_craftable");
    private static final Identifier SLOT_UNCRAFTABLE_TEX = Identifier.ofVanilla("recipe_book/slot_uncraftable");
    private static final Identifier PAGE_BACKWARD_TEX = Identifier.ofVanilla("recipe_book/page_backward");
    private static final Identifier PAGE_FORWARD_TEX = Identifier.ofVanilla("recipe_book/page_forward");


    /**
     * Draws the recipe book toggle button on supported screens and the full side panel when open.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, GuiSlotSchema schema, GuiRecipeBook book, int guiX, int guiY)
    {
        if (drawContext == null || schema == null || book == null || !book.supported)
        {
            return;
        }

        int btnX = resolveToggleButtonX(schema, guiX);
        int btnY = resolveToggleButtonY(schema, guiY);

        drawContext.drawGuiTexture(BUTTON_TEX, btnX, btnY, 20, 18);

        if (!book.open)
        {
            return;
        }

        int panelX = guiX - GuiRecipeBook.PANEL_WIDTH - 2;
        int panelY = guiY;

        drawContext.drawTexture(RECIPE_BOOK_TEX, panelX, panelY, 1, 1, GuiRecipeBook.PANEL_WIDTH, GuiRecipeBook.PANEL_HEIGHT);

        renderTabs(drawContext, mc, schema.guiId(), book.tab, panelX, panelY);
        renderFilterAndSearch(drawContext, mc, schema.guiId(), book, panelX, panelY);
        renderRecipeGrid(drawContext, mc, schema.guiId(), book, panelX, panelY);
    }


    /**
     * Draws ghost ingredient highlights and stacks into empty crafting or furnace slots.
     */
    public static void renderGhostSlots(DrawContext drawContext, MinecraftClient mc, GuiSlotSchema schema, GuiRecipeBook book,
        Map<Integer, ItemStack> existingSlots, int guiX, int guiY)
    {
        if (drawContext == null || schema == null || book == null || !book.open || book.ghostSlots.isEmpty())
        {
            return;
        }

        List<GuiSlotSchema.SlotDef> targetSlots = schema.craftingSlots().isEmpty() ? schema.containerSlots() : schema.craftingSlots();

        for (GuiSlotSchema.SlotDef def : targetSlots)
        {
            ItemStack ghost = book.ghostSlots.get(def.index());

            if (ghost == null || ghost.isEmpty())
            {
                continue;
            }

            ItemStack occupied = existingSlots.get(def.index());

            if (occupied != null && !occupied.isEmpty())
            {
                continue;
            }

            int sx = guiX + def.x();
            int sy = guiY + def.y();

            drawContext.fill(sx, sy, sx + 16, sy + 16, def.result() ? 0x50FFFFFF : 0x45FF4040);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, ghost, sx, sy);
        }
    }


    private static int resolveToggleButtonX(GuiSlotSchema schema, int guiX)
    {
        if (GuiSlotSchema.GUI_INVENTORY.equals(schema.guiId()))
        {
            return guiX + 104;
        }

        if (GuiSlotSchema.GUI_CRAFTING_TABLE.equals(schema.guiId()))
        {
            return guiX + 5;
        }

        return guiX + 20;
    }


    private static int resolveToggleButtonY(GuiSlotSchema schema, int guiY)
    {
        if (GuiSlotSchema.GUI_INVENTORY.equals(schema.guiId()))
        {
            return guiY + 61;
        }

        if (GuiSlotSchema.GUI_CRAFTING_TABLE.equals(schema.guiId()))
        {
            return guiY + 34;
        }

        return guiY + 34;
    }


    private static void renderTabs(DrawContext drawContext, MinecraftClient mc, String guiId, int selectedTab, int panelX, int panelY)
    {
        List<ItemStack> icons = GuiRecipeBook.getTabIcons(guiId);
        int clampedTab = MathUtils.clamp(selectedTab, 0, Math.max(0, icons.size() - 1));

        for (int i = 0; i < icons.size(); i++)
        {
            boolean selected = i == clampedTab;
            int tx = panelX - 30 + (selected ? -2 : 0);
            int ty = panelY + 3 + i * 27;

            drawContext.drawGuiTexture(selected ? TAB_SELECTED_TEX : TAB_TEX, tx, ty, 35, 27);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, icons.get(i), tx + 9, ty + 5);
        }
    }


    private static void renderFilterAndSearch(DrawContext drawContext, MinecraftClient mc, String guiId, GuiRecipeBook book, int panelX, int panelY)
    {
        boolean cooking = GuiSlotSchema.GUI_FURNACE.equals(guiId)
            || GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId)
            || GuiSlotSchema.GUI_SMOKER.equals(guiId);
        Identifier filterTex;

        if (cooking)
        {
            filterTex = book.filterCraftable ? FURNACE_FILTER_ENABLED_TEX : FURNACE_FILTER_DISABLED_TEX;
        }
        else
        {
            filterTex = book.filterCraftable ? FILTER_ENABLED_TEX : FILTER_DISABLED_TEX;
        }

        drawContext.drawGuiTexture(filterTex, panelX + 110, panelY + 12, 26, 16);

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (font != null)
        {
            String displaySearch = book.search.isEmpty() ? "Search..." : book.search;
            int color = book.search.isEmpty() ? 0xFFA0A0A0 : 0xFFFFFFFF;

            drawContext.drawTextWithShadow(font, font.trimToWidth(displaySearch, 78), panelX + 26, panelY + 16, color);
        }
    }


    private static void renderRecipeGrid(DrawContext drawContext, MinecraftClient mc, String guiId, GuiRecipeBook book, int panelX, int panelY)
    {
        List<ItemStack> items = GuiRecipeBook.collectDisplayResults(mc, guiId, book.search);
        int totalPages = Math.max(1, (int) Math.ceil(items.size() / (double) GuiRecipeBook.PAGE_SIZE));
        int page = MathUtils.clamp(book.page, 0, totalPages - 1);
        int start = page * GuiRecipeBook.PAGE_SIZE;

        for (int row = 0; row < GuiRecipeBook.GRID_ROWS; row++)
        {
            for (int col = 0; col < GuiRecipeBook.GRID_COLS; col++)
            {
                int idx = start + row * GuiRecipeBook.GRID_COLS + col;

                if (idx >= items.size())
                {
                    break;
                }

                int sx = panelX + 11 + col * 25;
                int sy = panelY + 31 + row * 25;

                drawContext.drawGuiTexture(book.filterCraftable ? SLOT_CRAFTABLE_TEX : SLOT_UNCRAFTABLE_TEX, sx, sy, 25, 25);
                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, items.get(idx), sx + 4, sy + 4);
            }
        }

        if (totalPages > 1)
        {
            drawContext.drawGuiTexture(PAGE_BACKWARD_TEX, panelX + 38, panelY + 137, 12, 17);
            drawContext.drawGuiTexture(PAGE_FORWARD_TEX, panelX + 93, panelY + 137, 12, 17);

            if (mc != null && mc.textRenderer != null)
            {
                String pageLabel = (page + 1) + "/" + totalPages;

                drawContext.drawCenteredTextWithShadow(mc.textRenderer, pageLabel, panelX + 73, panelY + 141, 0xFFFFFFFF);
            }
        }
    }


    private GuiRecipeBookRenderer()
    {}
}
