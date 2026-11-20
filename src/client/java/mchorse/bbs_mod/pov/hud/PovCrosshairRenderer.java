package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Renders the inverted-blend {@code 15x15} POV crosshair at viewport center when permitted by perspective and overlays.
 */
public class PovCrosshairRenderer
{
    public static final int SIZE = 15;
    private static final Identifier CROSSHAIR_TEXTURE = Identifier.ofVanilla("hud/crosshair");


    /**
     * Returns whether the POV crosshair should draw under the given visibility and overlay gates.
     */
    public static boolean shouldRender(boolean hudVisible, boolean crosshairVisible, boolean firstPerson, boolean guiActive, boolean menuBlocksCrosshair)
    {
        return hudVisible && crosshairVisible && firstPerson && !guiActive && !menuBlocksCrosshair;
    }


    /**
     * Draws the centered {@code 15x15} crosshair using vanilla's inverted destination-color blend.
     */
    public static void render(DrawContext drawContext, int originX, int originY, int width, int height)
    {
        int x = originX + (width - SIZE) / 2;
        int y = originY + (height - SIZE) / 2;

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            GlStateManager.SrcFactor.ONE_MINUS_DST_COLOR,
            GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR,
            GlStateManager.SrcFactor.ONE,
            GlStateManager.DstFactor.ZERO
        );
        drawContext.drawGuiTexture(CROSSHAIR_TEXTURE, x, y, SIZE, SIZE);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
