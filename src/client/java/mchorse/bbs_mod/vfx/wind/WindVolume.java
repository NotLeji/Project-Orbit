package mchorse.bbs_mod.vfx.wind;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.lezylight.render.RenderPassHelper;
import mchorse.bbs_mod.vfx.blend.VfxForeignPass;
import mchorse.bbs_mod.vfx.quality.VfxQuality;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.Uniform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Screen-space volumetric ambient wind pass ({@code wind_volume} shader).
 */
public final class WindVolume
{
    public static ShaderProgram PROGRAM;

    private static final List<Entry> QUEUE = new ArrayList<>();
    private static final Matrix4f PROJ = new Matrix4f();

    private static ShaderProgram lastProgram;
    private static Uniform uInvProj;
    private static Uniform uOrigin;
    private static Uniform uUp;
    private static Uniform uTanU;
    private static Uniform uTanV;
    private static Uniform uReach;
    private static Uniform uHeight;
    private static Uniform uDensity;
    private static Uniform uDust;
    private static Uniform uScale;
    private static Uniform uSpeed;
    private static Uniform uWind;
    private static Uniform uTime;
    private static Uniform uColor;
    private static Uniform uMode;
    private static Uniform uCoreR;
    private static Uniform uFlare;
    private static Uniform uSteps;
    private static Uniform uAlphaOnly;

    private static Framebuffer scratch;
    private static Framebuffer scaledOut;
    private static int depthFbo = -1;
    private static int depthTex = -1;
    private static int handFbo = -1;
    private static int handTex = -1;
    private static int depthW;
    private static int depthH;
    private static boolean depthReady;


    private static void checkUniforms()
    {
        if (PROGRAM != lastProgram && PROGRAM != null)
        {
            lastProgram = PROGRAM;
            uInvProj = PROGRAM.getUniformOrDefault("uInvProj");
            uOrigin = PROGRAM.getUniformOrDefault("uOrigin");
            uUp = PROGRAM.getUniformOrDefault("uUp");
            uTanU = PROGRAM.getUniformOrDefault("uTanU");
            uTanV = PROGRAM.getUniformOrDefault("uTanV");
            uReach = PROGRAM.getUniformOrDefault("uReach");
            uHeight = PROGRAM.getUniformOrDefault("uHeight");
            uDensity = PROGRAM.getUniformOrDefault("uDensity");
            uDust = PROGRAM.getUniformOrDefault("uDust");
            uScale = PROGRAM.getUniformOrDefault("uScale");
            uSpeed = PROGRAM.getUniformOrDefault("uSpeed");
            uWind = PROGRAM.getUniformOrDefault("uWind");
            uTime = PROGRAM.getUniformOrDefault("uTime");
            uColor = PROGRAM.getUniformOrDefault("uColor");
            uMode = PROGRAM.getUniformOrDefault("uMode");
            uCoreR = PROGRAM.getUniformOrDefault("uCoreR");
            uFlare = PROGRAM.getUniformOrDefault("uFlare");
            uSteps = PROGRAM.getUniformOrDefault("uSteps");
            uAlphaOnly = PROGRAM.getUniformOrDefault("uAlphaOnly");
        }
    }


    public static void queue(Matrix4f mat, float reach, float height, float density, float dust, float scale, float speed,
        float windU, float windV, float st, float colR, float colG, float colB,
        float mode, float coreR, float flare)
    {
        if (VfxForeignPass.isActive())
        {
            return;
        }

        QUEUE.add(new Entry(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(mat), reach, height, density, dust, scale, speed, windU, windV,
            st, colR, colG, colB, mode, coreR, flare));
    }


    public static void captureDepth()
    {
        if (QUEUE.isEmpty())
        {
            return;
        }

        net.minecraft.client.gl.Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (main == null)
        {
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        ensureDepth(w, h);

        int boundFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int src = boundFbo != 0 ? boundFbo : main.fbo;

        RenderPassHelper.blitDepthTexture(src, depthFbo, depthTex, w, h);

        PROJ.set(RenderSystem.getProjectionMatrix());
        depthReady = true;
    }


    public static void render(net.minecraft.client.gl.Framebuffer main)
    {
        if (QUEUE.isEmpty())
        {
            return;
        }

        List<Entry> entries = new ArrayList<>(QUEUE);

        QUEUE.clear();

        boolean depth = depthReady;

        depthReady = false;

        if (PROGRAM == null || main == null || !depth)
        {
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        float renderScale = VfxQuality.getWindRenderScale();
        boolean useScaled = renderScale < 0.99F;
        int outW = useScaled ? Math.max(1, Math.round(w * renderScale)) : w;
        int outH = useScaled ? Math.max(1, Math.round(h * renderScale)) : h;

        ensureScratch(w, h);

        if (useScaled)
        {
            ensureScaledOut(outW, outH);
        }

        Matrix4f invProj = new Matrix4f(PROJ).invert();
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        RenderPassHelper.blitDepthTexture(main.fbo, handFbo, handTex, w, h);

        for (Entry e : entries)
        {
            if (!useScaled)
            {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scratch.id);
                GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

                main.beginWrite(true);
            }
            else
            {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, scaledOut.id);
                GlStateManager._viewport(0, 0, outW, outH);
                GL11.glClearColor(0F, 0F, 0F, 0F);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            }

            RenderSystem.colorMask(true, true, true, true);
            GL11.glColorMask(true, true, true, true);
            GlStateManager._disableScissorTest();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShaderTexture(0, scratch.getMainTexture().id);
            RenderSystem.setShaderTexture(1, depthTex);
            RenderSystem.setShaderTexture(2, handTex);
            RenderSystem.setShader(() -> PROGRAM);

            Vector3f origin = new Vector3f(e.mat.m30(), e.mat.m31(), e.mat.m32());
            Vector3f up = new Vector3f(e.mat.m10(), e.mat.m11(), e.mat.m12()).normalize();
            Vector3f tanU = new Vector3f(e.mat.m00(), e.mat.m01(), e.mat.m02()).normalize();
            Vector3f tanV = new Vector3f(e.mat.m20(), e.mat.m21(), e.mat.m22()).normalize();

            checkUniforms();
            if (uInvProj != null) uInvProj.set(invProj);
            if (uOrigin != null) uOrigin.set(origin.x, origin.y, origin.z);
            if (uUp != null) uUp.set(up.x, up.y, up.z);
            if (uTanU != null) uTanU.set(tanU.x, tanU.y, tanU.z);
            if (uTanV != null) uTanV.set(tanV.x, tanV.y, tanV.z);
            if (uReach != null) uReach.set(e.reach);
            if (uHeight != null) uHeight.set(e.height);
            if (uDensity != null) uDensity.set(e.density);
            if (uDust != null) uDust.set(e.dust);
            if (uScale != null) uScale.set(e.scale);
            if (uSpeed != null) uSpeed.set(e.speed);
            if (uWind != null) uWind.set(e.windU, e.windV);
            if (uTime != null) uTime.set(e.st);
            if (uColor != null) uColor.set(e.colR, e.colG, e.colB);
            if (uMode != null) uMode.set(e.mode);
            if (uCoreR != null) uCoreR.set(e.coreR);
            if (uFlare != null) uFlare.set(e.flare);
            if (uSteps != null) uSteps.set(VfxQuality.getWindSteps(e.mode > 0.5F));
            if (uAlphaOnly != null) uAlphaOnly.set(useScaled ? 1 : 0);

            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

            buffer.vertex(-1F, -1F, 0F).texture(0F, 0F);
            buffer.vertex(1F, -1F, 0F).texture(1F, 0F);
            buffer.vertex(1F, 1F, 0F).texture(1F, 1F);
            buffer.vertex(-1F, 1F, 0F).texture(0F, 1F);
            BufferRenderer.drawWithGlobalProgram(buffer.end());

            if (useScaled)
            {
                main.beginWrite(true);
                GlStateManager._viewport(0, 0, w, h);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                RenderSystem.setShaderTexture(0, scaledOut.getMainTexture().id);
                RenderSystem.setShader(net.minecraft.client.render.GameRenderer::getPositionTexProgram);
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                RenderSystem.backupProjectionMatrix();
                RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorter.BY_Z);

                Matrix4fStack mvStack = RenderSystem.getModelViewStack();

                mvStack.pushMatrix();
                mvStack.identity();
                RenderSystem.applyModelViewMatrix();

                BufferBuilder quad = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

                quad.vertex(-1F, -1F, 0F).texture(0F, 0F);
                quad.vertex(1F, -1F, 0F).texture(1F, 0F);
                quad.vertex(1F, 1F, 0F).texture(1F, 1F);
                quad.vertex(-1F, 1F, 0F).texture(0F, 1F);
                BufferRenderer.drawWithGlobalProgram(quad.end());

                mvStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }

        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }


    private static void ensureScratch(int w, int h)
    {
        if (scratch == null)
        {
            scratch = new Framebuffer();

            Texture color = new Texture();

            color.setSize(2, 2);
            color.setFilter(GL11.GL_LINEAR);
            color.setWrap(GL13.GL_CLAMP_TO_EDGE);

            scratch.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            scratch.unbind();
        }

        if (scratch.getMainTexture().width != w || scratch.getMainTexture().height != h)
        {
            scratch.resize(w, h);
        }
    }


    private static void ensureScaledOut(int w, int h)
    {
        if (scaledOut == null)
        {
            scaledOut = new Framebuffer();

            Texture color = new Texture();

            color.setSize(2, 2);
            color.setFilter(GL11.GL_LINEAR);
            color.setWrap(GL13.GL_CLAMP_TO_EDGE);

            scaledOut.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            scaledOut.unbind();
        }

        if (scaledOut.getMainTexture().width != w || scaledOut.getMainTexture().height != h)
        {
            scaledOut.resize(w, h);
        }
    }


    private static void ensureDepth(int w, int h)
    {
        if (depthFbo == -1)
        {
            depthFbo = GL30.glGenFramebuffers();
        }

        if (depthTex == -1)
        {
            depthTex = GlStateManager._genTexture();
        }

        if (handFbo == -1)
        {
            handFbo = GL30.glGenFramebuffers();
        }

        if (handTex == -1)
        {
            handTex = GlStateManager._genTexture();
        }

        if (depthW != w || depthH != h)
        {
            depthW = w;
            depthH = h;

            GlStateManager._bindTexture(depthTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
            GlStateManager._bindTexture(0);

            int prev = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, depthFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTex, 0);

            GlStateManager._bindTexture(handTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
            GlStateManager._bindTexture(0);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, handFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, handTex, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        }
    }


    private WindVolume()
    {}


    private record Entry(Matrix4f mat, float reach, float height, float density, float dust, float scale, float speed,
        float windU, float windV, float st, float colR, float colG, float colB,
        float mode, float coreR, float flare)
    {}
}
