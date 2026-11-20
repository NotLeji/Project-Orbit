package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Parses and renders vanilla-style drag-split slot previews encoded in {@code gui_drag_slots}
 * as {@code "button|originalCount|itemId|key1,key2,..."}.
 */
public final class GuiSlotDragPreview
{
    public static final int BUTTON_LEFT = 0;
    public static final int BUTTON_RIGHT = 1;
    public static final int BUTTON_MIDDLE = 2;


    /**
     * Parses {@code raw} drag state into a {@link DragState}, or {@code null} if empty/invalid.
     */
    public static DragState parse(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return null;
        }

        String[] parts = raw.split("\\|", -1);

        if (parts.length < 4 || parts[3].isEmpty())
        {
            return null;
        }

        int button = parseIntSafe(parts[0], 0);
        int originalCount = Math.max(1, parseIntSafe(parts[1], 1));
        String itemId = parts[2];
        Set<String> keys = new LinkedHashSet<>();

        for (String token : parts[3].split(","))
        {
            String trimmed = token.trim();

            if (!trimmed.isEmpty())
            {
                keys.add(trimmed);
            }
        }

        if (keys.isEmpty())
        {
            return null;
        }

        return new DragState(button, originalCount, itemId, Collections.unmodifiableSet(keys));
    }


    /**
     * Computes the per-slot item count distributed across {@code slotCount} slots for {@code button}.
     */
    public static int computePerSlotCount(int button, int originalCount, int slotCount, int maxCount)
    {
        if (slotCount <= 0)
        {
            return 0;
        }

        if (button == BUTTON_RIGHT)
        {
            return 1;
        }

        if (button == BUTTON_MIDDLE)
        {
            return Math.max(1, maxCount);
        }

        return Math.max(1, originalCount / slotCount);
    }


    /**
     * Draws the translucent drag highlight box over a slot at {@code (slotX, slotY)}.
     */
    public static void renderSlotHighlight(DrawContext drawContext, int slotX, int slotY)
    {
        drawContext.fill(slotX, slotY, slotX + 16, slotY + 16, 0x80FFFFFF);
    }


    /**
     * Builds the preview {@link ItemStack} for a dragged slot, or {@link ItemStack#EMPTY} if unresolvable.
     */
    public static ItemStack createPreviewStack(DragState state)
    {
        if (state == null || state.itemId().isEmpty())
        {
            return ItemStack.EMPTY;
        }

        Identifier id = Identifier.tryParse(state.itemId());

        if (id == null)
        {
            return ItemStack.EMPTY;
        }

        Optional<Item> item = Registries.ITEM.getOrEmpty(id);

        if (item.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        Item resolved = item.get();
        int perSlot = computePerSlotCount(state.button(), state.originalCount(), state.slotKeys().size(), resolved.getMaxCount());

        return new ItemStack(resolved, MathUtils.clamp(perSlot, 1, resolved.getMaxCount()));
    }


    private static int parseIntSafe(String raw, int fallback)
    {
        try
        {
            return Integer.parseInt(raw.trim());
        }
        catch (NumberFormatException e)
        {
            return fallback;
        }
    }


    private GuiSlotDragPreview()
    {}


    /**
     * Parsed drag-split state from {@code gui_drag_slots}.
     */
    public record DragState(int button, int originalCount, String itemId, Set<String> slotKeys)
    {
        public boolean containsSlot(String key)
        {
            return key != null && this.slotKeys.contains(key);
        }
    }
}
