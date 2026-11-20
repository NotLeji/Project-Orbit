package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes title text on {@link SystemToast} for {@code ToastRecorder}.
 */
@Mixin(SystemToast.class)
public interface SystemToastPovAccessor
{
    @Accessor("title")
    public Text bbs$getTitle();
}
