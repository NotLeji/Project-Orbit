package mchorse.bbs_mod.forms.renderers;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.lezylight.render.RenderPassHelper;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/**
 * 3D renderer for {@link CensorForm}: draws mosaic/pixelate, blur, or solid censor bars in 3D space.
 */
public class CensorFormRenderer extends FormRenderer<CensorForm>
{
    private static SimpleFramebuffer screenCopy;


    private static int copyActiveColorBuffer(Framebuffer main)
    {
        if (main == null || main.textureWidth <= 0 || main.textureHeight <= 0)
        {
            return -1;
        }

        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        int source = prevDraw != 0 ? prevDraw : main.fbo;

        screenCopy = RenderPassHelper.ensureFramebuffer(screenCopy, main.textureWidth, main.textureHeight);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, screenCopy.fbo);
        GL30.glBlitFramebuffer(
            0, 0, main.textureWidth, main.textureHeight,
            0, 0, screenCopy.textureWidth, screenCopy.textureHeight,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST
        );
        RenderPassHelper.restoreFramebuffer(prevDraw, prevRead, main, prevViewport);
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);

        return screenCopy.getColorAttachment();
    }


    public CensorFormRenderer(CensorForm form)
    {
        super(form);
    }


    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int mode = this.form.mode.get();
        int w = x2 - x1;
        int h = y2 - y1;

        if (mode == CensorForm.MODE_TEXTURE)
        {
            Texture custom = this.resolveCustomTexture();

            if (custom != null && custom.width > 0 && custom.height > 0)
            {
                float boxW = w - 8;
                float boxH = h - 8;
                float aspect = (float) custom.width / (float) custom.height;
                float drawW = aspect >= 1F ? boxW : boxH * aspect;
                float drawH = aspect >= 1F ? boxW / aspect : boxH;
                float dx = x1 + (w - drawW) * 0.5F;
                float dy = y1 + (h - drawH) * 0.5F;

                context.batcher.texturedBox(custom, Colors.WHITE, dx, dy, drawW, drawH, 0, 0, custom.width, custom.height, custom.width, custom.height);

                return;
            }
        }

        if (mode == CensorForm.MODE_BAR)
        {
            int barH = Math.max(6, h / 3);
            int barY = y1 + (h - barH) / 2;

            context.batcher.box(x1 + 4, barY, x2 - 4, barY + barH, this.form.color.get().getARGBColor());

            return;
        }

        int cells = mode == CensorForm.MODE_BLUR ? 3 : 4;
        int cellW = Math.max(2, (w - 8) / cells);
        int cellH = Math.max(2, (h - 8) / cells);
        int startX = x1 + (w - cellW * cells) / 2;
        int startY = y1 + (h - cellH * cells) / 2;

        for (int cy = 0; cy < cells; cy++)
        {
            for (int cx = 0; cx < cells; cx++)
            {
                int shade = ((cx + cy) % 2 == 0) ? 0xFF444444 : 0xFF888888;

                if (mode == CensorForm.MODE_BLUR)
                {
                    shade = ((cx + cy) % 2 == 0) ? 0xAA666666 : 0xAA888888;
                }

                context.batcher.box(
                    startX + cx * cellW,
                    startY + cy * cellH,
                    startX + (cx + 1) * cellW,
                    startY + (cy + 1) * cellH,
                    shade
                );
            }
        }
    }


    @Override
    public void render3D(FormRenderingContext context)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        context.stack.push();

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(context.stack);
        }

        float camOffset = this.form.cameraOffset.get();

        if (camOffset != 0F)
        {
            context.stack.translate(0F, 0F, camOffset);
        }

        float hw = Math.max(0.025F, this.form.width.get() * 0.5F);
        float hh = Math.max(0.025F, this.form.height.get() * 0.5F);
        Texture customTex = this.resolveCustomTexture();

        if (customTex != null && customTex.width > 0 && customTex.height > 0)
        {
            float aspect = (float) customTex.width / (float) customTex.height;

            if (aspect >= 1F)
            {
                hh /= aspect;
            }
            else
            {
                hw *= aspect;
            }
        }
        Matrix4f matrix = context.stack.peek().getPositionMatrix();
        boolean alwaysOnTop = this.form.alwaysOnTop.get() && !context.isPicking();

        RenderSystem.disableCull();

        if (alwaysOnTop)
        {
            RenderSystem.disableDepthTest();
        }
        else
        {
            RenderSystem.enableDepthTest();
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (context.isPicking())
        {
            this.renderPickingQuad(context, matrix, hw, hh);
        }
        else
        {
            this.renderCensorQuad(context, matrix, hw, hh);
        }

        if (alwaysOnTop)
        {
            RenderSystem.enableDepthTest();
        }

        RenderSystem.enableCull();
        context.stack.pop();
    }


    private void renderPickingQuad(FormRenderingContext context, Matrix4f matrix, float hw, float hh)
    {
        ShaderProgram picker = BBSShaders.getPickerModelsProgram();

        this.setupTarget(context, picker);
        RenderSystem.setShader(BBSShaders::getPickerModelsProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        builder.vertex(matrix, -hw, -hh, 0F).color(1F, 1F, 1F, 1F).texture(0F, 0F).overlay(0).light(0).normal(0F, 0F, 1F);
        builder.vertex(matrix, hw, -hh, 0F).color(1F, 1F, 1F, 1F).texture(1F, 0F).overlay(0).light(0).normal(0F, 0F, 1F);
        builder.vertex(matrix, hw, hh, 0F).color(1F, 1F, 1F, 1F).texture(1F, 1F).overlay(0).light(0).normal(0F, 0F, 1F);
        builder.vertex(matrix, -hw, -hh, 0F).color(1F, 1F, 1F, 1F).texture(0F, 0F).overlay(0).light(0).normal(0F, 0F, 1F);
        builder.vertex(matrix, hw, hh, 0F).color(1F, 1F, 1F, 1F).texture(1F, 1F).overlay(0).light(0).normal(0F, 0F, 1F);
        builder.vertex(matrix, -hw, hh, 0F).color(1F, 1F, 1F, 1F).texture(0F, 1F).overlay(0).light(0).normal(0F, 0F, 1F);

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private void renderCensorQuad(FormRenderingContext context, Matrix4f matrix, float hw, float hh)
    {
        ShaderProgram program = BBSShaders.getCensorProgram();
        int mode = this.form.mode.get();
        int shape = this.form.shape.get();
        float strength = this.form.strength.get();
        Color color = this.form.color.get().copy();

        color.mul(context.color);

        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        int fbW = main != null ? Math.max(1, main.textureWidth) : 1;
        int fbH = main != null ? Math.max(1, main.textureHeight) : 1;
        int colorTex = -1;
        Texture customTex = this.resolveCustomTexture();
        boolean needsScreen = mode == CensorForm.MODE_PIXELATE || mode == CensorForm.MODE_BLUR;

        if (program != null && needsScreen)
        {
            colorTex = copyActiveColorBuffer(main);
        }

        if (program != null && (!needsScreen || colorTex > 0))
        {
            GlUniform screenSize = program.getUniform("ScreenSize");
            GlUniform censorParams = program.getUniform("CensorParams");

            if (screenSize != null)
            {
                screenSize.set((float) fbW, (float) fbH);
            }

            if (censorParams != null)
            {
                censorParams.set((float) mode, (float) shape, strength, customTex != null ? 1F : 0F);
            }

            if (colorTex > 0)
            {
                GL33.glBindSampler(0, 0);
                RenderSystem.setShaderTexture(0, colorTex);
            }

            int sampler1Tex = customTex != null ? customTex.id : (colorTex > 0 ? colorTex : 0);

            if (sampler1Tex > 0)
            {
                GL33.glBindSampler(1, 0);
                RenderSystem.setShaderTexture(1, sampler1Tex);
            }

            RenderSystem.setShader(() -> program);

            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
            int argb = (mode == CensorForm.MODE_BAR || mode == CensorForm.MODE_TEXTURE)
                ? (mode == CensorForm.MODE_TEXTURE && customTex != null ? Colors.setA(Colors.WHITE, color.a) : color.getARGBColor())
                : Colors.setA(Colors.WHITE, color.a);

            builder.vertex(matrix, -hw, -hh, 0F).texture(0F, 0F).color(argb);
            builder.vertex(matrix, hw, -hh, 0F).texture(1F, 0F).color(argb);
            builder.vertex(matrix, hw, hh, 0F).texture(1F, 1F).color(argb);
            builder.vertex(matrix, -hw, -hh, 0F).texture(0F, 0F).color(argb);
            builder.vertex(matrix, hw, hh, 0F).texture(1F, 1F).color(argb);
            builder.vertex(matrix, -hw, hh, 0F).texture(0F, 1F).color(argb);

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }
        else
        {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);

            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

            builder.vertex(matrix, -hw, -hh, 0F).color(color.r, color.g, color.b, color.a);
            builder.vertex(matrix, hw, -hh, 0F).color(color.r, color.g, color.b, color.a);
            builder.vertex(matrix, hw, hh, 0F).color(color.r, color.g, color.b, color.a);
            builder.vertex(matrix, -hw, -hh, 0F).color(color.r, color.g, color.b, color.a);
            builder.vertex(matrix, hw, hh, 0F).color(color.r, color.g, color.b, color.a);
            builder.vertex(matrix, -hw, hh, 0F).color(color.r, color.g, color.b, color.a);

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }
    }


    private Texture resolveCustomTexture()
    {
        Link link = this.form.texture.get();

        if (link == null || !BBSModClient.getTextures().has(link))
        {
            return null;
        }

        Texture tex = BBSModClient.getTextures().getTexture(link);

        return tex == BBSModClient.getTextures().getError() ? null : tex;
    }
}
