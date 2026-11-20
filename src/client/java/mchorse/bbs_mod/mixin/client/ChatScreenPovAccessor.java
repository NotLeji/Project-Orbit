package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the chat input widget on {@link ChatScreen} for {@code ChatRecorder}.
 */
@Mixin(ChatScreen.class)
public interface ChatScreenPovAccessor
{
    @Accessor("chatField")
    public TextFieldWidget bbs$getChatField();
}
