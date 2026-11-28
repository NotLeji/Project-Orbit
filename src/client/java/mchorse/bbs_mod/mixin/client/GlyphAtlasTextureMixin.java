package mchorse.bbs_mod.mixin.client;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.font.GlyphAtlasTexture;
import net.minecraft.client.texture.AbstractTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Zero-initializes newly allocated glyph atlas textures.
 *
 * <p>Vanilla allocates glyph atlases with {@code TextureUtil.prepareImage(..., null)}, leaving
 * the 1-pixel gaps between slots as uninitialized VRAM. BBS's fractional-scale pixel-art text
 * shader samples a 2x2 neighborhood across glyph edges, so those gaps must be transparent zero.</p>
 */
@Mixin(GlyphAtlasTexture.class)
public abstract class GlyphAtlasTextureMixin extends AbstractTexture
{
    private static final int ATLAS_SIZE = 256;


    @Inject(method = "<init>", at = @At("TAIL"))
    private void bbs$clearAtlasPixels(CallbackInfo info)
    {
        ByteBuffer zeros = MemoryUtil.memCalloc(ATLAS_SIZE * ATLAS_SIZE * 4);

        try
        {
            GlStateManager._bindTexture(this.getGlId());
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, ATLAS_SIZE, ATLAS_SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, zeros);
        }
        finally
        {
            MemoryUtil.memFree(zeros);
        }
    }
}
