package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/**
 * Exposes drag-split state on {@link HandledScreen} for {@code GuiRecorder}.
 */
@Mixin(HandledScreen.class)
public interface HandledScreenPovAccessor
{
    @Accessor("cursorDragging")
    public boolean bbs$isCursorDragging();

    @Accessor("cursorDragSlots")
    public Set<Slot> bbs$getCursorDragSlots();

    @Accessor("heldButtonType")
    public int bbs$getHeldButtonType();
}
