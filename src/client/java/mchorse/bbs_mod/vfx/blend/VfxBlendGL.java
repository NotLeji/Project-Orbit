package mchorse.bbs_mod.vfx.blend;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.forms.vfx.BlendMode;
import org.lwjgl.opengl.GL14;

/**
 * Fixed-function GL blend state for whole-form blend modes.
 */
public final class VfxBlendGL
{
    private VfxBlendGL()
    {}


    public static boolean apply(int modeIndex, float factor)
    {
        BlendMode bm = BlendMode.byIndex(modeIndex);

        if (bm == BlendMode.NORMAL || !bm.fixedFunction || factor <= 0.004F)
        {
            return false;
        }

        RenderSystem.enableBlend();
        GL14.glBlendColor(0F, 0F, 0F, Math.min(1F, factor));

        switch (bm)
        {
            case ADD:
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.CONSTANT_ALPHA, GlStateManager.DstFactor.ONE, GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE);
                break;
            case SCREEN:
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.CONSTANT_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR, GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE);
                break;
            case MULTIPLY:
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.DST_COLOR, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE);
                break;
            case DARKEN:
                GlStateManager._blendEquation(GL14.GL_MIN);
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
                break;
            case LIGHTEN:
                GlStateManager._blendEquation(GL14.GL_MAX);
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
                break;
            default:
                break;
        }

        return true;
    }


    public static void resetEquation()
    {
        GlStateManager._blendEquation(GL14.GL_FUNC_ADD);
    }


    public static void applyActiveOrDefault()
    {
        if (!(VfxBlendState.active && apply(VfxBlendState.mode, VfxBlendState.factor)))
        {
            RenderSystem.defaultBlendFunc();
        }
    }
}
