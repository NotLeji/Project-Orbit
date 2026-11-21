package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Insets packed GUI/mob-effect sprite atlas U/Vs slightly during POV overlay rendering so scaled
 * or fractionally positioned sprites do not sample neighboring atlas texels.
 */
@Mixin(DrawContext.class)
public abstract class DrawContextGuiMixin
{
    @Unique
    private boolean bbs$insetting;


    @Shadow
    abstract void drawTexturedQuad(Identifier texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2);


    @Shadow
    abstract void drawTexturedQuad(Identifier texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2, float red, float green, float blue, float alpha);


    @Inject(method = "drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$insetAtlasQuad(Identifier texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2, CallbackInfo info)
    {
        if (!this.shouldInset(texture))
        {
            return;
        }

        float[] insetU = PovHudRenderer.insetAtlasUv(u1, u2);
        float[] insetV = PovHudRenderer.insetAtlasUv(v1, v2);

        this.bbs$insetting = true;

        try
        {
            this.drawTexturedQuad(texture, x1, x2, y1, y2, z, insetU[0], insetU[1], insetV[0], insetV[1]);
        }
        finally
        {
            this.bbs$insetting = false;
        }

        info.cancel();
    }


    @Inject(method = "drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$insetTintedAtlasQuad(Identifier texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2,
        float red, float green, float blue, float alpha, CallbackInfo info)
    {
        if (!this.shouldInset(texture))
        {
            return;
        }

        float[] insetU = PovHudRenderer.insetAtlasUv(u1, u2);
        float[] insetV = PovHudRenderer.insetAtlasUv(v1, v2);

        this.bbs$insetting = true;

        try
        {
            this.drawTexturedQuad(texture, x1, x2, y1, y2, z, insetU[0], insetU[1], insetV[0], insetV[1], red, green, blue, alpha);
        }
        finally
        {
            this.bbs$insetting = false;
        }

        info.cancel();
    }


    @Unique
    private boolean shouldInset(Identifier texture)
    {
        return !this.bbs$insetting && PovOverlayRenderer.isRenderingPov() && texture != null && texture.getPath().startsWith("textures/atlas/");
    }
}
