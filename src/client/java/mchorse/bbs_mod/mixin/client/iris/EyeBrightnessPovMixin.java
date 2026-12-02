package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.NightVision;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Samples Iris {@code eyeBrightness} at the active camera's block position when a BBS camera
 * controller or POV playback is active instead of the live player entity's eye position.
 */
@Mixin(value = CommonUniforms.class, remap = false)
public class EyeBrightnessPovMixin
{
    @Inject(method = "getEyeBrightness", at = @At("HEAD"), cancellable = true)
    private static void bbsPov$sampleCameraEyeBrightness(CallbackInfoReturnable<Vector2i> cir)
    {
        if (BBSModClient.getCameraController().getCurrent() == null && PovPlaybackContext.getActive() == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.world == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null)
        {
            return;
        }

        Camera camera = mc.gameRenderer.getCamera();
        BlockPos pos = camera.getBlockPos();
        int block = mc.world.getLightLevel(LightType.BLOCK, pos);
        int sky = mc.world.getLightLevel(LightType.SKY, pos);

        cir.setReturnValue(new Vector2i(block * 16, sky * 16));
    }


    /**
     * Feeds editor night vision into Iris's {@code nightVision} uniform so shaderpacks use their
     * own linear-space night vision on the world while {@code BackgroundRenderer} keeps fog/sky dark.
     */
    @Inject(method = "getNightVision", at = @At("HEAD"), cancellable = true)
    private static void bbs$editorNightVision(CallbackInfoReturnable<Float> cir)
    {
        if (NightVision.isEnabled())
        {
            cir.setReturnValue(1F);
        }
    }
}
