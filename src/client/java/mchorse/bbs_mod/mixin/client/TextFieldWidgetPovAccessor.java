package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes cursor and selection range fields on {@link TextFieldWidget}.
 */
@Mixin(TextFieldWidget.class)
public interface TextFieldWidgetPovAccessor
{
    @Accessor("selectionStart")
    public int bbs$getSelectionStart();

    @Accessor("selectionEnd")
    public int bbs$getSelectionEnd();
}
