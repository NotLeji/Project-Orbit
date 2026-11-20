package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.camera.PovPlaybackInput;
import mchorse.bbs_mod.pov.gui.GuiTypeResolver;
import mchorse.bbs_mod.pov.gui.LiveGuiPreviewRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla {@link Screen#render} and {@link Screen#renderWithTooltip} during F4 export
 * (when pre-blit {@link LiveGuiPreviewRenderer} handles the frame) or active POV playback when the
 * open screen maps to a POV GUI, while preserving all mouse and keyboard input.
 */
@Mixin(Screen.class)
public abstract class ScreenPovSuppressMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void bbsPov$onRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci)
    {
        if (this.bbsPov$shouldSuppress())
        {
            ci.cancel();
        }
    }


    @Inject(method = "renderWithTooltip", at = @At("HEAD"), cancellable = true)
    private void bbsPov$onRenderWithTooltip(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci)
    {
        if (this.bbsPov$shouldSuppress())
        {
            ci.cancel();
        }
    }


    private boolean bbsPov$shouldSuppress()
    {
        if (LiveGuiPreviewRenderer.isBypassSuppression())
        {
            return false;
        }

        Screen self = (Screen) (Object) this;

        if (LiveGuiPreviewRenderer.shouldSuppressDuringF4(self))
        {
            return true;
        }

        return PovPlaybackInput.isPlaybackActive() && GuiTypeResolver.resolve(self) != null;
    }
}
