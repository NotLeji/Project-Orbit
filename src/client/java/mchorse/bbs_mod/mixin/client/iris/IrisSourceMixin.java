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

        if (patched != null && !patched.equals(original))
        {
            cir.setReturnValue(patched);
        }
    }
}
