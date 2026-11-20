package mchorse.bbs_mod.pov.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Resolves Creative Inventory tabs across vanilla, Fabric, and NeoForge/Forge item group
 * registrations with search filtering and tab-type metadata.
 */
public final class CreativeInventoryTabs
{
    /**
     * Returns all displayable {@link ItemGroup} tabs in presentation order.
     */
    public static List<ItemGroup> getTabs()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && mc.world != null)
        {
            ItemGroups.updateDisplayContext(
                mc.world.getEnabledFeatures(),
                mc.options != null && mc.options.getOperatorItemsTab().getValue(),
                mc.world.getRegistryManager()
            );
        }

        List<ItemGroup> groups = ItemGroups.getGroupsToDisplay();

        if (groups != null && !groups.isEmpty())
        {
            return groups;
        }

        return ItemGroups.getGroups();
    }


    /**
     * Resolves the active {@link ItemGroup} by {@code tabId} first, falling back to {@code tabIndex}.
     */
    public static ItemGroup resolveTab(List<ItemGroup> tabs, int tabIndex, String tabId)
    {
        if (tabs == null || tabs.isEmpty())
        {
            return null;
        }

        if (tabId != null && !tabId.isEmpty())
        {
            for (ItemGroup group : tabs)
            {
                String id = getTabId(group);

                if (tabId.equals(id))
                {
                    return group;
                }
            }
        }

        int clamped = Math.max(0, Math.min(tabs.size() - 1, tabIndex));

        return tabs.get(clamped);
    }


    /**
     * Returns the registry string ID of {@code group}, or {@code ""} if unregistered.
     */
    public static String getTabId(ItemGroup group)
    {
        if (group == null)
        {
            return "";
        }

        return Registries.ITEM_GROUP.getKey(group).map((k) -> k.getValue().toString()).orElse("");
    }


    /**
     * Collects display stacks for {@code group}, filtered by {@code search} if non-empty.
     */
    public static List<ItemStack> getDisplayStacks(ItemGroup group, String search)
    {
        List<ItemStack> result = new ArrayList<>();

        if (group == null)
        {
            return result;
        }

        Collection<ItemStack> raw = group.getDisplayStacks();
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        for (ItemStack stack : raw)
        {
            if (stack == null || stack.isEmpty())
            {
                continue;
            }

            if (!query.isEmpty())
            {
                String name = stack.getName().getString().toLowerCase(Locale.ROOT);

                if (!name.contains(query))
                {
                    continue;
                }
            }

            result.add(stack);
        }

        return result;
    }


    private CreativeInventoryTabs()
    {}
}
