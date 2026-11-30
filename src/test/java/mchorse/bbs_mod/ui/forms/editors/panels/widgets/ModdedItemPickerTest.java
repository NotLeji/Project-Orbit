package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import com.mojang.serialization.Lifecycle;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.SimpleRegistry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless verification that the item picker collects registry ids from any registry,
 * including ids registered by other mods, and keeps the search list sorted.
 */
public class ModdedItemPickerTest
{
    public static void main(String[] args)
    {
        RegistryKey<Registry<String>> key = RegistryKey.ofRegistry(Identifier.of("bbs", "test_items"));
        SimpleRegistry<String> registry = new SimpleRegistry<>(key, Lifecycle.stable());

        Registry.register(registry, Identifier.of("tacz", "modern_kinetic_gun"), "gun");
        Registry.register(registry, Identifier.of("minecraft", "stick"), "stick");

        List<String> ids = new ArrayList<>();

        UIUnifiedPickOverlayPanel.collectIds(registry, ids);

        if (!ids.contains("tacz:modern_kinetic_gun"))
        {
            throw new AssertionError("Expected modded item id in picker list, got: " + ids);
        }

        if (!ids.get(0).equals("minecraft:stick") || !ids.get(1).equals("tacz:modern_kinetic_gun"))
        {
            throw new AssertionError("Expected sorted ids, got: " + ids);
        }

        ids.add("stale:id");

        UIUnifiedPickOverlayPanel.collectIds(registry, ids);

        if (ids.size() != 2)
        {
            throw new AssertionError("Expected collection to replace stale ids, got: " + ids);
        }

        System.out.println("ModdedItemPickerTest PASSED");
    }
}
