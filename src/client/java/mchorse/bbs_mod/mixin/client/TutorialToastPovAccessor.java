package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.TutorialToast;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes icon type, title, and description on {@link TutorialToast} for {@code ToastRecorder}.
 */
@Mixin(TutorialToast.class)
public interface TutorialToastPovAccessor
{
    @Accessor("type")
    public TutorialToast.Type bbs$getType();

    @Accessor("title")
    public Text bbs$getTitle();

    @Accessor("description")
    public Text bbs$getDescription();
}
