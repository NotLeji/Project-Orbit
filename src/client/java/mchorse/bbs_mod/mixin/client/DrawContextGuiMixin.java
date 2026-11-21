package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Insets packed GUI/mob-effect sprite atlas U/Vs slightly during POV overlay rendering so scaled
 * or fractionally positioned sprites do not sample neighboring atlas texels.
 */
@Mixin(DrawContext.class)
public class DrawContextGuiMixin
{
    @ModifyArgs(method = "drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V", at = @At("HEAD"))
    private void bbs$insetAtlasQuad(Args args)
    {
        this.insetQuadArgs(args);
    }


    @ModifyArgs(method = "drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFFFFFF)V", at = @At("HEAD"))
    private void bbs$insetTintedAtlasQuad(Args args)
    {
        this.insetQuadArgs(args);
    }


    private void insetQuadArgs(Args args)
    {
        if (!PovOverlayRenderer.isRenderingPov())
        {
            return;
        }

        Identifier texture = args.get(0);

        if (texture == null || !texture.getPath().startsWith("textures/atlas/"))
        {
            return;
        }

        float[] insetU = PovHudRenderer.insetAtlasUv(args.get(6), args.get(7));
        float[] insetV = PovHudRenderer.insetAtlasUv(args.get(8), args.get(9));

        args.set(6, insetU[0]);
        args.set(7, insetU[1]);
        args.set(8, insetV[0]);
        args.set(9, insetV[1]);
    }
}
