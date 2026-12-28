package mchorse.bbs_mod.pov.actions.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable slot layout schema for all 29 supported POV GUI screens, including exact container
 * slot coordinates, crafting grid definitions, recipe-book support, and player inventory offsets.
 */
public final class GuiSlotSchema
{
    public static final String GUI_INVENTORY = "inventory";
    public static final String GUI_CREATIVE_INVENTORY = "creative_inventory";
    public static final String GUI_CRAFTING_TABLE = "crafting_table";
    public static final String GUI_ANVIL = "anvil";
    public static final String GUI_SMITHING_TABLE = "smithing_table";
    public static final String GUI_GRINDSTONE = "grindstone";
    public static final String GUI_STONECUTTER = "stonecutter";
    public static final String GUI_CARTOGRAPHY_TABLE = "cartography_table";
    public static final String GUI_LOOM = "loom";
    public static final String GUI_FURNACE = "furnace";
    public static final String GUI_BLAST_FURNACE = "blast_furnace";
    public static final String GUI_SMOKER = "smoker";
    public static final String GUI_BREWING_STAND = "brewing_stand";
    public static final String GUI_CHEST = "chest";
    public static final String GUI_BARREL = "barrel";
    public static final String GUI_ENDER_CHEST = "ender_chest";
    public static final String GUI_SHULKER_BOX = "shulker_box";
    public static final String GUI_LARGE_CHEST = "large_chest";
    public static final String GUI_HOPPER = "hopper";
    public static final String GUI_DISPENSER = "dispenser";
    public static final String GUI_DROPPER = "dropper";
    public static final String GUI_CRAFTER = "crafter";
    public static final String GUI_ENCHANTING_TABLE = "enchanting_table";
    public static final String GUI_VILLAGER = "villager";
    public static final String GUI_HORSE = "horse";
    public static final String GUI_DONKEY = "donkey";
    public static final String GUI_BEACON = "beacon";
    public static final String GUI_BOOK = "book";
    public static final String GUI_SIGN = "sign";
    public static final String GUI_GAMEMODE_SWITCHER = "gamemode_switcher";

    private static final Map<String, GuiSlotSchema> SCHEMAS = new LinkedHashMap<>();

    public static final List<String> ALL_GUI_IDS;

    static
    {
        registerDefaults();
        ALL_GUI_IDS = List.copyOf(SCHEMAS.keySet());
    }

    private final String guiId;
    private final String defaultTitle;
    private final int bgWidth;
    private final int bgHeight;
    private final boolean hasPlayerInventory;
    private final int playerInvX;
    private final int playerInvY;
    private final int hotbarY;
    private final int craftingGridSize;
    private final boolean supportsRecipeBook;
    private final List<SlotDef> containerSlots;
    private final List<SlotDef> craftingSlots;


    private static void registerDefaults()
    {
        registerInventorySchema();
        registerCreativeSchema();
        registerCraftingTableSchema();
        registerAnvilSchema();
        registerSmithingSchema();
        registerGrindstoneSchema();
        registerStonecutterSchema();
        registerCartographySchema();
        registerLoomSchema();
        registerFurnaceSchemas();
        registerBrewingSchema();
        registerChestSchemas();
        registerHopperAnd3x3Schemas();
        registerCrafterSchema();
        registerEnchantingSchema();
        registerVillagerSchema();
        registerMountSchemas();
        registerBeaconSchema();
        registerBookAndSwitcherSchemas();
    }


    private static void registerInventorySchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 8, 8, "Helmet", false),
            new SlotDef(1, 8, 26, "Chestplate", false),
            new SlotDef(2, 8, 44, "Leggings", false),
            new SlotDef(3, 8, 62, "Boots", false),
            new SlotDef(4, 77, 62, "Offhand", false)
        );
        List<SlotDef> crafting = buildCraftingGrid(2, 98, 18, 154, 28);

        register(new GuiSlotSchema(GUI_INVENTORY, "Crafting", 176, 166, true, 8, 84, 142, 2, true, slots, crafting));
    }


    private static void registerCreativeSchema()
    {
        List<SlotDef> slots = buildGrid(0, 9, 5, 9, 18, "Creative");

        register(new GuiSlotSchema(GUI_CREATIVE_INVENTORY, "Creative", 195, 136, true, 9, 54, 112, 0, false, slots, List.of()));
    }


    private static void registerCraftingTableSchema()
    {
        List<SlotDef> crafting = buildCraftingGrid(3, 30, 17, 124, 35);

        register(new GuiSlotSchema(GUI_CRAFTING_TABLE, "Crafting", 176, 166, true, 8, 84, 142, 3, true, List.of(), crafting));
    }


    private static void registerAnvilSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 27, 47, "Input 1", false),
            new SlotDef(1, 76, 47, "Input 2", false),
            new SlotDef(2, 134, 47, "Result", true)
        );

        register(new GuiSlotSchema(GUI_ANVIL, "Repair & Name", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerSmithingSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 8, 48, "Template", false),
            new SlotDef(1, 26, 48, "Base", false),
            new SlotDef(2, 44, 48, "Addition", false),
            new SlotDef(3, 98, 48, "Result", true)
        );

        register(new GuiSlotSchema(GUI_SMITHING_TABLE, "Upgrade Gear", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerGrindstoneSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 49, 19, "Input 1", false),
            new SlotDef(1, 49, 40, "Input 2", false),
            new SlotDef(2, 129, 34, "Result", true)
        );

        register(new GuiSlotSchema(GUI_GRINDSTONE, "Repair & Disenchant", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerStonecutterSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 20, 33, "Input", false),
            new SlotDef(1, 143, 33, "Result", true)
        );

        register(new GuiSlotSchema(GUI_STONECUTTER, "Stonecutter", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerCartographySchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 15, 15, "Map", false),
            new SlotDef(1, 15, 52, "Material", false),
            new SlotDef(2, 145, 39, "Result", true)
        );

        register(new GuiSlotSchema(GUI_CARTOGRAPHY_TABLE, "Cartography Table", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerLoomSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 13, 26, "Banner", false),
            new SlotDef(1, 33, 26, "Dye", false),
            new SlotDef(2, 23, 45, "Pattern", false),
            new SlotDef(3, 143, 57, "Result", true)
        );

        register(new GuiSlotSchema(GUI_LOOM, "Loom", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerFurnaceSchemas()
    {
        List<SlotDef> furnaceSlots = List.of(
            new SlotDef(0, 56, 17, "Input", false),
            new SlotDef(1, 56, 53, "Fuel", false),
            new SlotDef(2, 116, 35, "Output", true)
        );

        register(new GuiSlotSchema(GUI_FURNACE, "Furnace", 176, 166, true, 8, 84, 142, 0, true, furnaceSlots, List.of()));
        register(new GuiSlotSchema(GUI_BLAST_FURNACE, "Blast Furnace", 176, 166, true, 8, 84, 142, 0, true, furnaceSlots, List.of()));
        register(new GuiSlotSchema(GUI_SMOKER, "Smoker", 176, 166, true, 8, 84, 142, 0, true, furnaceSlots, List.of()));
    }


    private static void registerBrewingSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 56, 51, "Bottle 1", false),
            new SlotDef(1, 79, 58, "Bottle 2", false),
            new SlotDef(2, 102, 51, "Bottle 3", false),
            new SlotDef(3, 79, 17, "Ingredient", false),
            new SlotDef(4, 17, 17, "Fuel", false)
        );

        register(new GuiSlotSchema(GUI_BREWING_STAND, "Brewing Stand", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerChestSchemas()
    {
        List<SlotDef> singleSlots = buildGrid(0, 9, 3, 8, 18, "Slot");
        List<SlotDef> doubleSlots = buildGrid(0, 9, 6, 8, 18, "Slot");

        register(new GuiSlotSchema(GUI_CHEST, "Chest", 176, 168, true, 8, 85, 143, 0, false, singleSlots, List.of()));
        register(new GuiSlotSchema(GUI_BARREL, "Barrel", 176, 168, true, 8, 85, 143, 0, false, singleSlots, List.of()));
        register(new GuiSlotSchema(GUI_ENDER_CHEST, "Ender Chest", 176, 168, true, 8, 85, 143, 0, false, singleSlots, List.of()));
        register(new GuiSlotSchema(GUI_SHULKER_BOX, "Shulker Box", 176, 166, true, 8, 84, 142, 0, false, singleSlots, List.of()));
        register(new GuiSlotSchema(GUI_LARGE_CHEST, "Large Chest", 176, 222, true, 8, 139, 197, 0, false, doubleSlots, List.of()));
    }


    private static void registerHopperAnd3x3Schemas()
    {
        List<SlotDef> hopperSlots = buildGrid(0, 5, 1, 44, 20, "Hopper");
        List<SlotDef> grid3x3 = buildGrid(0, 3, 3, 62, 17, "Slot");

        register(new GuiSlotSchema(GUI_HOPPER, "Item Hopper", 176, 133, true, 8, 51, 109, 0, false, hopperSlots, List.of()));
        register(new GuiSlotSchema(GUI_DISPENSER, "Dispenser", 176, 166, true, 8, 84, 142, 0, false, grid3x3, List.of()));
        register(new GuiSlotSchema(GUI_DROPPER, "Dropper", 176, 166, true, 8, 84, 142, 0, false, grid3x3, List.of()));
    }


    private static void registerCrafterSchema()
    {
        List<SlotDef> crafting = buildCraftingGrid(3, 26, 17, 134, 35);

        register(new GuiSlotSchema(GUI_CRAFTER, "Crafter", 176, 166, true, 8, 84, 142, 3, false, List.of(), crafting));
    }


    private static void registerEnchantingSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 15, 47, "Item", false),
            new SlotDef(1, 35, 47, "Lapis Lazuli", false)
        );

        register(new GuiSlotSchema(GUI_ENCHANTING_TABLE, "Enchant", 176, 166, true, 8, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerVillagerSchema()
    {
        List<SlotDef> slots = List.of(
            new SlotDef(0, 136, 37, "Buy 1", false),
            new SlotDef(1, 162, 37, "Buy 2", false),
            new SlotDef(2, 220, 37, "Result", true)
        );

        register(new GuiSlotSchema(GUI_VILLAGER, "Villager", 276, 166, true, 108, 84, 142, 0, false, slots, List.of()));
    }


    private static void registerMountSchemas()
    {
        List<SlotDef> horseSlots = List.of(
            new SlotDef(0, 8, 18, "Saddle", false),
            new SlotDef(1, 8, 36, "Armor", false)
        );
        List<SlotDef> donkeySlots = new ArrayList<>();

        donkeySlots.add(new SlotDef(0, 8, 18, "Saddle", false));
        donkeySlots.add(new SlotDef(1, 8, 36, "Armor", false));
        donkeySlots.addAll(buildGrid(2, 5, 3, 80, 18, "Chest"));

        register(new GuiSlotSchema(GUI_HORSE, "Horse", 176, 166, true, 8, 84, 142, 0, false, horseSlots, List.of()));
        register(new GuiSlotSchema(GUI_DONKEY, "Donkey", 176, 166, true, 8, 84, 142, 0, false, donkeySlots, List.of()));
    }


    private static void registerBeaconSchema()
    {
        List<SlotDef> slots = List.of(new SlotDef(0, 136, 110, "Payment", false));

        register(new GuiSlotSchema(GUI_BEACON, "", 230, 219, true, 36, 137, 195, 0, false, slots, List.of()));
    }


    private static void registerBookAndSwitcherSchemas()
    {
        register(new GuiSlotSchema(GUI_BOOK, "", 192, 192, false, 0, 0, 0, 0, false, List.of(), List.of()));
        register(new GuiSlotSchema(GUI_SIGN, "", 176, 166, false, 0, 0, 0, 0, false, List.of(), List.of()));
        register(new GuiSlotSchema(GUI_GAMEMODE_SWITCHER, "", 125, 75, false, 0, 0, 0, 0, false, List.of(), List.of()));
    }


    private static List<SlotDef> buildGrid(int startIndex, int cols, int rows, int startX, int startY, String prefix)
    {
        List<SlotDef> list = new ArrayList<>(cols * rows);
        int index = startIndex;

        for (int r = 0; r < rows; r++)
        {
            for (int c = 0; c < cols; c++)
            {
                list.add(new SlotDef(index, startX + c * 18, startY + r * 18, prefix + " " + (index - startIndex + 1), false));
                index += 1;
            }
        }

        return Collections.unmodifiableList(list);
    }


    private static List<SlotDef> buildCraftingGrid(int size, int startX, int startY, int resultX, int resultY)
    {
        List<SlotDef> list = new ArrayList<>(size * size + 1);
        int index = 0;

        for (int r = 0; r < size; r++)
        {
            for (int c = 0; c < size; c++)
            {
                list.add(new SlotDef(index, startX + c * 18, startY + r * 18, "Craft " + (index + 1), false));
                index += 1;
            }
        }

        list.add(new SlotDef(index, resultX, resultY, "Result", true));

        return Collections.unmodifiableList(list);
    }


    private static void register(GuiSlotSchema schema)
    {
        SCHEMAS.put(schema.guiId, schema);
    }


    /**
     * Returns the schema for {@code guiId}, or {@code null} if unknown.
     */
    public static GuiSlotSchema get(String guiId)
    {
        return guiId == null ? null : SCHEMAS.get(guiId);
    }


    /**
     * Returns the schema for {@code guiId}, falling back to {@link #GUI_INVENTORY}.
     */
    public static GuiSlotSchema getOrDefault(String guiId)
    {
        GuiSlotSchema schema = get(guiId);

        return schema != null ? schema : SCHEMAS.get(GUI_INVENTORY);
    }


    /**
     * Returns all 29 registered schemas in canonical order.
     */
    public static List<GuiSlotSchema> all()
    {
        return List.copyOf(SCHEMAS.values());
    }


    private GuiSlotSchema(
        String guiId,
        String defaultTitle,
        int bgWidth,
        int bgHeight,
        boolean hasPlayerInventory,
        int playerInvX,
        int playerInvY,
        int hotbarY,
        int craftingGridSize,
        boolean supportsRecipeBook,
        List<SlotDef> containerSlots,
        List<SlotDef> craftingSlots
    )
    {
        this.guiId = guiId;
        this.defaultTitle = defaultTitle;
        this.bgWidth = bgWidth;
        this.bgHeight = bgHeight;
        this.hasPlayerInventory = hasPlayerInventory;
        this.playerInvX = playerInvX;
        this.playerInvY = playerInvY;
        this.hotbarY = hotbarY;
        this.craftingGridSize = craftingGridSize;
        this.supportsRecipeBook = supportsRecipeBook;
        this.containerSlots = List.copyOf(containerSlots);
        this.craftingSlots = List.copyOf(craftingSlots);
    }


    public String guiId()
    {
        return this.guiId;
    }


    public String defaultTitle()
    {
        return this.defaultTitle;
    }


    public int bgWidth()
    {
        return this.bgWidth;
    }


    public int bgHeight()
    {
        return this.bgHeight;
    }


    public boolean hasPlayerInventory()
    {
        return this.hasPlayerInventory;
    }


    public int playerInvX()
    {
        return this.playerInvX;
    }


    public int playerInvY()
    {
        return this.playerInvY;
    }


    public int hotbarY()
    {
        return this.hotbarY;
    }


    public int craftingGridSize()
    {
        return this.craftingGridSize;
    }


    public boolean supportsRecipeBook()
    {
        return this.supportsRecipeBook;
    }


    public List<SlotDef> containerSlots()
    {
        return this.containerSlots;
    }


    public List<SlotDef> craftingSlots()
    {
        return this.craftingSlots;
    }


    /**
     * Immutable slot definition relative to the top-left corner of the GUI background texture.
     */
    public record SlotDef(int index, int x, int y, String label, boolean result)
    {}
}
