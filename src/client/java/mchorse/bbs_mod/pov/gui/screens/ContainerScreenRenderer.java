package mchorse.bbs_mod.pov.gui.screens;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.GuiEntityPreviewRenderer;
import mchorse.bbs_mod.pov.gui.GuiPlayerInventoryRenderer;
import mchorse.bbs_mod.pov.gui.GuiSlotDragPreview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Map;

/**
 * Renders container slots, crafting grids, empty armor/offhand silhouettes, grindstone error,
 * and inventory 3D player preview across standard container GUIs.
 */
public final class ContainerScreenRenderer
{
    private static final Identifier[] EMPTY_ARMOR_SPRITES = {
        Identifier.ofVanilla("textures/item/empty_armor_slot_helmet.png"),
        Identifier.ofVanilla("textures/item/empty_armor_slot_chestplate.png"),
        Identifier.ofVanilla("textures/item/empty_armor_slot_leggings.png"),
        Identifier.ofVanilla("textures/item/empty_armor_slot_boots.png")
    };
    private static final Identifier EMPTY_OFFHAND_SPRITE = Identifier.ofVanilla("textures/item/empty_armor_slot_shield.png");
    private static final Identifier GRINDSTONE_ERROR_TEX = Identifier.ofVanilla("container/grindstone/error");
    private static final Identifier SLOT_BOX_TEX = Identifier.ofVanilla("container/slot");


    /**
     * Renders container slots, crafting slots, and screen-specific container details for {@code schema}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, CharacterKeyframes keyframes,
        GuiPovActionClip clip, float relTick, float exactTick, GuiSlotSchema schema,
        Map<Integer, ItemStack> containerSlots, Map<Integer, ItemStack> craftingSlots,
        int guiX, int guiY, float cursorScreenX, float cursorScreenY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        String guiId = schema.guiId();

        if (GuiSlotSchema.GUI_CRAFTER.equals(guiId))
        {
            drawCrafterBackdropSlots(drawContext, schema, guiX, guiY);
        }

        if (GuiSlotSchema.GUI_INVENTORY.equals(guiId))
        {
            GuiEntityPreviewRenderer.renderPlayerPreview(drawContext, mc, replay, exactTick, guiX + 26, guiY + 8, guiX + 75, guiY + 78, 30, cursorScreenX, cursorScreenY);
            renderInventoryEquipmentSlots(drawContext, mc, keyframes, exactTick, schema, containerSlots, guiX, guiY, dragState, dragPreviewStack);
        }
        else
        {
            renderSlotList(drawContext, mc, schema.containerSlots(), containerSlots, "slot_", guiX, guiY, dragState, dragPreviewStack);
        }

        renderSlotList(drawContext, mc, schema.craftingSlots(), craftingSlots, "craft_", guiX, guiY, dragState, dragPreviewStack);

        if (GuiSlotSchema.GUI_CRAFTER.equals(guiId))
        {
            CrafterBlocksScreenRenderer.renderCrafterExtras(drawContext, clip, relTick, schema, guiX, guiY);
        }
        else if (GuiSlotSchema.GUI_GRINDSTONE.equals(guiId) && clip.resolveScreenBool(GuiSlotChannels.GRINDSTONE_ERROR, relTick, false))
        {
            drawContext.drawGuiTexture(GRINDSTONE_ERROR_TEX, guiX + 92, guiY + 31, 28, 21);
        }
    }


    /**
     * Renders one equipment slot with its empty vanilla silhouette texture when {@code stack} is empty.
     */
    public static void renderEquipmentSlot(DrawContext drawContext, MinecraftClient mc, ItemStack stack,
        int slotIndex, int sx, int sy, String dragKey, GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        if (stack == null || stack.isEmpty())
        {
            Identifier emptyTex = slotIndex < 4 ? EMPTY_ARMOR_SPRITES[slotIndex] : EMPTY_OFFHAND_SPRITE;

            drawContext.drawTexture(emptyTex, sx, sy, 0F, 0F, 16, 16, 16, 16);
        }

        GuiPlayerInventoryRenderer.renderSlotWithDrag(drawContext, mc, stack, sx, sy, dragKey, dragState, dragPreviewStack);
    }


    /**
     * Resolves an equipment slot stack from {@code keyframes} at {@code exactTick}.
     */
    public static ItemStack resolveReplayEquipment(CharacterKeyframes keyframes, float exactTick, int slotIndex)
    {
        return switch (slotIndex)
        {
            case 0 -> keyframes.armorHead.isEmpty() ? ItemStack.EMPTY : keyframes.armorHead.interpolate(exactTick, ItemStack.EMPTY);
            case 1 -> keyframes.armorChest.isEmpty() ? ItemStack.EMPTY : keyframes.armorChest.interpolate(exactTick, ItemStack.EMPTY);
            case 2 -> keyframes.armorLegs.isEmpty() ? ItemStack.EMPTY : keyframes.armorLegs.interpolate(exactTick, ItemStack.EMPTY);
            case 3 -> keyframes.armorFeet.isEmpty() ? ItemStack.EMPTY : keyframes.armorFeet.interpolate(exactTick, ItemStack.EMPTY);
            case 4 -> keyframes.offHand.isEmpty() ? ItemStack.EMPTY : keyframes.offHand.interpolate(exactTick, ItemStack.EMPTY);
            default -> ItemStack.EMPTY;
        };
    }


    private static void drawCrafterBackdropSlots(DrawContext drawContext, GuiSlotSchema schema, int guiX, int guiY)
    {
        /* Crafter falls back to inventory texture, so draw clean slot boxes for its 3x3 + output */
        drawContext.fill(guiX + 24, guiY + 15, guiX + 160, guiY + 75, 0xFFC6C6C6);

        for (GuiSlotSchema.SlotDef def : schema.craftingSlots())
        {
            drawContext.drawGuiTexture(SLOT_BOX_TEX, guiX + def.x() - 1, guiY + def.y() - 1, 18, 18);
        }
    }


    private static void renderInventoryEquipmentSlots(DrawContext drawContext, MinecraftClient mc,
        CharacterKeyframes keyframes, float exactTick, GuiSlotSchema schema,
        Map<Integer, ItemStack> containerSlots, int guiX, int guiY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        List<GuiSlotSchema.SlotDef> defs = schema.containerSlots();

        for (int i = 0; i < defs.size(); i++)
        {
            GuiSlotSchema.SlotDef def = defs.get(i);
            ItemStack stack = containerSlots.get(def.index());

            if ((stack == null || stack.isEmpty()) && keyframes != null)
            {
                stack = resolveReplayEquipment(keyframes, exactTick, i);
            }

            renderEquipmentSlot(drawContext, mc, stack, i, guiX + def.x(), guiY + def.y(), "slot_" + def.index(), dragState, dragPreviewStack);
        }
    }


    private static void renderSlotList(DrawContext drawContext, MinecraftClient mc, List<GuiSlotSchema.SlotDef> defs,
        Map<Integer, ItemStack> items, String keyPrefix, int guiX, int guiY,
        GuiSlotDragPreview.DragState dragState, ItemStack dragPreviewStack)
    {
        for (GuiSlotSchema.SlotDef def : defs)
        {
            ItemStack stack = items.get(def.index());
            int sx = guiX + def.x();
            int sy = guiY + def.y();

            GuiPlayerInventoryRenderer.renderSlotWithDrag(drawContext, mc, stack, sx, sy, keyPrefix + def.index(), dragState, dragPreviewStack);
        }
    }


    private ContainerScreenRenderer()
    {}
}
