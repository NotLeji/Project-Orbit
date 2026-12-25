package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

/**
 * Renders the replay's 27 main inventory slots ({@code hotbar_inv_0..26}) and 9 hotbar slots
 * ({@code item_slot_0..8}) at the schema's exact player inventory coordinates, including
 * drag-split highlights.
 */
public final class GuiPlayerInventoryRenderer
{
    /**
     * Draws a single {@link ItemStack} and count/durability overlay at {@code (x, y)}.
     */
    public static void drawSlotStack(DrawContext drawContext, MinecraftClient mc, ItemStack stack, int x, int y)
    {
        if (drawContext == null || stack == null || stack.isEmpty())
        {
            return;
        }

        FormUtilsClient.getProvider().setUI(true);

        try
        {
            drawContext.drawItem(stack, x, y);

            if (mc != null && mc.textRenderer != null)
            {
                drawContext.drawItemInSlot(mc.textRenderer, stack, x, y);
            }
        }
        finally
        {
            FormUtilsClient.getProvider().setUI(false);
        }
    }


    /**
     * Renders the 27 main inventory slots and 9 hotbar slots for {@code schema}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, CharacterKeyframes keyframes, float exactTick,
        GuiSlotSchema schema, int guiX, int guiY, GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        if (drawContext == null || keyframes == null || schema == null || !schema.hasPlayerInventory())
        {
            return;
        }

        int invX = guiX + schema.playerInvX();
        int invY = guiY + schema.playerInvY();
        int hotbarY = guiY + schema.hotbarY();

        for (int row = 0; row < 3; row++)
        {
            for (int col = 0; col < 9; col++)
            {
                int idx = row * 9 + col;
                int sx = invX + col * 18;
                int sy = invY + row * 18;
                ItemStack stack = keyframes.hud.inventory.get(idx).isEmpty()
                    ? ItemStack.EMPTY
                    : keyframes.hud.inventory.get(idx).interpolate(exactTick, ItemStack.EMPTY);

                renderSlotWithDrag(drawContext, mc, stack, sx, sy, "inv_" + idx, dragState, dragPreviewStack);
            }
        }

        for (int col = 0; col < CharacterKeyframes.HOTBAR_SIZE; col++)
        {
            int sx = invX + col * 18;
            ItemStack stack = keyframes.hotbar.get(col).isEmpty()
                ? ItemStack.EMPTY
                : keyframes.hotbar.get(col).interpolate(exactTick, ItemStack.EMPTY);

            renderSlotWithDrag(drawContext, mc, stack, sx, hotbarY, "hotbar_" + col, dragState, dragPreviewStack);
        }
    }


    /**
     * Renders one slot stack, applying drag-split highlight and preview count if {@code slotKey} is dragged.
     */
    public static void renderSlotWithDrag(DrawContext drawContext, MinecraftClient mc, ItemStack baseStack, int sx, int sy,
        String slotKey, GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        boolean dragged = dragState != null && dragState.containsSlot(slotKey);

        if (dragged)
        {
            GuiSlotDragPreview.renderSlotHighlight(drawContext, sx, sy);

            if ((baseStack == null || baseStack.isEmpty()) && dragPreviewStack != null && !dragPreviewStack.isEmpty())
            {
                drawSlotStack(drawContext, mc, dragPreviewStack, sx, sy);

                return;
            }
        }

        drawSlotStack(drawContext, mc, baseStack, sx, sy);
    }


    private GuiPlayerInventoryRenderer()
    {}
}
