package mchorse.bbs_mod.mixin.client.iris;

import com.google.common.collect.ImmutableSet;
import mchorse.bbs_mod.camera.clips.screen.DofFocusState;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.pathways.CenterDepthSampler;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Redirects Iris's {@code centerDepth.fsh} depth sample from fixed {@code vec2(0.5)}
 * to the active {@link mchorse.bbs_mod.camera.clips.screen.DofFocusClip}'s 2D focus point.
 */
@Mixin(value = CenterDepthSampler.class, remap = false)
public class CenterDepthSamplerMixin
{
    @Redirect(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/program/ProgramBuilder;begin(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lcom/google/common/collect/ImmutableSet;)Lnet/irisshaders/iris/gl/program/ProgramBuilder;"
        ),
        remap = false
    )
    private ProgramBuilder bbs$patchCenterDepthProgram(
        String name,
        String vertexSource,
        String geometrySource,
        String fragmentSource,
        ImmutableSet<Integer> reservedTextureUnits
    )
    {
        String patched = patchCenterDepthFragment(fragmentSource);
        ProgramBuilder builder = ProgramBuilder.begin(name, vertexSource, geometrySource, patched, reservedTextureUnits);

        builder.uniform2f(UniformUpdateFrequency.PER_FRAME, "bbs_focusPoint", () -> new Vector2f(DofFocusState.getFocusX(), DofFocusState.getFocusUvY()));
        builder.uniform1f(UniformUpdateFrequency.PER_FRAME, "bbs_focusSmooth", DofFocusState::getSmoothing);

        return builder;
    }


    private static String patchCenterDepthFragment(String source)
    {
        if (source == null || !source.contains("texture(depth, vec2(0.5))"))
        {
            return source;
        }

        String result = source.replace(
            "uniform float decay;",
            "uniform float decay;\nuniform vec2 bbs_focusPoint;\nuniform float bbs_focusSmooth;"
        );

        result = result.replace(
            "texture(depth, vec2(0.5)).r",
            "texture(depth, clamp(bbs_focusPoint, vec2(0.001), vec2(0.999))).r"
        );

        result = result.replace(
            "float decay2 = 1.0 - exp(-decay * lastFrameTime);",
            "float effectiveDecay = bbs_focusSmooth > 0.0001 ? (0.69314718 / bbs_focusSmooth) : decay;\n"
                + "    float decay2 = (bbs_focusSmooth >= 0.0 && bbs_focusSmooth <= 0.0001) ? 1.0 : (1.0 - exp(-effectiveDecay * lastFrameTime));"
        );

        return result;
    }
}
