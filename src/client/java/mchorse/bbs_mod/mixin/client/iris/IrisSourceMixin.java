package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.lezylight.iris.PackPatcher;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/**
 * Virtualizes and patches Iris shaderpack files in memory while loading.
 */
@Mixin(value = IncludeGraph.class, remap = false)
public abstract class IrisSourceMixin
{
    @Inject(method = "readFile", at = @At("HEAD"), cancellable = true)
    private static void lezylight$serveVirtual(Path path, CallbackInfoReturnable<String> cir)
    {
        String virtual = PackPatcher.serveVirtual(path);

        if (virtual != null)
        {
            cir.setReturnValue(virtual);
        }
    }


    @Inject(method = "readFile", at = @At("RETURN"), cancellable = true)
    private static void lezylight$patchSource(Path path, CallbackInfoReturnable<String> cir)
    {
        String original = cir.getReturnValue();
        String patched = PackPatcher.transform(path, original);
        String current = patched != null ? patched : original;
        String dofPatched = bbs$patchCustomDofFocus(current);

        if (dofPatched != null && !dofPatched.equals(original))
        {
            cir.setReturnValue(dofPatched);
        }
        else if (patched != null && !patched.equals(original))
        {
            cir.setReturnValue(patched);
        }
    }


    private static String bbs$patchCustomDofFocus(String source)
    {
        if (source == null || !source.contains("vec2(DOF_FOCUS_X, DOF_FOCUS_Y)"))
        {
            return source;
        }

        String result = source;

        if (!result.contains("bbs_dofFocusX"))
        {
            if (result.contains("uniform float frameTime;"))
            {
                result = result.replace(
                    "uniform float frameTime;",
                    "uniform float frameTime;\nuniform float bbs_dofFocusX;\nuniform float bbs_dofFocusY;\nuniform float bbs_dofFocusActive;\nuniform float bbs_dofFocusSmooth;"
                );
            }
            else if (result.contains("#ifdef FSH"))
            {
                result = result.replace(
                    "#ifdef FSH",
                    "#ifdef FSH\nuniform float bbs_dofFocusX;\nuniform float bbs_dofFocusY;\nuniform float bbs_dofFocusActive;\nuniform float bbs_dofFocusSmooth;"
                );
            }
        }

        result = result.replace(
            "vec2(DOF_FOCUS_X, DOF_FOCUS_Y)",
            "(bbs_dofFocusActive > 0.5 ? vec2(bbs_dofFocusX, bbs_dofFocusY) : vec2(DOF_FOCUS_X, DOF_FOCUS_Y))"
        );

        result = result.replace(
            "float focusBlendFactor = exp2(-frameTime * 10.0 * DOF_FOCUS_SPEED);",
            "float focusBlendFactor = bbs_dofFocusSmooth >= 0.0 ? (bbs_dofFocusSmooth <= 0.0001 ? 0.0 : exp2(-frameTime / bbs_dofFocusSmooth)) : exp2(-frameTime * 10.0 * DOF_FOCUS_SPEED);"
        );

        return result;
    }
}
