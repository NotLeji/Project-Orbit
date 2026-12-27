package mchorse.bbs_mod.pov.gui;

import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import net.minecraft.client.gui.screen.GameModeSelectionScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.BeaconScreen;
import net.minecraft.client.gui.screen.ingame.BlastFurnaceScreen;
import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.client.gui.screen.ingame.BrewingStandScreen;
import net.minecraft.client.gui.screen.ingame.CartographyTableScreen;
import net.minecraft.client.gui.screen.ingame.CrafterScreen;
import net.minecraft.client.gui.screen.ingame.CraftingScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.EnchantmentScreen;
import net.minecraft.client.gui.screen.ingame.FurnaceScreen;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.GrindstoneScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.LoomScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.gui.screen.ingame.SmithingScreen;
import net.minecraft.client.gui.screen.ingame.SmokerScreen;
import net.minecraft.client.gui.screen.ingame.StonecutterScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.AbstractDonkeyEntity;
import net.minecraft.entity.passive.DonkeyEntity;
import net.minecraft.entity.passive.MuleEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;

import java.util.Locale;

/**
 * Resolves live Minecraft {@link Screen} instances and mount entities to canonical POV GUI IDs.
 */
public final class GuiTypeResolver
{
    /**
     * Resolves {@code screen} to one of the 29 canonical POV GUI IDs, or {@code null} if unmapped.
     */
    public static String resolve(Screen screen)
    {
        if (screen == null)
        {
            return null;
        }

        if (screen instanceof InventoryScreen)
        {
            return GuiSlotSchema.GUI_INVENTORY;
        }

        if (screen instanceof CreativeInventoryScreen)
        {
            return GuiSlotSchema.GUI_CREATIVE_INVENTORY;
        }

        if (screen instanceof CraftingScreen)
        {
            return GuiSlotSchema.GUI_CRAFTING_TABLE;
        }

        if (screen instanceof AnvilScreen)
        {
            return GuiSlotSchema.GUI_ANVIL;
        }

        if (screen instanceof SmithingScreen)
        {
            return GuiSlotSchema.GUI_SMITHING_TABLE;
        }

        if (screen instanceof GrindstoneScreen)
        {
            return GuiSlotSchema.GUI_GRINDSTONE;
        }

        if (screen instanceof StonecutterScreen)
        {
            return GuiSlotSchema.GUI_STONECUTTER;
        }

        if (screen instanceof CartographyTableScreen)
        {
            return GuiSlotSchema.GUI_CARTOGRAPHY_TABLE;
        }

        if (screen instanceof LoomScreen)
        {
            return GuiSlotSchema.GUI_LOOM;
        }

        if (screen instanceof FurnaceScreen)
        {
            return GuiSlotSchema.GUI_FURNACE;
        }

        if (screen instanceof BlastFurnaceScreen)
        {
            return GuiSlotSchema.GUI_BLAST_FURNACE;
        }

        if (screen instanceof SmokerScreen)
        {
            return GuiSlotSchema.GUI_SMOKER;
        }

        if (screen instanceof BrewingStandScreen)
        {
            return GuiSlotSchema.GUI_BREWING_STAND;
        }

        if (screen instanceof ShulkerBoxScreen)
        {
            return GuiSlotSchema.GUI_SHULKER_BOX;
        }

        if (screen instanceof GenericContainerScreen container)
        {
            return resolveGenericContainer(container);
        }

        if (screen instanceof HopperScreen)
        {
            return GuiSlotSchema.GUI_HOPPER;
        }

        if (screen instanceof Generic3x3ContainerScreen dispenser)
        {
            String title = dispenser.getTitle() == null ? "" : dispenser.getTitle().getString().toLowerCase(Locale.ROOT);

            return title.contains("dropper") ? GuiSlotSchema.GUI_DROPPER : GuiSlotSchema.GUI_DISPENSER;
        }

        if (screen instanceof CrafterScreen)
        {
            return GuiSlotSchema.GUI_CRAFTER;
        }

        if (screen instanceof EnchantmentScreen)
        {
            return GuiSlotSchema.GUI_ENCHANTING_TABLE;
        }

        if (screen instanceof MerchantScreen)
        {
            return GuiSlotSchema.GUI_VILLAGER;
        }

        if (screen instanceof HorseScreen horseScreen)
        {
            return resolveHorseScreen(horseScreen);
        }

        if (screen instanceof BeaconScreen)
        {
            return GuiSlotSchema.GUI_BEACON;
        }

        if (screen instanceof BookScreen || screen instanceof BookEditScreen)
        {
            return GuiSlotSchema.GUI_BOOK;
        }

        if (screen instanceof AbstractSignEditScreen)
        {
            return GuiSlotSchema.GUI_SIGN;
        }

        if (screen instanceof GameModeSelectionScreen)
        {
            return GuiSlotSchema.GUI_GAMEMODE_SWITCHER;
        }

        return null;
    }


    private static String resolveGenericContainer(GenericContainerScreen container)
    {
        if (container.getScreenHandler().getRows() >= 6)
        {
            return GuiSlotSchema.GUI_LARGE_CHEST;
        }

        String title = container.getTitle() == null ? "" : container.getTitle().getString().toLowerCase(Locale.ROOT);

        if (title.contains("ender"))
        {
            return GuiSlotSchema.GUI_ENDER_CHEST;
        }

        if (title.contains("barrel"))
        {
            return GuiSlotSchema.GUI_BARREL;
        }

        return GuiSlotSchema.GUI_CHEST;
    }


    private static String resolveHorseScreen(HorseScreen horseScreen)
    {
        ScreenHandler handler = horseScreen.getScreenHandler();

        if (handler != null && handler.slots.size() > 2 + 36)
        {
            return GuiSlotSchema.GUI_DONKEY;
        }

        return GuiSlotSchema.GUI_HORSE;
    }


    /**
     * Resolves {@code screen} to a POV GUI ID, falling back to {@link GuiSlotSchema#GUI_INVENTORY}.
     */
    public static String resolveOrInventory(Screen screen)
    {
        String resolved = resolve(screen);

        return resolved != null ? resolved : GuiSlotSchema.GUI_INVENTORY;
    }


    /**
     * Maps mount entities ({@link DonkeyEntity} and {@link MuleEntity} to {@code "donkey"};
     * all other mounts to {@code "horse"}).
     */
    public static String resolveMount(Entity entity)
    {
        if (entity instanceof DonkeyEntity || entity instanceof MuleEntity || entity instanceof AbstractDonkeyEntity)
        {
            return GuiSlotSchema.GUI_DONKEY;
        }

        return GuiSlotSchema.GUI_HORSE;
    }


    private GuiTypeResolver()
    {}
}
