package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.lezylight.render.CategoryMask;
import mchorse.bbs_mod.lezylight.render.CharacterMask;
import mchorse.bbs_mod.lezylight.shadow.ShadowAtlas;
import net.irisshaders.iris.gl.program.ProgramSamplers;
import net.irisshaders.iris.gl.texture.TextureType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Registers LezyLight shadow atlas and character/group mask samplers on Iris shader programs.
 */
@Mixin(value = ProgramSamplers.Builder.class, remap = false)
public abstract class IrisSamplersMixin
{
    @Inject(method = "build", at = @At("HEAD"))
    private void lezylight$addSamplers(CallbackInfoReturnable<ProgramSamplers> cir)
    {
        try
        {
            ProgramSamplers.Builder self = (ProgramSamplers.Builder) (Object) this;

            self.addDynamicSampler(TextureType.TEXTURE_2D,
                () -> Math.max(ShadowAtlas.getTexture(), 0), null, "lezyShadowAtlas");
            self.addDynamicSampler(TextureType.TEXTURE_2D,
                () -> Math.max(ShadowAtlas.getColorTexture(), 0), null, "lezyShadowColor");
            self.addDynamicSampler(TextureType.TEXTURE_2D,
                () -> Math.max(CharacterMask.getDepthTexture(), 0), null, "lezyCharMask");
            self.addDynamicSampler(TextureType.TEXTURE_2D,
                () -> Math.max(CategoryMask.getColorTexture(), 0), null, "lezyGroupTex");
        }
        catch (Throwable ignored)
        {}
    }
}
