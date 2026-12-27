package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import net.minecraft.util.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client rendering descriptor for all 29 POV GUI types (28 vanilla textures plus
 * {@code crafter} falling back to the {@code inventory} texture).
 */
public final class GuiTypeEntry
{
    public static final Identifier INVENTORY_TEXTURE = Identifier.ofVanilla("textures/gui/container/inventory.png");
    public static final Identifier GENERIC_54_TEXTURE = Identifier.ofVanilla("textures/gui/container/generic_54.png");
    public static final Identifier DISPENSER_TEXTURE = Identifier.ofVanilla("textures/gui/container/dispenser.png");
    public static final Identifier HORSE_TEXTURE = Identifier.ofVanilla("textures/gui/container/horse.png");
    public static final Identifier CREATIVE_ITEMS_TEXTURE = Identifier.ofVanilla("textures/gui/container/creative_inventory/tab_items.png");
    public static final Identifier CREATIVE_SEARCH_TEXTURE = Identifier.ofVanilla("textures/gui/container/creative_inventory/tab_item_search.png");
    public static final Identifier CREATIVE_INVENTORY_TEXTURE = Identifier.ofVanilla("textures/gui/container/creative_inventory/tab_inventory.png");

    private static final Map<String, GuiTypeEntry> ENTRIES = new LinkedHashMap<>();

    static
    {
        registerAll();
    }

    private final GuiSlotSchema schema;
    private final Identifier texture;
    private final int titleX;
    private final int titleY;
    private final int playerInvTitleY;
    private final boolean drawTitle;
    private final boolean drawInvTitle;


    private static void registerAll()
    {
        reg(GuiSlotSchema.GUI_INVENTORY, INVENTORY_TEXTURE, 97, 8, -1, false, false);
        reg(GuiSlotSchema.GUI_CREATIVE_INVENTORY, CREATIVE_ITEMS_TEXTURE, 8, 6, -1, false, false);
        reg(GuiSlotSchema.GUI_CRAFTING_TABLE, Identifier.ofVanilla("textures/gui/container/crafting_table.png"), 29, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_ANVIL, Identifier.ofVanilla("textures/gui/container/anvil.png"), 60, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_SMITHING_TABLE, Identifier.ofVanilla("textures/gui/container/smithing.png"), 44, 15, 72, true, true);
        reg(GuiSlotSchema.GUI_GRINDSTONE, Identifier.ofVanilla("textures/gui/container/grindstone.png"), 8, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_STONECUTTER, Identifier.ofVanilla("textures/gui/container/stonecutter.png"), 8, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_CARTOGRAPHY_TABLE, Identifier.ofVanilla("textures/gui/container/cartography_table.png"), 8, 4, 72, true, true);
        reg(GuiSlotSchema.GUI_LOOM, Identifier.ofVanilla("textures/gui/container/loom.png"), 8, 4, 72, true, true);
        reg(GuiSlotSchema.GUI_FURNACE, Identifier.ofVanilla("textures/gui/container/furnace.png"), 0, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_BLAST_FURNACE, Identifier.ofVanilla("textures/gui/container/blast_furnace.png"), 0, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_SMOKER, Identifier.ofVanilla("textures/gui/container/smoker.png"), 0, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_BREWING_STAND, Identifier.ofVanilla("textures/gui/container/brewing_stand.png"), 0, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_CHEST, GENERIC_54_TEXTURE, 8, 6, 74, true, true);
        reg(GuiSlotSchema.GUI_BARREL, GENERIC_54_TEXTURE, 8, 6, 74, true, true);
        reg(GuiSlotSchema.GUI_ENDER_CHEST, GENERIC_54_TEXTURE, 8, 6, 74, true, true);
        reg(GuiSlotSchema.GUI_SHULKER_BOX, Identifier.ofVanilla("textures/gui/container/shulker_box.png"), 8, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_LARGE_CHEST, GENERIC_54_TEXTURE, 8, 6, 128, true, true);
        reg(GuiSlotSchema.GUI_HOPPER, Identifier.ofVanilla("textures/gui/container/hopper.png"), 8, 6, 39, true, true);
        reg(GuiSlotSchema.GUI_DISPENSER, DISPENSER_TEXTURE, 0, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_DROPPER, DISPENSER_TEXTURE, 0, 6, 72, true, true);

        /* Crafter falls back to the inventory texture per contract */
        reg(GuiSlotSchema.GUI_CRAFTER, INVENTORY_TEXTURE, 29, 6, 72, true, true);

        reg(GuiSlotSchema.GUI_ENCHANTING_TABLE, Identifier.ofVanilla("textures/gui/container/enchanting_table.png"), 12, 5, 72, true, true);
        reg(GuiSlotSchema.GUI_VILLAGER, Identifier.ofVanilla("textures/gui/container/villager.png"), 108, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_HORSE, HORSE_TEXTURE, 8, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_DONKEY, HORSE_TEXTURE, 8, 6, 72, true, true);
        reg(GuiSlotSchema.GUI_BEACON, Identifier.ofVanilla("textures/gui/container/beacon.png"), 0, 0, -1, false, false);
        reg(GuiSlotSchema.GUI_BOOK, Identifier.ofVanilla("textures/gui/book.png"), 0, 0, -1, false, false);
        reg(GuiSlotSchema.GUI_SIGN, Identifier.ofVanilla("textures/block/oak_planks.png"), 0, 0, -1, false, false);
        reg(GuiSlotSchema.GUI_GAMEMODE_SWITCHER, Identifier.ofVanilla("textures/gui/container/gamemode_switcher.png"), 0, 0, -1, false, false);
    }


    private static void reg(
        String guiId,
        Identifier texture,
        int titleX,
        int titleY,
        int playerInvTitleY,
        boolean drawTitle,
        boolean drawInvTitle
    )
    {
        ENTRIES.put(guiId, new GuiTypeEntry(GuiSlotSchema.getOrDefault(guiId), texture, titleX, titleY, playerInvTitleY, drawTitle, drawInvTitle));
    }


    /**
     * Returns the entry for {@code guiId}, falling back to {@code inventory}.
     */
    public static GuiTypeEntry get(String guiId)
    {
        GuiTypeEntry entry = guiId == null ? null : ENTRIES.get(guiId);

        return entry != null ? entry : ENTRIES.get(GuiSlotSchema.GUI_INVENTORY);
    }


    /**
     * Returns all 29 GUI type entries in canonical order.
     */
    public static Map<String, GuiTypeEntry> all()
    {
        return ENTRIES;
    }


    private GuiTypeEntry(
        GuiSlotSchema schema,
        Identifier texture,
        int titleX,
        int titleY,
        int playerInvTitleY,
        boolean drawTitle,
        boolean drawInvTitle
    )
    {
        this.schema = schema;
        this.texture = texture;
        this.titleX = titleX;
        this.titleY = titleY;
        this.playerInvTitleY = playerInvTitleY;
        this.drawTitle = drawTitle;
        this.drawInvTitle = drawInvTitle;
    }


    public GuiSlotSchema schema()
    {
        return this.schema;
    }


    public Identifier texture()
    {
        return this.texture;
    }


    public int titleX()
    {
        return this.titleX;
    }


    public int titleY()
    {
        return this.titleY;
    }


    public int playerInvTitleY()
    {
        return this.playerInvTitleY;
    }


    public boolean drawTitle()
    {
        return this.drawTitle;
    }


    public boolean drawInvTitle()
    {
        return this.drawInvTitle;
    }
}
