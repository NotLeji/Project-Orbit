package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the rename text field on {@link AnvilScreen} for {@code GuiRecorder}.
 */
@Mixin(AnvilScreen.class)
public interface AnvilScreenPovAccessor
{
    @Accessor("nameField")
    public TextFieldWidget bbs$getNameField();
}
