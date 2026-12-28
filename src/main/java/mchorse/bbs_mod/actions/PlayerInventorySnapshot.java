package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable snapshot of a player's full inventory captured before action recording starts,
 * restored idempotently when recording ends so items gained or consumed do not persist.
 */
public final class PlayerInventorySnapshot
{
    private final List<ItemStack> main;
    private final List<ItemStack> armor;
    private final List<ItemStack> offHand;
    private final int selectedSlot;
    private boolean restored;


    public static PlayerInventorySnapshot capture(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return null;
        }

        PlayerInventory inventory = player.getInventory();

        return new PlayerInventorySnapshot(
            copyStacks(inventory.main),
            copyStacks(inventory.armor),
            copyStacks(inventory.offHand),
            inventory.selectedSlot
        );
    }


    public static List<ItemStack> copyStacks(List<ItemStack> source)
    {
        List<ItemStack> copy = new ArrayList<>(source.size());

        for (ItemStack stack : source)
        {
            copy.add(stack == null ? ItemStack.EMPTY : stack.copy());
        }

        return copy;
    }


    public static void restoreInto(List<ItemStack> target, List<ItemStack> saved)
    {
        int count = Math.min(target.size(), saved.size());

        for (int i = 0; i < count; i++)
        {
            ItemStack stack = saved.get(i);

            target.set(i, stack == null ? ItemStack.EMPTY : stack.copy());
        }
    }


    private PlayerInventorySnapshot(List<ItemStack> main, List<ItemStack> armor, List<ItemStack> offHand, int selectedSlot)
    {
        this.main = main;
        this.armor = armor;
        this.offHand = offHand;
        this.selectedSlot = selectedSlot;
    }


    public boolean isRestored()
    {
        return this.restored;
    }


    public void restore(ServerPlayerEntity player)
    {
        if (player == null || this.restored)
        {
            return;
        }

        this.restored = true;

        if (player.currentScreenHandler != null)
        {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        }

        PlayerInventory inventory = player.getInventory();

        restoreInto(inventory.main, this.main);
        restoreInto(inventory.armor, this.armor);
        restoreInto(inventory.offHand, this.offHand);
        inventory.selectedSlot = this.selectedSlot;

        ServerNetwork.sendSelectedSlot(player, this.selectedSlot);

        if (player.currentScreenHandler != null)
        {
            player.currentScreenHandler.sendContentUpdates();
        }

        if (player.playerScreenHandler != null)
        {
            player.playerScreenHandler.syncState();
        }

        BBSLog.info("ACTION", "INV_RESTORE", "player", player.getName().getString(), "selectedSlot", this.selectedSlot);
    }
}
