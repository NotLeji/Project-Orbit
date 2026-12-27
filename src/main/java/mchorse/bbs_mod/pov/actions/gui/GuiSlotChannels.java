package mchorse.bbs_mod.pov.actions.gui;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages dynamically allocated, namespaced per-{@code guiId} keyframe channels
 * (such as {@code chest.gui_slots}, {@code furnace.burn_progress}, and
 * {@code crafting_table.crafting_grid}) so multiple GUI types stay completely isolated.
 */
public class GuiSlotChannels extends ValueGroup
{
    public static final String GUI_SLOTS = "gui_slots";
    public static final String CRAFTING_GRID = "crafting_grid";

    public static final String RECIPE_BOOK_OPEN = "recipe_book_open";
    public static final String RECIPE_BOOK_FILTER = "recipe_book_filter";
    public static final String RECIPE_BOOK_TAB = "recipe_book_tab";
    public static final String RECIPE_BOOK_PAGE = "recipe_book_page";
    public static final String RECIPE_BOOK_SEARCH = "recipe_book_search";
    public static final String RECIPE_BOOK_GHOST = "recipe_book_ghost";

    public static final String ANVIL_NAME = "anvil_name";
    public static final String ANVIL_COST = "anvil_cost";
    public static final String ANVIL_TOO_EXPENSIVE = "anvil_too_expensive";

    public static final String BEACON_LEVELS = "beacon_levels";
    public static final String BEACON_PRIMARY = "beacon_primary";
    public static final String BEACON_SECONDARY = "beacon_secondary";
    public static final String BEACON_CONFIRM_ACTIVE = "beacon_confirm_active";

    public static final String BOOK_WRITABLE = "book_writable";
    public static final String BOOK_SIGNING = "book_signing";
    public static final String BOOK_PAGE = "book_page";
    public static final String BOOK_PAGES = "book_pages";
    public static final String BOOK_TITLE = "book_title";
    public static final String BOOK_AUTHOR = "book_author";

    public static final String SIGN_LINES = "sign_lines";
    public static final String SIGN_ROW = "sign_row";
    public static final String SIGN_WOOD = "sign_wood";
    public static final String SIGN_HANGING = "sign_hanging";

    public static final String BREW_PROGRESS = "brew_progress";
    public static final String BREW_FUEL = "brew_fuel";

    public static final String CARTOGRAPHY_MODE = "cartography_mode";

    public static final String CRAFTER_DISABLED_SLOTS = "crafter_disabled_slots";
    public static final String CRAFTER_POWERED = "crafter_powered";

    public static final String CREATIVE_TAB = "creative_tab";
    public static final String CREATIVE_TAB_ID = "creative_tab_id";
    public static final String CREATIVE_PAGE = "creative_page";
    public static final String CREATIVE_SEARCH = "creative_search";
    public static final String CREATIVE_SCROLL = "creative_scroll";

    public static final String ENCHANT_SEED = "enchant_seed";
    public static final String ENCHANT_OFFER_0_LEVEL = "enchant_offer_0_level";
    public static final String ENCHANT_OFFER_1_LEVEL = "enchant_offer_1_level";
    public static final String ENCHANT_OFFER_2_LEVEL = "enchant_offer_2_level";
    public static final String ENCHANT_OFFER_0_HINT = "enchant_offer_0_hint";
    public static final String ENCHANT_OFFER_1_HINT = "enchant_offer_1_hint";
    public static final String ENCHANT_OFFER_2_HINT = "enchant_offer_2_hint";
    public static final String ENCHANT_OFFER_0_COST = "enchant_offer_0_cost";
    public static final String ENCHANT_OFFER_1_COST = "enchant_offer_1_cost";
    public static final String ENCHANT_OFFER_2_COST = "enchant_offer_2_cost";
    public static final String ENCHANT_HOVERED = "enchant_hovered";

    public static final String BURN_PROGRESS = "burn_progress";
    public static final String COOK_PROGRESS = "cook_progress";

    public static final String GAMEMODE_SELECTED = "gamemode_selected";
    public static final String GAMEMODE_PREVIOUS = "gamemode_previous";

    public static final String GRINDSTONE_ERROR = "grindstone_error";

    public static final String MOUNT_HAS_CHEST = "mount_has_chest";
    public static final String MOUNT_VARIANT = "mount_variant";
    public static final String MOUNT_TYPE = "mount_type";

    public static final String LOOM_PATTERN_INDEX = "loom_pattern_index";
    public static final String LOOM_SCROLL = "loom_scroll";
    public static final String LOOM_ERROR = "loom_error";

    public static final String SMITHING_ERROR = "smithing_error";

    public static final String STONECUTTER_SELECTED = "stonecutter_selected";
    public static final String STONECUTTER_SCROLL = "stonecutter_scroll";
    public static final String STONECUTTER_RECIPES = "stonecutter_recipes";

    public static final String VILLAGER_LEVEL = "villager_level";
    public static final String VILLAGER_XP = "villager_xp";
    public static final String VILLAGER_MAX_XP = "villager_max_xp";
    public static final String VILLAGER_SELECTED = "villager_selected";
    public static final String VILLAGER_SCROLL = "villager_scroll";
    public static final String VILLAGER_TRADES = "villager_trades";

    private static final Map<String, IKeyframeFactory<?>> CHANNEL_FACTORIES = new HashMap<>();

    static
    {
        registerChannelFactories();
    }


    private static void registerChannelFactories()
    {
        CHANNEL_FACTORIES.put(GUI_SLOTS, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(CRAFTING_GRID, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_OPEN, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_FILTER, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_TAB, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_PAGE, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_SEARCH, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(RECIPE_BOOK_GHOST, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(ANVIL_NAME, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(ANVIL_COST, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ANVIL_TOO_EXPENSIVE, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(BEACON_LEVELS, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(BEACON_PRIMARY, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(BEACON_SECONDARY, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(BEACON_CONFIRM_ACTIVE, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(BOOK_WRITABLE, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(BOOK_SIGNING, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(BOOK_PAGE, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(BOOK_PAGES, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(BOOK_TITLE, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(BOOK_AUTHOR, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(SIGN_LINES, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(SIGN_ROW, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(SIGN_WOOD, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(SIGN_HANGING, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(BREW_PROGRESS, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(BREW_FUEL, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(CARTOGRAPHY_MODE, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(CRAFTER_DISABLED_SLOTS, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(CRAFTER_POWERED, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(CREATIVE_TAB, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(CREATIVE_TAB_ID, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(CREATIVE_PAGE, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(CREATIVE_SEARCH, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(CREATIVE_SCROLL, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(ENCHANT_SEED, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_0_LEVEL, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_1_LEVEL, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_2_LEVEL, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_0_HINT, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_1_HINT, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_2_HINT, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_0_COST, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_1_COST, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_OFFER_2_COST, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(ENCHANT_HOVERED, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(BURN_PROGRESS, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(COOK_PROGRESS, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(GAMEMODE_SELECTED, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(GAMEMODE_PREVIOUS, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(GRINDSTONE_ERROR, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(MOUNT_HAS_CHEST, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(MOUNT_VARIANT, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(MOUNT_TYPE, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(LOOM_PATTERN_INDEX, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(LOOM_SCROLL, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(LOOM_ERROR, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(SMITHING_ERROR, KeyframeFactories.BOOLEAN);
        CHANNEL_FACTORIES.put(STONECUTTER_SELECTED, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(STONECUTTER_SCROLL, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(STONECUTTER_RECIPES, KeyframeFactories.STRING);
        CHANNEL_FACTORIES.put(VILLAGER_LEVEL, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(VILLAGER_XP, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(VILLAGER_MAX_XP, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(VILLAGER_SELECTED, KeyframeFactories.INTEGER);
        CHANNEL_FACTORIES.put(VILLAGER_SCROLL, KeyframeFactories.FLOAT);
        CHANNEL_FACTORIES.put(VILLAGER_TRADES, KeyframeFactories.STRING);
    }


    /**
     * Builds a namespaced channel id of the form {@code "<guiId>.<channelName>"}.
     */
    public static String namespace(String guiId, String channelName)
    {
        String safeGui = guiId == null || guiId.isEmpty() ? GuiSlotSchema.GUI_INVENTORY : guiId;

        return safeGui + "." + channelName;
    }


    /**
     * Extracts the base channel name from a namespaced id, or returns {@code id} if unprefixed.
     */
    public static String parseChannelName(String namespacedId)
    {
        if (namespacedId == null)
        {
            return "";
        }

        int dot = namespacedId.indexOf('.');

        return dot >= 0 ? namespacedId.substring(dot + 1) : namespacedId;
    }


    /**
     * Extracts the {@code guiId} prefix from a namespaced id, or {@code ""} if unprefixed.
     */
    public static String parseGuiId(String namespacedId)
    {
        if (namespacedId == null)
        {
            return "";
        }

        int dot = namespacedId.indexOf('.');

        return dot >= 0 ? namespacedId.substring(0, dot) : "";
    }


    /**
     * Returns the registered keyframe factory for {@code channelName}, or {@code null}.
     */
    public static IKeyframeFactory<?> getFactory(String channelName)
    {
        return CHANNEL_FACTORIES.get(parseChannelName(channelName));
    }


    /**
     * Serializes a slot index-to-{@link ItemStack} map into a compact string snapshot.
     */
    public static String serializeSlots(Map<Integer, ItemStack> slots)
    {
        MapType map = new MapType();

        if (slots != null)
        {
            for (Map.Entry<Integer, ItemStack> entry : slots.entrySet())
            {
                ItemStack stack = entry.getValue();

                if (stack != null && !stack.isEmpty())
                {
                    map.put(String.valueOf(entry.getKey()), KeyframeFactories.ITEM_STACK.toData(stack));
                }
            }
        }

        return DataToString.toString(map, true);
    }


    /**
     * Deserializes a slot snapshot produced by {@link #serializeSlots(Map)}.
     */
    public static Map<Integer, ItemStack> deserializeSlots(String raw)
    {
        Map<Integer, ItemStack> slots = new LinkedHashMap<>();

        if (raw == null || raw.isEmpty())
        {
            return slots;
        }

        try
        {
            BaseType parsed = DataToString.fromString(raw);

            if (parsed != null && parsed.isMap())
            {
                for (Map.Entry<String, BaseType> entry : parsed.asMap())
                {
                    try
                    {
                        int slotIndex = Integer.parseInt(entry.getKey());
                        ItemStack stack = KeyframeFactories.ITEM_STACK.fromData(entry.getValue());

                        if (stack != null && !stack.isEmpty())
                        {
                            slots.put(slotIndex, stack);
                        }
                    }
                    catch (NumberFormatException ignored)
                    {
                        /* Ignore non-numeric keys */
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
            /* Keep empty map on malformed keyframe string */
        }

        return slots;
    }


    public GuiSlotChannels()
    {
        super("gui_channels");
    }


    @SuppressWarnings("unchecked")
    public <T> KeyframeChannel<T> getOrCreate(String guiId, String channelName, IKeyframeFactory<T> factory)
    {
        String key = namespace(guiId, channelName);
        BaseValue existing = this.get(key);

        if (existing instanceof KeyframeChannel<?> channel)
        {
            return (KeyframeChannel<T>) channel;
        }

        KeyframeChannel<T> created = new KeyframeChannel<>(key, factory);

        this.add(created);

        return created;
    }


    public KeyframeChannel<?> getExisting(String guiId, String channelName)
    {
        BaseValue existing = this.get(namespace(guiId, channelName));

        return existing instanceof KeyframeChannel<?> channel ? channel : null;
    }


    public KeyframeChannel<String> getStringChannel(String guiId, String channelName)
    {
        return this.getOrCreate(guiId, channelName, KeyframeFactories.STRING);
    }


    public KeyframeChannel<Boolean> getBooleanChannel(String guiId, String channelName)
    {
        return this.getOrCreate(guiId, channelName, KeyframeFactories.BOOLEAN);
    }


    public KeyframeChannel<Integer> getIntChannel(String guiId, String channelName)
    {
        return this.getOrCreate(guiId, channelName, KeyframeFactories.INTEGER);
    }


    public KeyframeChannel<Float> getFloatChannel(String guiId, String channelName)
    {
        return this.getOrCreate(guiId, channelName, KeyframeFactories.FLOAT);
    }


    /**
     * Returns all existing namespaced channels belonging to {@code guiId}.
     */
    public List<KeyframeChannel<?>> getChannelsForGui(String guiId)
    {
        List<KeyframeChannel<?>> list = new ArrayList<>();
        String prefix = (guiId == null ? "" : guiId) + ".";

        for (BaseValue value : this.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel && channel.getId().startsWith(prefix))
            {
                list.add(channel);
            }
        }

        return list;
    }


    /**
     * Resolves the slot snapshot map for {@code guiId} and {@code channelName} at {@code relativeTick}.
     */
    public Map<Integer, ItemStack> getSlotsAt(String guiId, String channelName, float relativeTick)
    {
        KeyframeChannel<?> channel = this.getExisting(guiId, channelName);

        if (channel == null || channel.isEmpty())
        {
            return new LinkedHashMap<>();
        }

        Object raw = channel.interpolate(relativeTick);

        return raw instanceof String text ? deserializeSlots(text) : new LinkedHashMap<>();
    }


    /**
     * Updates one slot inside {@code guiId}'s snapshot channel at {@code relativeTick}.
     */
    public void setSlotAt(String guiId, String channelName, float relativeTick, int slotIndex, ItemStack stack)
    {
        Map<Integer, ItemStack> slots = this.getSlotsAt(guiId, channelName, relativeTick);

        if (stack == null || stack.isEmpty())
        {
            slots.remove(slotIndex);
        }
        else
        {
            slots.put(slotIndex, stack.copy());
        }

        this.setSlotsAt(guiId, channelName, relativeTick, slots);
    }


    /**
     * Writes an entire slot snapshot map into {@code guiId}'s channel at {@code relativeTick} as {@code CONST}.
     */
    public void setSlotsAt(String guiId, String channelName, float relativeTick, Map<Integer, ItemStack> slots)
    {
        KeyframeChannel<String> channel = this.getStringChannel(guiId, channelName);

        PovActionClip.constant(channel, relativeTick, serializeSlots(slots));
    }


    /**
     * Trims all dynamically registered namespaced channels to {@code maxRelativeTick}.
     */
    public void trimEnd(float maxRelativeTick)
    {
        for (BaseValue value : this.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel)
            {
                PovActionClip.trimChannelEnd(channel, maxRelativeTick);
            }
        }
    }


    /**
     * Shifts and trims all dynamically registered namespaced channels for clip breakdown.
     */
    public void shiftAndTrimStart(int offset)
    {
        for (BaseValue value : this.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel)
            {
                PovActionClip.shiftAndTrimChannelStart(channel, offset);
            }
        }
    }


    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void copy(BaseValueGroup group)
    {
        if (group instanceof GuiSlotChannels other)
        {
            this.removeAll();

            for (BaseValue value : other.getAll())
            {
                if (value instanceof KeyframeChannel channel)
                {
                    KeyframeChannel copy = new KeyframeChannel(channel.getId(), channel.getFactory());

                    copy.copy(channel);
                    this.add(copy);
                }
            }

            return;
        }

        super.copy(group);
    }


    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void fromData(BaseType data)
    {
        this.removeAll();

        if (data == null || !data.isMap())
        {
            return;
        }

        for (Map.Entry<String, BaseType> entry : data.asMap())
        {
            String key = entry.getKey();
            IKeyframeFactory factory = resolveFactory(key, entry.getValue());

            if (factory != null)
            {
                KeyframeChannel channel = new KeyframeChannel(key, factory);

                channel.setParent(this);
                channel.fromData(entry.getValue());
                this.add(channel);
            }
        }
    }


    private static IKeyframeFactory<?> resolveFactory(String key, BaseType data)
    {
        IKeyframeFactory<?> known = getFactory(key);

        if (known != null)
        {
            return known;
        }

        if (data != null && data.isMap() && data.asMap().has("type"))
        {
            return KeyframeFactories.FACTORIES.get(data.asMap().getString("type"));
        }

        return null;
    }
}
