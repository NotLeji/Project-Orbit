package mchorse.bbs_mod.mixin.client;

import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.toast.AdvancementToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the advancement entry on {@link AdvancementToast} for {@code ToastRecorder}.
 */
@Mixin(AdvancementToast.class)
public interface AdvancementToastPovAccessor
{
    @Accessor("advancement")
    public AdvancementEntry bbs$getAdvancement();
}
