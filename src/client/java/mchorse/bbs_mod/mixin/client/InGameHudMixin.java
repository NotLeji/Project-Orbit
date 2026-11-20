package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.pov.camera.PovEffectSuppression;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin
{
    @Shadow
    @Final
    private MinecraftClient client;

    @Unique
    private boolean bbs$savedHudHidden;

    @Unique
    private boolean bbs$overrodeHudHidden;

    @Inject(method = "render", at = @At(value = "HEAD"), cancellable = true)
    public void render(DrawContext drawContext, RenderTickCounter tickCounter, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (current instanceof PlayCameraController)
        {
            BBSRendering.onRenderBeforeScreen();

            info.cancel();

            return;
        }

        if (this.client != null && this.client.options != null && PovEffectSuppression.shouldSuppressVanillaHud())
        {
            this.bbs$savedHudHidden = this.client.options.hudHidden;
            this.bbs$overrodeHudHidden = true;
            this.client.options.hudHidden = true;
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    public void bbs$restoreHudHidden(DrawContext drawContext, RenderTickCounter tickCounter, CallbackInfo info)
    {
        if (this.bbs$overrodeHudHidden && this.client != null && this.client.options != null)
        {
            this.client.options.hudHidden = this.bbs$savedHudHidden;
            this.bbs$overrodeHudHidden = false;
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    public void onRenderEnd(CallbackInfo info)
    {
        BBSRendering.onRenderBeforeScreen();
    }

    @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
    private void bbs$skipVignetteForLezyLight(DrawContext context, Entity entity, CallbackInfo info)
    {
        /* Vanilla vignette multiplies with stale cache blend state in third-person after raw-GL light passes. */
        if (LezyLightAPI.isEnabled() || PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void bbs$skipPortalOverlayForPov(DrawContext context, float nauseaStrength, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true)
    private void bbs$skipSpyglassOverlayForPov(DrawContext context, float scale, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
    private void bbs$skipGenericOverlayForPov(DrawContext context, Identifier texture, float opacity, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void bbs$skipStatusEffectsForPov(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void bbs$skipCrosshairForPov(DrawContext context, RenderTickCounter tickCounter, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }
}