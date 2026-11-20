package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.recording.ChatRecorder;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures incoming {@link ChatHud} messages and scroll offset for {@link ChatRecorder}.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudPovRecordMixin implements ChatRecorder.ChatScrollAccessor
{
    @Accessor("scrolledLines")
    @Override
    public abstract int bbs$getScrolledLines();


    @Inject(
        method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
        at = @At("HEAD")
    )
    private void bbsPov$onAddMessage(Text message, MessageSignatureData signatureData, MessageIndicator indicator, CallbackInfo ci)
    {
        ChatRecorder.onIncomingChatMessage(message);
    }
}
