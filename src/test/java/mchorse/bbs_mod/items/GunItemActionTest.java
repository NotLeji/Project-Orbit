package mchorse.bbs_mod.items;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;

/**
 * Verifies that shooting with {@link GunItem} returns an accepted {@link ActionResult}
 * without swinging the player's hand so {@code ItemStackMixin} records a {@code UseItemActionClip}.
 */
public class GunItemActionTest
{
    public static void main(String[] args)
    {
        TypedActionResult<ItemStack> result = GunItem.useProperties(null, null, null, null);

        if (result == null || !result.getResult().isAccepted())
        {
            throw new AssertionError("Expected GunItem shot result to be accepted for action recording, got: " + (result == null ? "null" : result.getResult()));
        }

        if (result.getResult().shouldSwingHand())
        {
            throw new AssertionError("Expected GunItem shot result not to swing hand, got: " + result.getResult());
        }

        System.out.println("GunItemActionTest PASSED");
    }
}
