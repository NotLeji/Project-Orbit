package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.structure.StructureWand;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.pov.recording.GuiRecorder;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin
{
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void bbsPov$onMouseButton(long window, int button, int action, int mods, CallbackInfo ci)
    {
        if (window == Window.getWindow() && GuiRecorder.isRecordingActive())
        {
            GuiRecorder.onMouseButton(button, action);
        }
    }


    @Inject(method = "onMouseScroll", at = @At("HEAD"))
    public void mouseScroll(long window, double horizontal, double vertical, CallbackInfo ci)
    {
        if (window == Window.getWindow())
        {
            Window.setVerticalScroll((int) vertical);

            if (GuiRecorder.isRecordingActive())
            {
                GuiRecorder.onMouseScroll(vertical);
            }
        }
    }

    /** A notch the structure wand spends on its box must not reach the hotbar. */
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    public void wandScroll(long window, double horizontal, double vertical, CallbackInfo ci)
    {
        if (window == Window.getWindow() && StructureWand.onScroll(vertical))
        {
            ci.cancel();
        }
    }
}
