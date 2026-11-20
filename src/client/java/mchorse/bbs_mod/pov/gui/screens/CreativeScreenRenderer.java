package mchorse.bbs_mod.pov.gui.screens;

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

import java.util.List;
import java.util.Map;

/**
 * Renders the {@code creative_inventory} tabs (Fabric + Forge compatible via {@link CreativeInventoryTabs}),
 * search bar, scrollbar, 9x5 catalog grid, and survival inventory tab.
 */
public final class CreativeScreenRenderer
{
    private static final Identifier SCROLLER_TEX = Identifier.ofVanilla("container/creative_inventory/scroller");
    private static final Identifier SCROLLER_DIS_TEX = Identifier.ofVanilla("container/creative_inventory/scroller_disabled");


    public static void render(DrawContext drawContext, MinecraftClient mc, ReplayKeyframes keyframes,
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
        ItemGroup.Type tabType = activeTab != null ? activeTab.getType() : ItemGroup.Type.CATEGORY;
        boolean isSearch = tabType == ItemGroup.Type.SEARCH;
        boolean isInventoryTab = tabType == ItemGroup.Type.INVENTORY;

        Identifier bgTex = isInventoryTab ? GuiTypeEntry.CREATIVE_INVENTORY_TEXTURE
            : (isSearch ? GuiTypeEntry.CREATIVE_SEARCH_TEXTURE : GuiTypeEntry.CREATIVE_ITEMS_TEXTURE);

        renderTabs(drawContext, mc, tabs, activeTab, guiX, guiY, false);
        drawContext.drawTexture(bgTex, guiX, guiY, 0, 0, 195, 136);
        renderTabs(drawContext, mc, tabs, activeTab, guiX, guiY, true);

        TextRenderer font = mc != null ? mc.textRenderer : null;

        if (isInventoryTab)
        {
            renderSurvivalTab(drawContext, mc, keyframes, exactTick, guiX, guiY, cursorScreenX, cursorScreenY, dragState, dragPreviewStack);

            return;
        }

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
                ItemStack overrideStack = containerSlots.get(slotIdx);
                ItemStack stack = overrideStack != null && !overrideStack.isEmpty()
                    ? overrideStack
                    : resolveCatalogItem(catalog, (startRow + row) * 9 + col);

                GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, stack, guiX + 9 + col * 18, guiY + 18 + row * 18);
            }
        }

        renderHotbarOnly(drawContext, mc, keyframes, exactTick, schema, guiX, guiY, dragState, dragPreviewStack);
    }


    private static void renderSurvivalTab(DrawContext drawContext, MinecraftClient mc, ReplayKeyframes keyframes,
        float exactTick, int guiX, int guiY, float cursorScreenX, float cursorScreenY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        GuiEntityPreviewRenderer.renderPlayerPreview(drawContext, mc, guiX + 73, guiY + 6, guiX + 105, guiY + 49, 20, cursorScreenX, cursorScreenY);

        if (keyframes != null)
        {
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, keyframes.armorHead.interpolate(exactTick, ItemStack.EMPTY), guiX + 54, guiY + 6);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, keyframes.armorChest.interpolate(exactTick, ItemStack.EMPTY), guiX + 54, guiY + 33);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, keyframes.armorLegs.interpolate(exactTick, ItemStack.EMPTY), guiX + 108, guiY + 6);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, keyframes.armorFeet.interpolate(exactTick, ItemStack.EMPTY), guiX + 108, guiY + 33);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, keyframes.offHand.interpolate(exactTick, ItemStack.EMPTY), guiX + 35, guiY + 20);
        }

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


    private static void renderTabs(DrawContext drawContext, MinecraftClient mc, List<ItemGroup> tabs, ItemGroup active,
        int guiX, int guiY, boolean selectedPass)
    {
        int count = Math.min(14, tabs.size());

        for (int i = 0; i < count; i++)
        {
            ItemGroup group = tabs.get(i);
            boolean selected = group == active;

            if (selected != selectedPass)
            {
                continue;
            }

            boolean topRow = i < 7;
            int col = i % 7;
            int tx = guiX + (col == 6 ? 169 : col * 27);
            int ty = topRow ? (guiY - (selected ? 28 : 28)) : (guiY + 136 - (selected ? 0 : 4));
            int spriteNum = Math.min(7, col + 1);
            String prefix = (topRow ? "container/creative_inventory/tab_top_" : "container/creative_inventory/tab_bottom_")
                + (selected ? "selected_" : "unselected_") + spriteNum;

            drawContext.drawGuiTexture(Identifier.ofVanilla(prefix), tx, ty, 26, 32);
            GuiPlayerInventoryRenderer.drawSlotStack(drawContext, mc, group.getIcon(), tx + 5, ty + (topRow ? 8 : 6));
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
}
