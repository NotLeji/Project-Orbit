package mchorse.bbs_mod.vfx.impact;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import com.mojang.logging.LogUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.vfx.VfxQuality;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Offscreen actor silhouette coverage pass for {@link mchorse.bbs_mod.camera.clips.screen.ImpactClip}.
 */
public final class ImpactSilhouette
{
    private static final Logger LOG = LogUtils.getLogger();

    public static volatile boolean replaying;

    private static Framebuffer fbo;
    private static int depthTex = -1;
    private static int depthW;
    private static int depthH;

    private record Cap(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model,
        Matrix4f world, int light, int color, float transition,
        Replay bridgeReplay, int bridgeTick, float bridgeTransition, int bridgeIndex)
    {}

    private static final List<Cap> LIST = new ArrayList<>();


    private ImpactSilhouette()
    {}


    public static void defer(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model,
        Matrix4f world, int light, int color, float transition)
    {
        boolean bridged = SmearReplayState.has(entity);

        LIST.add(new Cap(renderer, form, entity, proj, model, world, light, color, transition,
            bridged ? SmearReplayState.replay : null,
            bridged ? SmearReplayState.baseTick : 0,
            bridged ? SmearReplayState.transition : 0F,
            bridged ? SmearReplayState.replayIndex : -1));
    }


    public static int textureId()
    {
        return fbo != null ? fbo.getMainTexture().id : -1;
    }


    public static boolean ready()
    {
        return fbo != null;
    }


    public static void render()
    {
        net.minecraft.client.gl.Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (main == null)
        {
            LIST.clear();
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        if (w <= 0 || h <= 0)
        {
            LIST.clear();
            return;
        }

        float silScale = VfxQuality.getSilhouetteScale();
        int rw = Math.max(1, Math.round(w * silScale));
        int rh = Math.max(1, Math.round(h * silScale));

        ensureFbo(rw, rh);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        fbo.bind();
        GL11.glViewport(0, 0, rw, rh);

        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        GlStateManager._disableScissorTest();
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        replaying = true;

        boolean prevIris = BBSRendering.isIrisRaw();

        BBSRendering.setIrisRaw(false);

        boolean wasQueueActive = FormTranslucentQueue.suspend();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        try
        {
            for (Cap c : LIST)
            {
                RenderSystem.setProjectionMatrix(c.proj, VertexSorter.BY_DISTANCE);
                modelView.pushMatrix();
                modelView.identity();
                RenderSystem.applyModelViewMatrix();

                try
                {
                    MatrixStack stack = new MatrixStack();

                    stack.multiplyPositionMatrix(c.model);

                    MatrixStack world = new MatrixStack();

                    if (c.world != null)
                    {
                        world.multiplyPositionMatrix(c.world);
                    }

                    FormRenderingContext ctx = new FormRenderingContext();

                    ctx.type = FormRenderType.ENTITY;
                    ctx.entity = c.entity;
                    ctx.stack = stack;
                    ctx.world = world;
                    ctx.light = c.light;
                    ctx.overlay = OverlayTexture.DEFAULT_UV;
                    ctx.color = c.color;
                    ctx.transition = c.transition;
                    ctx.stencilMap = null;

                    if (c.bridgeReplay != null)
                    {
                        SmearReplayState.begin(c.bridgeReplay, c.entity, c.bridgeTick, c.bridgeTransition, c.bridgeIndex);
                    }

                    FormUtilsClient.render(c.form, ctx);
                }
                catch (Throwable e)
                {
                    LOG.error("[bbs] offscreen silhouette replay threw", e);
                }
                finally
                {
                    SmearReplayState.end();
                    SmearRenderState.end();
                    SmearRenderState.linesPending = false;
                    modelView.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            }
        }
        finally
        {
            FormTranslucentQueue.restore(wasQueueActive);
            replaying = false;
            BBSRendering.setIrisRaw(prevIris);

            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_DISTANCE);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL11.glViewport(0, 0, w, h);

            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            LIST.clear();
        }
    }


    private static void ensureFbo(int w, int h)
    {
        if (fbo == null)
        {
            fbo = new Framebuffer();

            Texture color = new Texture();

            color.setSize(2, 2);
            color.setFilter(GL11.GL_NEAREST);
            color.setWrap(GL13.GL_CLAMP_TO_EDGE);

            fbo.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            fbo.unbind();
        }

        if (fbo.getMainTexture().width != w || fbo.getMainTexture().height != h)
        {
            fbo.resize(w, h);
        }

        ensureDepth(w, h);
    }


    private static void ensureDepth(int w, int h)
    {
        if (depthTex == -1)
        {
            depthTex = GlStateManager._genTexture();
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

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo.id);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTex, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        }
    }
}
