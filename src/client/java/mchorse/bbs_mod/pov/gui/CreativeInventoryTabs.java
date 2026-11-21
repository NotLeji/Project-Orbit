package mchorse.bbs_mod.pov.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.search.SearchManager;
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
     * Populates {@link ItemGroups} display stacks and syncs {@link SearchManager} reloaders whenever
     * the display context changes, so vanilla Creative Search stays initialized when opened later.
     */
    public static void ensureDisplayContext(MinecraftClient mc)
    {
        if (mc == null || mc.world == null || mc.getNetworkHandler() == null)
        {
            return;
        }

        boolean showOperatorTab = mc.player != null
            && mc.player.isCreativeLevelTwoOp()
            && mc.options != null
            && mc.options.getOperatorItemsTab().getValue();

        if (!ItemGroups.updateDisplayContext(mc.world.getEnabledFeatures(), showOperatorTab, mc.world.getRegistryManager()))
        {
            return;
        }

        ClientPlayNetworkHandler networkHandler = mc.getNetworkHandler();
        SearchManager searchManager = networkHandler.getSearchManager();

        if (searchManager != null)
        {
            List<ItemStack> stacks = List.copyOf(ItemGroups.getSearchGroup().getDisplayStacks());

            searchManager.addItemTooltipReloader(mc.world.getRegistryManager(), stacks);
            searchManager.addItemTagReloader(stacks);
        }
    }


    /**
     * Returns all displayable {@link ItemGroup} tabs in presentation order.
     */
    public static List<ItemGroup> getTabs()
    {
        ensureDisplayContext(MinecraftClient.getInstance());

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

        Collection<ItemStack> raw = group.getType() == ItemGroup.Type.SEARCH && !group.getSearchTabStacks().isEmpty()
            ? group.getSearchTabStacks()
            : group.getDisplayStacks();
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        boolean tagSearch = query.startsWith("#") && query.length() > 1;
        String tagQuery = tagSearch ? query.substring(1) : "";

        for (ItemStack stack : raw)
        {
            if (stack == null || stack.isEmpty())
            {
                continue;
            }

            if (!query.isEmpty() && !matchesSearch(stack, query, tagSearch, tagQuery))
            {
                continue;
            }

            result.add(stack);
        }

        return result;
    }


    /**
     * Checks whether {@code stack} matches vanilla display name, item identifier, or {@code #tag} search.
     */
    public static boolean matchesSearch(ItemStack stack, String query, boolean tagSearch, String tagQuery)
    {
        if (stack == null || stack.isEmpty())
        {
            return false;
        }

        if (query == null || query.isEmpty())
        {
            return true;
        }

        if (tagSearch)
        {
            return stack.streamTags().anyMatch((tag) ->
            {
                String full = tag.id().toString().toLowerCase(Locale.ROOT);

                return full.contains(tagQuery);
            });
        }

        String name = stack.getName().getString();
        String itemId = Registries.ITEM.getId(stack.getItem()).toString();

        return matchesSearchQuery(name, itemId, query);
    }


    /**
     * Matches lower/mixed-case item display name or registry identifier against a search query.
     */
    public static boolean matchesSearchQuery(String displayName, String itemId, String query)
    {
        if (query == null || query.trim().isEmpty())
        {
            return true;
        }

        String normalized = query.trim().toLowerCase(Locale.ROOT);

        if (displayName != null && displayName.toLowerCase(Locale.ROOT).contains(normalized))
        {
            return true;
        }

        return itemId != null && itemId.toLowerCase(Locale.ROOT).contains(normalized);
    }


    private CreativeInventoryTabs()
    {}
}
