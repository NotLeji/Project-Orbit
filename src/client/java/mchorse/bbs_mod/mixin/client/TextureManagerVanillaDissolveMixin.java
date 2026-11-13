package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.vfx.smear.AtlasDissolve;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Swaps the vanilla block atlas for a dissolve-holed variant during block form smears.
 */
@Mixin(TextureManager.class)
public abstract class TextureManagerVanillaDissolveMixin
{
    @Inject(method = "getTexture(Lnet/minecraft/util/Identifier;)Lnet/minecraft/client/texture/AbstractTexture;", at = @At("RETURN"), cancellable = true)
    private void dissolveBlockAtlas(Identifier id, CallbackInfoReturnable<AbstractTexture> cir)
    {
        if (!SmearRenderState.active || SmearRenderState.dissolve <= 0F
            || !PlayerScreenHandler.BLOCK_ATLAS_TEXTURE.equals(id))
        {
            return;
        }

        AbstractTexture original = cir.getReturnValue();
        AbstractTexture holed = AtlasDissolve.get(original, SmearRenderState.dissolve);

        if (holed != original)
        {
            cir.setReturnValue(holed);
        }
    }
}
