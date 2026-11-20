package mchorse.bbs_mod.pov.actions;

import net.minecraft.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Curated catalog of 43 Minecraft toast presets for {@link ToastPovActionClip}.
 */
public final class ToastPresets
{
    private static final List<ToastPreset> PRESETS = List.of(
        /* Story (15) */
        new ToastPreset("story/root", "Story", "task", "Minecraft", "The heart and story of the game", "minecraft:grass_block", "movement_keys"),
        new ToastPreset("story/mine_stone", "Story", "task", "Stone Age", "Mine Stone with your new Pickaxe", "minecraft:wooden_pickaxe", "movement_keys"),
        new ToastPreset("story/upgrade_tools", "Story", "task", "Getting an Upgrade", "Construct a better Pickaxe", "minecraft:stone_pickaxe", "movement_keys"),
        new ToastPreset("story/smelt_iron", "Story", "task", "Acquire Hardware", "Smelt an Iron Ingot", "minecraft:iron_ingot", "movement_keys"),
        new ToastPreset("story/obtain_armor", "Story", "task", "Suit Up", "Protect yourself with a piece of Iron Armor", "minecraft:iron_chestplate", "movement_keys"),
        new ToastPreset("story/lava_bucket", "Story", "task", "Hot Stuff", "Fill a Bucket with lava", "minecraft:lava_bucket", "movement_keys"),
        new ToastPreset("story/iron_tools", "Story", "task", "Isn't It Iron Pick", "Upgrade your Pickaxe", "minecraft:iron_pickaxe", "movement_keys"),
        new ToastPreset("story/deflect_arrow", "Story", "task", "Not Today, Thank You", "Deflect a projectile with a Shield", "minecraft:shield", "movement_keys"),
        new ToastPreset("story/form_obsidian", "Story", "task", "Ice Bucket Challenge", "Obtain a block of Obsidian", "minecraft:obsidian", "movement_keys"),
        new ToastPreset("story/mine_diamond", "Story", "task", "Diamonds!", "Acquire diamonds", "minecraft:diamond", "movement_keys"),
        new ToastPreset("story/shiny_gear", "Story", "task", "Cover Me with Diamonds", "Diamond armor saves lives", "minecraft:diamond_chestplate", "movement_keys"),
        new ToastPreset("story/enchant_item", "Story", "task", "Enchanter", "Enchant an item at an Enchanting Table", "minecraft:enchanted_book", "movement_keys"),
        new ToastPreset("story/cure_zombie_villager", "Story", "goal", "Zombie Doctor", "Weaken and then cure a Zombie Villager", "minecraft:golden_apple", "movement_keys"),
        new ToastPreset("story/follow_ender_eye", "Story", "task", "Eye Spy", "Follow an Ender Eye", "minecraft:ender_eye", "movement_keys"),
        new ToastPreset("story/enter_the_end", "Story", "task", "The End?", "Enter the End Portal", "minecraft:end_stone", "movement_keys"),

        /* Nether (11) */
        new ToastPreset("nether/root", "Nether", "task", "Nether", "Bring summer clothes", "minecraft:red_nether_bricks", "movement_keys"),
        new ToastPreset("nether/return_to_sender", "Nether", "challenge", "Return to Sender", "Destroy a Ghast with a fireball", "minecraft:fire_charge", "movement_keys"),
        new ToastPreset("nether/find_bastion", "Nether", "task", "Those Were the Days", "Enter a Bastion Remnant", "minecraft:polished_blackstone_bricks", "movement_keys"),
        new ToastPreset("nether/obtain_ancient_debris", "Nether", "task", "Hidden in the Depths", "Obtain Ancient Debris", "minecraft:ancient_debris", "movement_keys"),
        new ToastPreset("nether/obtain_crying_obsidian", "Nether", "task", "Who is Cutting Onions?", "Obtain Crying Obsidian", "minecraft:crying_obsidian", "movement_keys"),
        new ToastPreset("nether/distract_piglin", "Nether", "task", "Oh Shiny", "Distract Piglins with gold", "minecraft:gold_ingot", "movement_keys"),
        new ToastPreset("nether/find_fortress", "Nether", "task", "A Terrible Fortress", "Break your way into a Nether Fortress", "minecraft:nether_bricks", "movement_keys"),
        new ToastPreset("nether/obtain_blaze_rod", "Nether", "task", "Into Fire", "Relieve a Blaze of its rod", "minecraft:blaze_rod", "movement_keys"),
        new ToastPreset("nether/brew_potion", "Nether", "task", "Local Brewery", "Brew a Potion", "minecraft:potion", "movement_keys"),
        new ToastPreset("nether/summon_wither", "Nether", "task", "Withering Heights", "Summon the Wither", "minecraft:nether_star", "movement_keys"),
        new ToastPreset("nether/create_beacon", "Nether", "task", "Bring Home the Beacon", "Construct and place a Beacon", "minecraft:beacon", "movement_keys"),

        /* End (5) */
        new ToastPreset("end/root", "End", "task", "The End", "Or the beginning?", "minecraft:end_stone", "movement_keys"),
        new ToastPreset("end/kill_dragon", "End", "task", "Free the End", "Good luck", "minecraft:dragon_head", "movement_keys"),
        new ToastPreset("end/dragon_egg", "End", "goal", "The Next Generation", "Hold the Dragon Egg", "minecraft:dragon_egg", "movement_keys"),
        new ToastPreset("end/enter_end_gateway", "End", "task", "Remote Getaway", "Escape the island", "minecraft:ender_pearl", "movement_keys"),
        new ToastPreset("end/elytra", "End", "goal", "Sky's the Limit", "Find Elytra", "minecraft:elytra", "movement_keys"),

        /* Adventure & Husbandry (8) */
        new ToastPreset("adventure/root", "Adventure", "task", "Adventure", "Adventure, exploration and combat", "minecraft:map", "movement_keys"),
        new ToastPreset("adventure/voluntary_exile", "Adventure", "task", "Voluntary Exile", "Kill a raid captain", "minecraft:white_banner", "movement_keys"),
        new ToastPreset("adventure/kill_a_mob", "Adventure", "task", "Monster Hunter", "Kill any hostile monster", "minecraft:iron_sword", "movement_keys"),
        new ToastPreset("adventure/trade", "Adventure", "task", "What a Deal!", "Successfully trade with a Villager", "minecraft:emerald", "movement_keys"),
        new ToastPreset("adventure/sniper_duel", "Adventure", "challenge", "Sniper Duel", "Kill a Skeleton from at least 50 meters away", "minecraft:bow", "movement_keys"),
        new ToastPreset("adventure/totem_of_undying", "Adventure", "goal", "Postmortal", "Use a Totem of Undying to cheat death", "minecraft:totem_of_undying", "movement_keys"),
        new ToastPreset("husbandry/root", "Husbandry", "task", "Husbandry", "The world is full of friends and food", "minecraft:hay_block", "movement_keys"),
        new ToastPreset("husbandry/breed_an_animal", "Husbandry", "task", "The Parrots and the Bats", "Breed two animals together", "minecraft:wheat", "movement_keys"),

        /* Recipe / Tutorial / System (4) */
        new ToastPreset("recipe/unlocked", "Recipe", "recipe", "New Recipes Unlocked!", "Check your recipe book", "minecraft:crafting_table", "recipe_book"),
        new ToastPreset("tutorial/movement", "Tutorial", "tutorial", "Move with W A S D", "Press Jump to jump", "minecraft:leather_boots", "movement_keys"),
        new ToastPreset("tutorial/punch_tree", "Tutorial", "tutorial", "Punch a Tree", "Hold Left Click to collect wood", "minecraft:oak_log", "tree"),
        new ToastPreset("system/unsecure_server", "System", "system", "Chat messages can't be verified", "Messages sent on this server may be modified", "minecraft:paper", "social_interactions")
    );

    private static final Map<String, ToastPreset> BY_ID = new LinkedHashMap<>();

    static
    {
        for (ToastPreset preset : PRESETS)
        {
            BY_ID.put(preset.id(), preset);
        }
    }


    public static List<ToastPreset> getAll()
    {
        return Collections.unmodifiableList(PRESETS);
    }


    public static ToastPreset getById(String id)
    {
        return id == null ? null : BY_ID.get(id);
    }


    /**
     * Applies preset {@code id} onto {@code clip}, updating frame type, title, description,
     * tutorial icon, and icon item stack.
     */
    public static boolean apply(ToastPovActionClip clip, String id)
    {
        ToastPreset preset = getById(id);

        if (clip == null || preset == null)
        {
            return false;
        }

        clip.preset.set(preset.id());
        clip.frameType.set(preset.frameType());
        clip.tutorialIcon.set(preset.tutorialIcon());

        PovActionClip.constant(clip.title, 0F, preset.title());
        PovActionClip.constant(clip.description, 0F, preset.description());

        ItemStack iconStack = resolveItemStack(preset.itemId());

        if (iconStack != null)
        {
            PovActionClip.constant(clip.iconItem, 0F, iconStack);
        }

        return true;
    }


    private static boolean isBootstrapped()
    {
        try
        {
            Bootstrap.ensureBootstrapped(() -> "pov_toast_preset");

            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }


    /**
     * Resolves an item stack safely for both initialized game registries and headless tests.
     */
    public static ItemStack resolveItemStack(String itemId)
    {
        if (itemId == null || itemId.isEmpty() || !isBootstrapped())
        {
            return null;
        }

        Identifier id = Identifier.tryParse(itemId);

        if (id != null && Registries.ITEM != null)
        {
            Item item = Registries.ITEM.get(id);

            if (item != null && item != Items.AIR)
            {
                return new ItemStack(item);
            }
        }

        return ItemStack.EMPTY;
    }


    private ToastPresets()
    {}


    /**
     * Metadata definition for one built-in toast preset.
     */
    public record ToastPreset(
        String id,
        String category,
        String frameType,
        String title,
        String description,
        String itemId,
        String tutorialIcon
    )
    {}
}
