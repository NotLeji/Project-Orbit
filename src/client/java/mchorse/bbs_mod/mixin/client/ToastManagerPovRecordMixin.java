package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.recording.ToastRecorder;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures incoming {@link Toast} notifications when a POV recording session is active.
 */
@Mixin(ToastManager.class)
public class ToastManagerPovRecordMixin
{
    @Inject(method = "add", at = @At("HEAD"))
    private void bbsPov$onToastAdd(Toast toast, CallbackInfo ci)
    {
        ToastRecorder.onToastAdded(toast);
    }
}
