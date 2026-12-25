package mchorse.bbs_mod.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.PixelArt;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.mcp.vision.McpCameraPose;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.pov.camera.CameraShakeApplier;
import mchorse.bbs_mod.pov.camera.PovEffectSuppression;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.pov.overlay.PovDarknessHelper;
import mchorse.bbs_mod.pov.overlay.PovNauseaApplier;
import mchorse.bbs_mod.pov.overlay.PovSpyglassZoomHelper;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.perf.UIWorldSkip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.items.GunZoom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin
{
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(CallbackInfo ci)
    {
        if (McpVisionRenderer.isRendering() || BBSModClient.getCameraController().getCurrent() != null)
        {
            ci.cancel();
        }
    }

    @Inject(method = "getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F", at = @At("HEAD"), cancellable = true)
    private static void bbs$nightVisionStrength(LivingEntity entity, float delta, CallbackInfoReturnable<Float> cir)
    {
        if (PovDarknessHelper.getNightVisionStrength() > 0F && entity == MinecraftClient.getInstance().player)
        {
            cir.setReturnValue(PovDarknessHelper.getNightVisionStrength());
        }
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("HEAD"), cancellable = true)
    private void bbs$aiVisionProjectionMatrix(double fov, CallbackInfoReturnable<Matrix4f> info)
    {
        if (McpVisionRenderer.isRendering() && !BBSRendering.isIrisShadowPass())
        {
            McpCameraPose pose = McpVisionRenderer.getActivePose();

            if (pose != null)
            {
                float aspect = (float) pose.getWidth() / (float) pose.getHeight();
                float farPlane = ((GameRenderer) (Object) this).getFarPlaneDistance();

                info.setReturnValue(new Matrix4f().setPerspective((float) Math.toRadians(fov), aspect, 0.05F, farPlane));
            }
        }
    }


    /**
     * This injection replaces the camera FOV when camera controller takes over
     */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    public void onGetFov(CallbackInfoReturnable<Double> info)
    {
        if (McpVisionRenderer.isRendering() && !BBSRendering.isIrisShadowPass())
        {
            McpCameraPose pose = McpVisionRenderer.getActivePose();

            if (pose != null)
            {
                info.setReturnValue((double) pose.getFov());

                return;
            }
        }

        GunZoom gunZoom = BBSModClient.getGunZoom();

        if (gunZoom != null)
        {
            info.setReturnValue((double) gunZoom.getFOV(info.getReturnValue().floatValue()));

            return;
        }

        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() != null && !BBSRendering.isIrisShadowPass())
        {
            info.setReturnValue(PovSpyglassZoomHelper.applyFovZoom(controller.getFOV()));

            return;
        }

        if (!BBSRendering.isIrisShadowPass() && PovSpyglassZoomHelper.hasActiveFovModifier())
        {
            info.setReturnValue(PovSpyglassZoomHelper.applyFovZoom(info.getReturnValue()));
        }
    }

    /**
     * This injection replaces the camera roll when camera controller takes over
     */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(MatrixStack matrices, float tickDelta, CallbackInfo info)
    {
        if (McpVisionRenderer.isRendering() && !BBSRendering.isIrisShadowPass())
        {
            McpCameraPose pose = McpVisionRenderer.getActivePose();

            if (pose != null)
            {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(pose.getRoll()));
                info.cancel();

                return;
            }
        }

        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() != null && !BBSRendering.isIrisShadowPass())
        {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(controller.getRoll()));
            CameraShakeApplier.applyToWorldCamera(matrices, tickDelta);

            info.cancel();

            return;
        }

        if (!BBSRendering.isIrisShadowPass() && CameraShakeApplier.applyToWorldCamera(matrices, tickDelta))
        {
            info.cancel();
        }
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(Camera camera, float tickDelta, Matrix4f positionMatrix, CallbackInfo info)
    {
        if (McpVisionRenderer.isRendering())
        {
            info.cancel();

            return;
        }

        if (PovHandRenderer.shouldRenderInGame())
        {
            info.cancel();

            return;
        }

        if (PreviewSnap.active)
        {
            info.cancel();

            return;
        }

        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (current instanceof PlayCameraController)
        {
            info.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "renderWorld")
    private void onWorldRenderBegin(CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderBegin();
    }

    /**
     * These two injections hand text over to the pixel art shaders while BBS's
     * UI is drawing, so glyphs stay even at a fractional ui_scale. Both text
     * programs are shared with the world's text, hence PixelArt gating them on
     * the UI actually being on screen.
     */
    @Inject(method = "getRenderTypeTextProgram", at = @At("HEAD"), cancellable = true)
    private static void onGetRenderTypeTextProgram(CallbackInfoReturnable<ShaderProgram> info)
    {
        ShaderProgram program = PixelArt.getTextProgram(false);

        if (program != null)
        {
            info.setReturnValue(program);
        }
    }

    @Inject(method = "getRenderTypeTextIntensityProgram", at = @At("HEAD"), cancellable = true)
    private static void onGetRenderTypeTextIntensityProgram(CallbackInfoReturnable<ShaderProgram> info)
    {
        ShaderProgram program = PixelArt.getTextProgram(true);

        if (program != null)
        {
            info.setReturnValue(program);
        }
    }


    @Inject(method = "getRenderTypeTextSeeThroughProgram", at = @At("HEAD"), cancellable = true)
    private static void onGetRenderTypeTextSeeThroughProgram(CallbackInfoReturnable<ShaderProgram> info)
    {
        ShaderProgram program = PixelArt.getTextProgram(false);

        if (program != null)
        {
            info.setReturnValue(program);
        }
    }


    @Inject(method = "getRenderTypeTextIntensitySeeThroughProgram", at = @At("HEAD"), cancellable = true)
    private static void onGetRenderTypeTextIntensitySeeThroughProgram(CallbackInfoReturnable<ShaderProgram> info)
    {
        ShaderProgram program = PixelArt.getTextProgram(true);

        if (program != null)
        {
            info.setReturnValue(program);
        }
    }


    /**
     * These two injections substitute an orthographic projection when the film
     * editor's orbit camera asks for one (see BBSRendering#getOrthoProjection).
     * The frustum culling matrix gets a loose lower bound on the frame size so
     * culling stays conservative when zoomed all the way in; the same bound
     * pushes its near plane back, so the frustum never culls a section the
     * render would still have drawn.
     */
    @ModifyArg(
        method = "renderWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/WorldRenderer;setupFrustum(Lnet/minecraft/util/math/Vec3d;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"
        ),
        index = 2
    )
    private Matrix4f onSetupFrustumProjection(Matrix4f projection)
    {
        return BBSRendering.getOrthoProjection((GameRenderer) (Object) this, projection, 20F);
    }


    @Inject(at = @At("RETURN"), method = "renderWorld")
    private void onWorldRenderEnd(CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

    /**
     * Leaves the world render out while the dashboard hides it behind an opaque panel. The call is
     * skipped rather than the whole {@code renderWorld}, so the frame bookkeeping around it (the
     * profiler's frame boundary, the film's frame pass, the custom framebuffer) stays balanced.
     */
    @WrapOperation(
        method = "renderWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"
        )
    )
    private void bbs$skipWorldBehindOpaqueDashboard(WorldRenderer renderer, RenderTickCounter counter, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightmapTextureManager lightmap, Matrix4f positionMatrix, Matrix4f projectionMatrix, Operation<Void> original)
    {
        try
        {
            if (bbs$skipWorld())
            {
                RenderFrame.nextFrame();

                return;
            }
        }
        catch (Throwable t)
        {
            t.printStackTrace(); /* fail open: the world stays rendered */
        }

        Matrix4f projection = BBSRendering.getOrthoProjection((GameRenderer) (Object) this, projectionMatrix, 0F);

        if (projection != projectionMatrix)
        {
            RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_Z);
        }

        original.call(renderer, counter, renderBlockOutline, camera, gameRenderer, lightmap, positionMatrix, projection);
    }

    private static boolean bbs$skipWorld()
    {
        if (McpVisionRenderer.isRendering())
        {
            return false;
        }

        if (!Boolean.TRUE.equals(BBSSettings.uiWorldSkip.get()))
        {
            return false;
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu == null)
        {
            return false;
        }

        if (UIFormPalette.hasOpaqueCovering(menu.getRoot(), menu.width, menu.height))
        {
            return true;
        }

        if (!(menu instanceof UIDashboard dashboard))
        {
            return false;
        }

        /* F1 hides the dashboard so the world can be looked at; nothing covers it then. */
        if (!dashboard.main.isVisible())
        {
            return false;
        }

        UIDashboardPanel panel = dashboard.getPanels().panel;

        /* The film editor draws the world inside its own preview block when a film is open. */
        if ((panel instanceof UIProjectPanel filmPanel && filmPanel.getData() != null) || BBSSettings.backgroundImage.get() != null)
        {
            return false;
        }

        return UIWorldSkip.shouldSkip(true, true, panel != null && panel.needsBackground(), Colors.getA(BBSSettings.backgroundColor.get()));
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void bbs$processAiVisionCaptures(RenderTickCounter tickCounter, boolean tick, CallbackInfo info)
    {
        McpVisionRenderer.processPendingCaptures(tickCounter);
    }

    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;hudHidden:Z", opcode = Opcodes.GETFIELD, ordinal = 0), require = 0)
    private void onBeforeHudRendering(RenderTickCounter tickCounter, boolean tick, CallbackInfo info)
    {
        if (McpVisionRenderer.isRendering())
        {
            return;
        }

        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (MinecraftClient.getInstance().options.hudHidden && current == null)
        {
            BBSRendering.onRenderBeforeScreen();
        }
    }

    @Inject(method = "renderFloatingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$cancelFloatingItemForPov(DrawContext context, float tickDelta, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderNausea", at = @At("HEAD"), cancellable = true)
    private void bbs$cancelNauseaOverlayForPov(DrawContext context, float distortionStrength, CallbackInfo info)
    {
        if (PovEffectSuppression.shouldSuppressVanillaEffects() && PovNauseaApplier.getIntensity() <= 0.001F)
        {
            info.cancel();
        }
    }

    @WrapOperation(
        method = {"render", "renderWorld"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/client/network/ClientPlayerEntity;prevNauseaIntensity:F", opcode = Opcodes.GETFIELD)
    )
    private float bbs$suppressPrevNauseaWobble(ClientPlayerEntity player, Operation<Float> original)
    {
        float povNausea = PovNauseaApplier.getIntensity();

        if (povNausea > 0.001F)
        {
            return povNausea;
        }

        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            return 0F;
        }

        return original.call(player);
    }

    @WrapOperation(
        method = {"render", "renderWorld"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/client/network/ClientPlayerEntity;nauseaIntensity:F", opcode = Opcodes.GETFIELD)
    )
    private float bbs$suppressNauseaWobble(ClientPlayerEntity player, Operation<Float> original)
    {
        float povNausea = PovNauseaApplier.getIntensity();

        if (povNausea > 0.001F)
        {
            return povNausea;
        }

        if (PovEffectSuppression.shouldSuppressVanillaEffects())
        {
            return 0F;
        }

        return original.call(player);
    }
}