package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.CreativeInventoryTabs;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import mchorse.bbs_mod.pov.gui.GuiSlotDragPreview;
import mchorse.bbs_mod.pov.gui.GuiTypeEntry;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renders the {@code creative_inventory} tabs (with Fabric page pagination and {@code < | >} controls),
 * search bar, scrollbar, 9x5 catalog grid, and survival inventory tab.
 */
public final class CreativeScreenRenderer
{
    private static final int CATEGORY_TABS_PER_PAGE = 10;
    private static final Identifier SCROLLER_TEX = Identifier.ofVanilla("container/creative_inventory/scroller");
    private static final Identifier SCROLLER_DIS_TEX = Identifier.ofVanilla("container/creative_inventory/scroller_disabled");
    private static final Identifier FABRIC_BUTTONS_TEX = Identifier.of("fabric", "textures/gui/creative_buttons.png");


    /**
     * Renders the active creative inventory screen, paged category tabs, special tabs, and body slots.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Replay replay, ReplayKeyframes keyframes,
        GuiPovActionClip clip, float relTick, float exactTick, GuiSlotSchema schema,
        Map<Integer, ItemStack> containerSlots, int guiX, int guiY,
        float cursorScreenX, float cursorScreenY, GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        if (drawContext == null || clip == null)
        {
            return;
        }

        if (mc != null && mc.world != null)
        {
            ItemGroups.updateDisplayContext(mc.world.getEnabledFeatures(), mc.options != null && mc.options.getOperatorItemsTab().getValue(), mc.world.getRegistryManager());
        }

        List<ItemGroup> tabs = CreativeInventoryTabs.getTabs();
        int tabIdx = clip.resolveScreenInt(GuiSlotChannels.CREATIVE_TAB, relTick, 0);
        String tabId = clip.resolveScreenString(GuiSlotChannels.CREATIVE_TAB_ID, relTick, "");
        ItemGroup activeTab = CreativeInventoryTabs.resolveTab(tabs, tabIdx, tabId);
        List<ItemGroup> categoryTabs = new ArrayList<>();
        List<ItemGroup> specialTabs = new ArrayList<>();

        partitionTabs(tabs, categoryTabs, specialTabs);

        int pageCount = Math.max(1, (categoryTabs.size() + CATEGORY_TABS_PER_PAGE - 1) / CATEGORY_TABS_PER_PAGE);
        int currentPage = resolveCurrentPage(clip, relTick, activeTab, categoryTabs, pageCount);
        List<TabSlot> visibleTabs = collectVisibleTabs(categoryTabs, specialTabs, currentPage, guiX, guiY);

        ItemGroup.Type tabType = activeTab != null ? activeTab.getType() : ItemGroup.Type.CATEGORY;
        boolean isSearch = tabType == ItemGroup.Type.SEARCH;
        boolean isInventoryTab = tabType == ItemGroup.Type.INVENTORY;
        Identifier bgTex = isInventoryTab ? GuiTypeEntry.CREATIVE_INVENTORY_TEXTURE
            : (isSearch ? GuiTypeEntry.CREATIVE_SEARCH_TEXTURE : GuiTypeEntry.CREATIVE_ITEMS_TEXTURE);

        renderTabs(drawContext, mc, visibleTabs, activeTab, false);
        drawContext.drawTexture(bgTex, guiX, guiY, 0, 0, 195, 136);
        renderTabs(drawContext, mc, visibleTabs, activeTab, true);
        renderPageButtons(drawContext, currentPage, pageCount, guiX, guiY, cursorScreenX, cursorScreenY);

        if (isInventoryTab)
        {
            renderSurvivalTab(drawContext, mc, replay, keyframes, exactTick, guiX, guiY, cursorScreenX, cursorScreenY, dragState, dragPreviewStack);

            return;
        }

        TextRenderer font = mc != null ? mc.textRenderer : null;
        String search = clip.resolveScreenString(GuiSlotChannels.CREATIVE_SEARCH, relTick, "");
        float scroll = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.CREATIVE_SCROLL, relTick, 0F), 0F, 1F);

        if (font != null && activeTab != null)
        {
            drawContext.drawText(font, activeTab.getDisplayName(), guiX + 8, guiY + 6, 0x404040, false);

            if (isSearch && !search.isEmpty())
            {
                drawContext.drawTextWithShadow(font, font.trimToWidth(search, 86), guiX + 82, guiY + 6, 0xFFFFFFFF);
            }
        }

        List<ItemStack> catalog = CreativeInventoryTabs.getDisplayStacks(activeTab, isSearch ? search : "");
        int totalRows = Math.max(0, (catalog.size() + 8) / 9 - 5);
        int startRow = Math.round(scroll * totalRows);
        int thumbY = guiY + 18 + Math.round(scroll * 95F);

        drawContext.drawGuiTexture(totalRows > 0 ? SCROLLER_TEX : SCROLLER_DIS_TEX, guiX + 175, thumbY, 12, 15);

        for (int row = 0; row < 5; row++)
        {
            for (int col = 0; col < 9; col++)
            {
                int slotIdx = row * 9 + col;
                ItemStack catalogStack = resolveCatalogItem(catalog, (startRow + row) * 9 + col);
                ItemStack overrideStack = isSearch || !catalog.isEmpty() ? ItemStack.EMPTY : containerSlots.get(slotIdx);
                ItemStack stack = overrideStack != null && !overrideStack.isEmpty() ? overrideStack : catalogStack;

                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, stack, guiX + 9 + col * 18, guiY + 18 + row * 18);
            }
        }

        renderHotbarOnly(drawContext, mc, keyframes, exactTick, schema, guiX, guiY, dragState, dragPreviewStack);
    }


    private static void partitionTabs(List<ItemGroup> tabs, List<ItemGroup> categoryTabs, List<ItemGroup> specialTabs)
    {
        for (ItemGroup group : tabs)
        {
            if (group == null)
            {
                continue;
            }

            if (group.isSpecial() || group.getType() != ItemGroup.Type.CATEGORY || group.getColumn() >= 5)
            {
                specialTabs.add(group);
            }
            else
            {
                categoryTabs.add(group);
            }
        }
    }


    private static int resolveCurrentPage(GuiPovActionClip clip, float relTick, ItemGroup activeTab,
        List<ItemGroup> categoryTabs, int pageCount)
    {
        int activeCategoryIndex = activeTab != null ? categoryTabs.indexOf(activeTab) : -1;

        if (activeCategoryIndex >= 0)
        {
            return activeCategoryIndex / CATEGORY_TABS_PER_PAGE;
        }

        int recordedPage = clip.resolveScreenInt(GuiSlotChannels.CREATIVE_PAGE, relTick, -1);

        return recordedPage >= 0 ? MathUtils.clamp(recordedPage, 0, pageCount - 1) : 0;
    }


    private static List<TabSlot> collectVisibleTabs(List<ItemGroup> categoryTabs, List<ItemGroup> specialTabs,
        int currentPage, int guiX, int guiY)
    {
        List<TabSlot> visible = new ArrayList<>();
        int start = currentPage * CATEGORY_TABS_PER_PAGE;
        int end = Math.min(categoryTabs.size(), start + CATEGORY_TABS_PER_PAGE);

        for (int idx = start; idx < end; idx++)
        {
            int local = idx - start;
            boolean topRow = local < 5;
            int col = local % 5;
            int tx = guiX + col * 27;
            int ty = topRow ? (guiY - 28) : (guiY + 132);

            visible.add(new TabSlot(categoryTabs.get(idx), topRow, col + 1, tx, ty));
        }

        for (ItemGroup group : specialTabs)
        {
            boolean topRow = group.getRow() == ItemGroup.Row.TOP;
            int col = MathUtils.clamp(group.getColumn(), 0, 6);
            int tx = guiX + 195 - 27 * (7 - col) + 1;
            int ty = topRow ? (guiY - 28) : (guiY + 132);

            visible.add(new TabSlot(group, topRow, Math.min(7, col + 1), tx, ty));
        }

        return visible;
    }


    private static void renderPageButtons(DrawContext drawContext, int currentPage, int pageCount,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY)
    {
        if (pageCount <= 1)
        {
            return;
        }

        int y = guiY + 4;

        renderPageButton(drawContext, guiX + 171, y, false, currentPage > 0, cursorScreenX, cursorScreenY);
        renderPageButton(drawContext, guiX + 181, y, true, currentPage + 1 < pageCount, cursorScreenX, cursorScreenY);
    }


    private static void renderPageButton(DrawContext drawContext, int x, int y, boolean next,
        boolean enabled, float cursorScreenX, float cursorScreenY)
    {
        boolean hovered = enabled && cursorScreenX >= x && cursorScreenX < x + 10 && cursorScreenY >= y && cursorScreenY < y + 12;
        int u = (hovered ? 20 : 0) + (next ? 10 : 0);
        int v = enabled ? 0 : 12;

        drawContext.drawTexture(FABRIC_BUTTONS_TEX, x, y, (float) u, (float) v, 10, 12, 256, 256);
    }


    private static void renderSurvivalTab(DrawContext drawContext, MinecraftClient mc, Replay replay,
        ReplayKeyframes keyframes, float exactTick, int guiX, int guiY, float cursorScreenX, float cursorScreenY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        GuiEntityPreviewRenderer.renderPlayerPreview(drawContext, mc, replay, exactTick, guiX + 73, guiY + 6, guiX + 105, guiY + 49, 20, cursorScreenX, cursorScreenY);

        ItemStack head = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, 0) : ItemStack.EMPTY;
        ItemStack chest = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, 1) : ItemStack.EMPTY;
        ItemStack legs = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, 2) : ItemStack.EMPTY;
        ItemStack feet = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, 3) : ItemStack.EMPTY;
        ItemStack offhand = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, 4) : ItemStack.EMPTY;

        ContainerScreenRenderer.renderEquipmentSlot(drawContext, mc, head, 0, guiX + 54, guiY + 6, "armor_0", dragState, dragPreviewStack);
        ContainerScreenRenderer.renderEquipmentSlot(drawContext, mc, chest, 1, guiX + 54, guiY + 33, "armor_1", dragState, dragPreviewStack);
        ContainerScreenRenderer.renderEquipmentSlot(drawContext, mc, legs, 2, guiX + 108, guiY + 6, "armor_2", dragState, dragPreviewStack);
        ContainerScreenRenderer.renderEquipmentSlot(drawContext, mc, feet, 3, guiX + 108, guiY + 33, "armor_3", dragState, dragPreviewStack);
        ContainerScreenRenderer.renderEquipmentSlot(drawContext, mc, offhand, 4, guiX + 35, guiY + 20, "offhand", dragState, dragPreviewStack);

        GuiSlotSchema survivalSchema = GuiSlotSchema.get(GuiSlotSchema.GUI_CREATIVE_INVENTORY);

        GuiPlayerInventoryRenderer.render(drawContext, mc, keyframes, exactTick, survivalSchema, guiX, guiY, dragState, dragPreviewStack);
    }


    private static void renderHotbarOnly(DrawContext drawContext, MinecraftClient mc, ReplayKeyframes keyframes,
        float exactTick, GuiSlotSchema schema, int guiX, int guiY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        if (keyframes == null)
        {
            return;
        }

        int invX = guiX + schema.playerInvX();
        int hotbarY = guiY + schema.hotbarY();

        for (int col = 0; col < ReplayKeyframes.HOTBAR_SIZE; col++)
        {
            ItemStack stack = keyframes.hotbar.get(col).isEmpty() ? ItemStack.EMPTY : keyframes.hotbar.get(col).interpolate(exactTick, ItemStack.EMPTY);

            GuiPlayerInventoryRenderer.renderSlotWithDrag(drawContext, mc, stack, invX + col * 18, hotbarY, "hotbar_" + col, dragState, dragPreviewStack);
        }
    }


    private static void renderTabs(DrawContext drawContext, MinecraftClient mc, List<TabSlot> visibleTabs,
        ItemGroup active, boolean selectedPass)
    {
        for (TabSlot slot : visibleTabs)
        {
            boolean selected = slot.group() == active;

            if (selected != selectedPass)
            {
                continue;
            }

            String prefix = (slot.topRow() ? "container/creative_inventory/tab_top_" : "container/creative_inventory/tab_bottom_")
                + (selected ? "selected_" : "unselected_") + slot.spriteNum();

            drawContext.drawGuiTexture(Identifier.ofVanilla(prefix), slot.tx(), slot.ty(), 26, 32);
            drawContext.getMatrices().push();
            drawContext.getMatrices().translate(0F, 0F, 100F);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, slot.group().getIcon(), slot.tx() + 5, slot.ty() + (slot.topRow() ? 9 : 7));
            drawContext.getMatrices().pop();
        }
    }


    private static ItemStack resolveCatalogItem(List<ItemStack> catalog, int index)
    {
        if (index < 0 || index >= catalog.size())
        {
            return ItemStack.EMPTY;
        }

        return catalog.get(index);
    }


    private CreativeScreenRenderer()
    {}


    private record TabSlot(ItemGroup group, boolean topRow, int spriteNum, int tx, int ty)
    {}
}
