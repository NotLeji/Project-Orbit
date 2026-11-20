package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.recording.GuiRecorder;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures live screen render hooks while a POV recording session is active.
 */
@Mixin(Screen.class)
public abstract class ScreenPovRecordMixin
{
    @Inject(method = "render", at = @At("TAIL"))
    private void bbsPov$onScreenRenderRecord(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci)
    {
        if (GuiRecorder.isRecordingActive())
        {
            GuiRecorder.onScreenRender((Screen) (Object) this);
        }
    }
}
