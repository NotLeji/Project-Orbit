package mchorse.bbs_mod.vfx.blend;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import com.mojang.logging.LogUtils;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.vfx.VfxForeignPass;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.ARBDrawBuffersBlend;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL40;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Weighted-Blended Order-Independent Transparency (McGuire and Bavoil 2013) for VFX layers.
 */
public final class VfxOIT
{
    private static final Logger LOG = LogUtils.getLogger();

    private static ShaderProgram accum;
    private static ShaderProgram composite;
    private static boolean buildTried;

    private static int fbo = -1;
    private static int accumTex = -1;
    private static int revealTex = -1;
    private static int depthTex = -1;
    private static int w;
    private static int h;

    private static final List<Runnable> QUEUE = new ArrayList<>();
    private static final Matrix4f PROJ = new Matrix4f();
    private static boolean depthReady;
    private static boolean lastFrameHadWork;


    private VfxOIT()
    {}


    public static boolean available()
    {
        ensureBuilt();

        return accum != null && composite != null
            && (GL.getCapabilities().OpenGL40 || GL.getCapabilities().GL_ARB_draw_buffers_blend);
    }


    public static void queue(Runnable emitter)
    {
        if (VfxForeignPass.isActive())
        {
            return;
        }

        QUEUE.add(emitter);
    }


    public static boolean hasQueued()
    {
        return !QUEUE.isEmpty();
    }


    private static void ensureBuilt()
    {
        if (buildTried)
        {
            return;
        }

        buildTried = true;

        try
        {
            accum = new ShaderProgram(factory(), "oit_accum", VertexFormats.POSITION_TEXTURE_COLOR);
            composite = new ShaderProgram(factory(), "oit_composite", VertexFormats.POSITION_TEXTURE);
        }
        catch (Exception e)
        {
            LOG.error("[oit] shader build failed", e);
        }
    }


    private static ResourceFactory factory()
    {
        return (id) ->
        {
            ResourceFactory manager = MinecraftClient.getInstance().getResourceManager();

            if (id.getPath().contains("/core/"))
            {
                return manager.getResource(Identifier.of(BBSMod.MOD_ID, id.getPath()));
            }

            return manager.getResource(id);
        };
    }


    public static void captureDepth(WorldRenderContext ctx)
    {
        if (!available() || (QUEUE.isEmpty() && !lastFrameHadWork))
        {
            return;
        }

        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (main == null)
        {
            return;
        }

        int mw = main.textureWidth;
        int mh = main.textureHeight;

        if (mw <= 0 || mh <= 0)
        {
            return;
        }

        ensure(mw, mh);

        int bound = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int src = bound != 0 ? bound : main.fbo;

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, src);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
        GL30.glBlitFramebuffer(0, 0, mw, mh, 0, 0, mw, mh, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, bound);

        PROJ.set(RenderSystem.getProjectionMatrix());
        depthReady = true;
    }


    public static void render(Framebuffer main)
    {
        if (QUEUE.isEmpty())
        {
            lastFrameHadWork = false;
            return;
        }

        lastFrameHadWork = true;

        List<Runnable> emitters = new ArrayList<>(QUEUE);

        QUEUE.clear();

        boolean depth = depthReady;

        depthReady = false;

        if (!available() || main == null || !depth)
        {
            return;
        }

        int mw = main.textureWidth;
        int mh = main.textureHeight;

        if (mw <= 0 || mh <= 0)
        {
            return;
        }

        ensure(mw, mh);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glDrawBuffers(new int[] {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1});
        GL11.glViewport(0, 0, mw, mh);

        RenderSystem.colorMask(true, true, true, true);
        GL30.glClearBufferfv(GL11.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
        GL30.glClearBufferfv(GL11.GL_COLOR, 1, new float[] {1F, 1F, 1F, 1F});

        RenderSystem.enableBlend();

        if (GL.getCapabilities().OpenGL40)
        {
            GL40.glBlendFunci(0, GL11.GL_ONE, GL11.GL_ONE);
            GL40.glBlendFunci(1, GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
        else
        {
            ARBDrawBuffersBlend.glBlendFunciARB(0, GL11.GL_ONE, GL11.GL_ONE);
            ARBDrawBuffersBlend.glBlendFunciARB(1, GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        RenderSystem.setProjectionMatrix(PROJ, VertexSorter.BY_DISTANCE);

        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(() -> accum);

        for (Runnable emitter : emitters)
        {
            emitter.run();
        }

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_DISTANCE);

        main.beginWrite(false);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_SRC_ALPHA);
        RenderSystem.setShaderTexture(0, accumTex);
        RenderSystem.setShaderTexture(1, revealTex);
        RenderSystem.setShader(() -> composite);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

        buffer.vertex(-1F, -1F, 0F).texture(0F, 0F);
        buffer.vertex(1F, -1F, 0F).texture(1F, 0F);
        buffer.vertex(1F, 1F, 0F).texture(1F, 1F);
        buffer.vertex(-1F, 1F, 0F).texture(0F, 1F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }


    private static void ensure(int nw, int nh)
    {
        if (fbo == -1)
        {
            fbo = GL30.glGenFramebuffers();
            accumTex = GlStateManager._genTexture();
            revealTex = GlStateManager._genTexture();
            depthTex = GlStateManager._genTexture();
        }

        if (w == nw && h == nh)
        {
            return;
        }

        w = nw;
        h = nh;

        tex(accumTex, GL30.GL_RGBA16F, GL11.GL_RGBA, GL11.GL_FLOAT, nw, nh);
        tex(revealTex, GL30.GL_RGBA16F, GL11.GL_RGBA, GL11.GL_FLOAT, nw, nh);

        GlStateManager._bindTexture(depthTex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, nw, nh, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._bindTexture(0);

        int prev = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, accumTex, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GL11.GL_TEXTURE_2D, revealTex, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTex, 0);

        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);

        if (status != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            LOG.error("[oit] framebuffer incomplete: {}", status);
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
    }


    private static void tex(int id, int internal, int format, int type, int nw, int nh)
    {
        GlStateManager._bindTexture(id);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, nw, nh, 0, format, type, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
        GlStateManager._bindTexture(0);
    }
}
