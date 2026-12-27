package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.gui.screens.ContainerScreenRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.List;
import java.util.Map;

/**
 * Deterministic tick-based dwell tracker and 16x16 slot hit-tester for POV cursor item tooltips.
 */
public final class PovItemTooltipTracker
{
    public static final float DWELL_TICKS = 20F;
    public static final float MAX_FORWARD_STEP = 10F;
    public static final int SLOT_SIZE = 16;

    private static final int SLOT_OFFSET_CRAFT = 1000;
    private static final int SLOT_OFFSET_PLAYER_INV = 2000;
    private static final int SLOT_OFFSET_HOTBAR = 3000;
    private static final int SLOT_OFFSET_CREATIVE = 4000;
    private static final int SLOT_OFFSET_CREATIVE_EQUIP = 5000;

    private static final PovItemTooltipTracker INSTANCE = new PovItemTooltipTracker();

    private HoverKey currentKey;
    private float hoverStartTick = -1F;
    private float lastTick = -1F;


    /**
     * Returns the shared runtime tracker used by {@link GuiActionRenderer}.
     */
    public static PovItemTooltipTracker getInstance()
    {
        return INSTANCE;
    }


    /**
     * Returns whether {@code (cursorX, cursorY)} falls inside the 16x16 slot box at {@code (sx, sy)}.
     */
    public static boolean isInsideSlot(int sx, int sy, float cursorX, float cursorY)
    {
        return cursorX >= sx && cursorX < sx + SLOT_SIZE && cursorY >= sy && cursorY < sy + SLOT_SIZE;
    }


    /**
     * Builds a stable identifier key for {@code stack}, or empty string if empty.
     */
    public static String itemKey(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return "";
        }

        String id = Registries.ITEM.getId(stack.getItem()).toString();
        String name = stack.getName().getString();

        return id + "|" + stack.getCount() + "|" + name;
    }


    /**
     * Hit-tests all visible 16x16 slots for {@code schema} against pre-layout cursor coordinates.
     */
    public static HoveredSlot hitTest(GuiSlotSchema schema, Map<Integer, ItemStack> containerSlots,
        Map<Integer, ItemStack> craftingSlots, CharacterKeyframes keyframes, GuiPovActionClip clip,
        float relTick, float exactTick, int guiX, int guiY, float cursorX, float cursorY)
    {
        if (schema == null)
        {
            return null;
        }

        String guiId = schema.guiId();

        if (GuiSlotSchema.GUI_BOOK.equals(guiId) || GuiSlotSchema.GUI_SIGN.equals(guiId) || GuiSlotSchema.GUI_GAMEMODE_SWITCHER.equals(guiId))
        {
            return null;
        }

        if (GuiSlotSchema.GUI_CREATIVE_INVENTORY.equals(guiId))
        {
            return hitTestCreative(schema, containerSlots, keyframes, clip, relTick, exactTick, guiX, guiY, cursorX, cursorY);
        }

        boolean isInventory = GuiSlotSchema.GUI_INVENTORY.equals(guiId);
        List<GuiSlotSchema.SlotDef> containerDefs = schema.containerSlots();

        for (int i = 0; i < containerDefs.size(); i++)
        {
            GuiSlotSchema.SlotDef def = containerDefs.get(i);
            int sx = guiX + def.x();
            int sy = guiY + def.y();

            if (isInsideSlot(sx, sy, cursorX, cursorY))
            {
                ItemStack stack = containerSlots != null ? containerSlots.get(def.index()) : null;

                if (isInventory && (stack == null || stack.isEmpty()) && keyframes != null)
                {
                    stack = ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, i);
                }

                return new HoveredSlot(def.index(), sx, sy, safeStack(stack));
            }
        }

        HoveredSlot crafting = hitTestSlotDefs(schema.craftingSlots(), craftingSlots, SLOT_OFFSET_CRAFT, guiX, guiY, cursorX, cursorY);

        if (crafting != null)
        {
            return crafting;
        }

        return hitTestPlayerInventory(schema, keyframes, exactTick, guiX, guiY, cursorX, cursorY);
    }


    /**
     * Hit-tests a list of schema {@link GuiSlotSchema.SlotDef} entries at {@code (guiX, guiY)}.
     */
    public static HoveredSlot hitTestSlotDefs(List<GuiSlotSchema.SlotDef> defs, Map<Integer, ItemStack> items,
        int indexOffset, int guiX, int guiY, float cursorX, float cursorY)
    {
        if (defs == null)
        {
            return null;
        }

        for (GuiSlotSchema.SlotDef def : defs)
        {
            int sx = guiX + def.x();
            int sy = guiY + def.y();

            if (isInsideSlot(sx, sy, cursorX, cursorY))
            {
                ItemStack stack = items != null ? items.get(def.index()) : null;

                return new HoveredSlot(indexOffset + def.index(), sx, sy, safeStack(stack));
            }
        }

        return null;
    }


    /**
     * Hit-tests the 27 main inventory slots and 9 hotbar slots for {@code schema}.
     */
    public static HoveredSlot hitTestPlayerInventory(GuiSlotSchema schema, CharacterKeyframes keyframes,
        float exactTick, int guiX, int guiY, float cursorX, float cursorY)
    {
        if (schema == null || !schema.hasPlayerInventory())
        {
            return null;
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

                if (isInsideSlot(sx, sy, cursorX, cursorY))
                {
                    ItemStack stack = keyframes == null || keyframes.hud.inventory.get(idx).isEmpty()
                        ? ItemStack.EMPTY
                        : keyframes.hud.inventory.get(idx).interpolate(exactTick, ItemStack.EMPTY);

                    return new HoveredSlot(SLOT_OFFSET_PLAYER_INV + idx, sx, sy, safeStack(stack));
                }
            }
        }

        return hitTestHotbar(schema, keyframes, exactTick, guiX, guiY, cursorX, cursorY);
    }


    private static HoveredSlot hitTestHotbar(GuiSlotSchema schema, CharacterKeyframes keyframes,
        float exactTick, int guiX, int guiY, float cursorX, float cursorY)
    {
        int invX = guiX + schema.playerInvX();
        int hotbarY = guiY + schema.hotbarY();

        for (int col = 0; col < CharacterKeyframes.HOTBAR_SIZE; col++)
        {
            int sx = invX + col * 18;

            if (isInsideSlot(sx, hotbarY, cursorX, cursorY))
            {
                ItemStack stack = keyframes == null || keyframes.hotbar.get(col).isEmpty()
                    ? ItemStack.EMPTY
                    : keyframes.hotbar.get(col).interpolate(exactTick, ItemStack.EMPTY);

                return new HoveredSlot(SLOT_OFFSET_HOTBAR + col, sx, hotbarY, safeStack(stack));
            }
        }

        return null;
    }


    private static HoveredSlot hitTestCreative(GuiSlotSchema schema, Map<Integer, ItemStack> containerSlots,
        CharacterKeyframes keyframes, GuiPovActionClip clip, float relTick, float exactTick,
        int guiX, int guiY, float cursorX, float cursorY)
    {
        if (clip == null)
        {
            return null;
        }

        List<ItemGroup> tabs = CreativeInventoryTabs.getTabs();
        int tabIdx = clip.resolveScreenInt(GuiSlotChannels.CREATIVE_TAB, relTick, 0);
        String tabId = clip.resolveScreenString(GuiSlotChannels.CREATIVE_TAB_ID, relTick, "");
        ItemGroup activeTab = CreativeInventoryTabs.resolveTab(tabs, tabIdx, tabId);
        ItemGroup.Type tabType = activeTab != null ? activeTab.getType() : ItemGroup.Type.CATEGORY;

        if (tabType == ItemGroup.Type.INVENTORY)
        {
            int[][] equipCoords = {{54, 6}, {54, 33}, {108, 6}, {108, 33}, {35, 20}};

            for (int i = 0; i < equipCoords.length; i++)
            {
                int sx = guiX + equipCoords[i][0];
                int sy = guiY + equipCoords[i][1];

                if (isInsideSlot(sx, sy, cursorX, cursorY))
                {
                    ItemStack stack = keyframes != null ? ContainerScreenRenderer.resolveReplayEquipment(keyframes, exactTick, i) : ItemStack.EMPTY;

                    return new HoveredSlot(SLOT_OFFSET_CREATIVE_EQUIP + i, sx, sy, safeStack(stack));
                }
            }

            return hitTestPlayerInventory(schema, keyframes, exactTick, guiX, guiY, cursorX, cursorY);
        }

        boolean isSearch = tabType == ItemGroup.Type.SEARCH;
        String search = clip.resolveScreenString(GuiSlotChannels.CREATIVE_SEARCH, relTick, "");
        float scroll = MathUtils.clamp(clip.resolveScreenFloat(GuiSlotChannels.CREATIVE_SCROLL, relTick, 0F), 0F, 1F);
        List<ItemStack> catalog = CreativeInventoryTabs.getDisplayStacks(activeTab, isSearch ? search : "");
        int totalRows = Math.max(0, (catalog.size() + 8) / 9 - 5);
        int startRow = Math.round(scroll * totalRows);

        for (int row = 0; row < 5; row++)
        {
            for (int col = 0; col < 9; col++)
            {
                int sx = guiX + 9 + col * 18;
                int sy = guiY + 18 + row * 18;

                if (isInsideSlot(sx, sy, cursorX, cursorY))
                {
                    int slotIdx = row * 9 + col;
                    int catIdx = (startRow + row) * 9 + col;
                    ItemStack catalogStack = catIdx >= 0 && catIdx < catalog.size() ? catalog.get(catIdx) : ItemStack.EMPTY;
                    ItemStack overrideStack = isSearch || !catalog.isEmpty() || containerSlots == null ? ItemStack.EMPTY : containerSlots.get(slotIdx);
                    ItemStack stack = overrideStack != null && !overrideStack.isEmpty() ? overrideStack : catalogStack;

                    return new HoveredSlot(SLOT_OFFSET_CREATIVE + slotIdx, sx, sy, safeStack(stack));
                }
            }
        }

        return hitTestHotbar(schema, keyframes, exactTick, guiX, guiY, cursorX, cursorY);
    }


    private static ItemStack safeStack(ItemStack stack)
    {
        return stack == null ? ItemStack.EMPTY : stack;
    }


    /**
     * Creates a fresh tracker instance with no dwell state.
     */
    public PovItemTooltipTracker()
    {}


    /**
     * Advances hover dwell state at {@code exactTick} and returns {@code true} when the tooltip should show.
     */
    public boolean update(String guiId, int slotIndex, String itemKey, boolean hasHeldCursorItem, float exactTick)
    {
        if (guiId == null || slotIndex < 0 || itemKey == null || itemKey.isEmpty() || hasHeldCursorItem)
        {
            this.reset();

            return false;
        }

        HoverKey key = new HoverKey(guiId, slotIndex, itemKey);

        if (this.currentKey == null || !this.currentKey.equals(key))
        {
            this.currentKey = key;
            this.hoverStartTick = exactTick;
            this.lastTick = exactTick;

            return false;
        }

        if (this.lastTick >= 0F && (exactTick < this.lastTick || exactTick - this.lastTick > MAX_FORWARD_STEP))
        {
            this.hoverStartTick = exactTick;
            this.lastTick = exactTick;

            return false;
        }

        this.lastTick = exactTick;

        return this.getDwellTicks() >= DWELL_TICKS;
    }


    /**
     * Returns accumulated dwell time in ticks for the currently hovered slot, or {@code 0F}.
     */
    public float getDwellTicks()
    {
        if (this.currentKey == null || this.hoverStartTick < 0F || this.lastTick < this.hoverStartTick)
        {
            return 0F;
        }

        return this.lastTick - this.hoverStartTick;
    }


    /**
     * Clears any active hover state.
     */
    public void reset()
    {
        this.currentKey = null;
        this.hoverStartTick = -1F;
        this.lastTick = -1F;
    }


    /**
     * Unique hover identity keyed by GUI schema ID, slot index, and item signature.
     */
    public record HoverKey(String guiId, int slotIndex, String itemKey)
    {}


    /**
     * Result of hit-testing a 16x16 slot at pre-layout GUI coordinates.
     */
    public record HoveredSlot(int slotIndex, int x, int y, ItemStack stack)
    {}
}
