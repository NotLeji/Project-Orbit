package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.pov.camera.PovPlaybackInput;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public class KeyboardMixin
{
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    public void onOnKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo info)
    {
        BBSRendering.lastAction = action;

        if (PovPlaybackInput.shouldCancelKey(key, scancode, action))
        {
            info.cancel();
        }
    }

    @Inject(method = "onChar", at = @At("HEAD"), cancellable = true)
    public void onOnChar(long window, int codePoint, int modifiers, CallbackInfo info)
    {
        if (PovPlaybackInput.isInputLocked())
        {
            info.cancel();
        }
    }

    @Inject(method = "onKey", at = @At("TAIL"))
    public void onOnEndKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo info)
    {
        BBSModClient.onEndKey(window, key, scancode, action, modifiers, info);
    }
}