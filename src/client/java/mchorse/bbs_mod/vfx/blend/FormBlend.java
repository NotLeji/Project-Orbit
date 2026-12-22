package mchorse.bbs_mod.vfx.blend;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.vfx.forms.BlendMode;
import mchorse.bbs_mod.vfx.forms.IBlendBone;
import mchorse.bbs_mod.vfx.forms.ValueBlendPose;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Post-composite blend pass supporting shader-only blend modes (Overlay, Soft Light, Color Dodge,
 * Difference, Exclusion) and all blend modes under Iris shaderpacks, plus per-bone blend isolation.
 */
public final class FormBlend
{
    private static final Logger LOG = LoggerFactory.getLogger("bbs");
    private static final List<Deferred> LIST = new ArrayList<>();
    private static final List<PerBone> PER_BONE = new ArrayList<>();

    public static volatile boolean replaying;

    private static ShaderProgram program;
    private static boolean buildTried;

    private static Framebuffer formFbo;
    private static int depthTex = -1;
    private static int depthW;
    private static int depthH;

    private static Framebuffer sceneCopy;
    private static int sceneDepthTex = -1;
    private static int sceneDepthFbo = -1;
    private static int sceneDepthW;
    private static int sceneDepthH;
    private static boolean depthReady;
    private static long lastReplayErrorLog;


    /** Returns true if the caller should cancel the in-world draw because it was deferred. */
    public static boolean beginFormRender(Form form, FormRenderingContext context)
    {
        if (replaying || ImpactSilhouette.replaying || form == null || FormUtilsClient.getCurrentForm() != null)
        {
            return false;
        }

        if (context.isPicking() || context.stencilMap != null || BBSRendering.isIrisShadowPass())
        {
            return false;
        }

        Pose pose = form.get("blend") instanceof ValueBlendPose vp ? vp.get() : null;
        int mode = 0;
        float factor = 1F;
        PoseTransform wp = pose != null ? pose.transforms.get(IBlendBone.WHOLE_BONE) : null;

        if (wp != null)
        {
            mode = ((IBlendBone) wp).vfxBlendMode();
            factor = ((IBlendBone) wp).vfxBlendFactor();
        }

        if (mode != BlendMode.NORMAL.ordinal() && factor > 0.004F)
        {
            boolean shaderMode = !BlendMode.byIndex(mode).fixedFunction;

            if (shaderMode || BBSRendering.isIrisShadersEnabled())
            {
                FormRenderer renderer = FormUtilsClient.getRenderer(form);

                if (renderer != null)
                {
                    LIST.add(new Deferred(renderer, form, context.entity,
                        new Matrix4f(RenderSystem.getProjectionMatrix()),
                        new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.stack.peek().getPositionMatrix()),
                        context.world != null ? new Matrix4f(context.world.peek().getPositionMatrix()) : null,
                        context.light, context.color, context.transition, mode, factor));

                    return true;
                }
            }
            else
            {
                BlendState.begin(mode, factor);
            }

            return false;
        }

        if (form instanceof ModelForm)
        {
            setupPerBone(form, pose, context);
        }

        return false;
    }


    public static void endFormRender()
    {
        if (replaying || ImpactSilhouette.replaying || FormUtilsClient.getCurrentForm() != null)
        {
            return;
        }

        BlendBoneState.end();

        if (BlendState.active)
        {
            GlStateManager._blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.defaultBlendFunc();
            BlendState.end();
        }
    }


    private static void setupPerBone(Form form, Pose pose, FormRenderingContext context)
    {
        if (pose == null)
        {
            return;
        }

        Map<Long, Group> groups = new HashMap<>();
        Set<String> blended = new HashSet<>();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            if (entry.getKey().equals(IBlendBone.WHOLE_BONE))
            {
                continue;
            }

            IBlendBone bone = entry.getValue();
            int mode = bone.vfxBlendMode();
            float factor = bone.vfxBlendFactor();

            if (mode == BlendMode.NORMAL.ordinal() || factor <= 0.004F)
            {
                continue;
            }

            blended.add(entry.getKey());
            long key = ((long) mode << 32) | Float.floatToIntBits(factor);
            Group group = groups.computeIfAbsent(key, (k) -> new Group(mode, factor, new HashSet<>()));

            group.bones().add(entry.getKey());
        }

        if (blended.isEmpty())
        {
            return;
        }

        FormRenderer renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return;
        }

        BlendBoneState.begin(blended);
        PER_BONE.add(new PerBone(renderer, form, context.entity,
            new Matrix4f(RenderSystem.getProjectionMatrix()),
            new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.stack.peek().getPositionMatrix()),
            context.world != null ? new Matrix4f(context.world.peek().getPositionMatrix()) : null,
            context.light, context.color, context.transition,
            FormUtilsClient.getBones(form), new ArrayList<>(groups.values())));
    }


    public static boolean hasWork()
    {
        return !LIST.isEmpty() || !PER_BONE.isEmpty();
    }


    public static void captureDepth()
    {
        if (!hasWork())
        {
            return;
        }

        net.minecraft.client.gl.Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (main == null || main.textureWidth <= 0 || main.textureHeight <= 0)
        {
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        ensureSceneDepth(w, h);

        int boundFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int srcFbo = boundFbo != 0 ? boundFbo : main.fbo;

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, srcFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneDepthFbo);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, boundFbo);

        depthReady = true;
    }


    public static void render(net.minecraft.client.gl.Framebuffer main)
    {
        if (!hasWork())
        {
            return;
        }

        if (program == null && !buildTried)
        {
            buildTried = true;
            build();
        }

        if (program == null || main == null || main.textureWidth <= 0 || main.textureHeight <= 0)
        {
            LIST.clear();
            PER_BONE.clear();

            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        ensureFbos(w, h);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        for (Deferred d : LIST)
        {
            renderForm(d, w, h);
            composite(d, main, w, h, prevDraw, prevRead);
        }

        for (PerBone pb : PER_BONE)
        {
            for (Group g : pb.groups)
            {
                Set<String> hide = new HashSet<>(pb.allBones);

                hide.removeAll(g.bones);
                BlendBoneState.begin(hide);

                Deferred d = new Deferred(pb.renderer, pb.form, pb.entity, pb.proj, pb.model, pb.world,
                    pb.light, pb.color, pb.transition, g.mode, g.factor);

                try
                {
                    renderForm(d, w, h);
                    composite(d, main, w, h, prevDraw, prevRead);
                }
                finally
                {
                    BlendBoneState.end();
                }
            }
        }

        RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_DISTANCE);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        LIST.clear();
        PER_BONE.clear();
        depthReady = false;
    }


    private static void build()
    {
        try
        {
            program = new ShaderProgram(
                BBSShaders.createProxyFactory(MinecraftClient.getInstance().getResourceManager()),
                "form_blend",
                VertexFormats.POSITION_TEXTURE);
        }
        catch (Exception e)
        {
            LOG.error("[form-blend] shader program build failed", e);
        }
    }


    private static void renderForm(Deferred d, int w, int h)
    {
        if (depthReady)
        {
            int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sceneDepthFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, formFbo.id);
            GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        }

        formFbo.bind();
        GL11.glViewport(0, 0, w, h);

        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        GlStateManager._disableScissorTest();
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        GL11.glClear(depthReady ? GL11.GL_COLOR_BUFFER_BIT : (GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT));

        RenderSystem.setProjectionMatrix(d.proj, VertexSorter.BY_DISTANCE);
        Matrix4fStack mv = RenderSystem.getModelViewStack();

        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        replaying = true;
        boolean prevIris = BBSRendering.isIris();

        BBSRendering.setIris(false);

        try
        {
            MatrixStack stack = new MatrixStack();
            stack.multiplyPositionMatrix(d.model);

            MatrixStack world = new MatrixStack();

            if (d.world != null)
            {
                world.multiplyPositionMatrix(d.world);
            }

            FormRenderingContext ctx = new FormRenderingContext();

            ctx.type = FormRenderType.ENTITY;
            ctx.entity = d.entity;
            ctx.stack = stack;
            ctx.world = world;
            ctx.light = d.light;
            ctx.overlay = OverlayTexture.DEFAULT_UV;
            ctx.color = d.color;
            ctx.transition = d.transition;
            ctx.stencilMap = null;

            d.renderer.render(ctx);
        }
        catch (Throwable e)
        {
            logReplayError("blend", e);
        }
        finally
        {
            SmearReplayState.end();
            SmearRenderState.end();
            SmearRenderState.linesPending = false;
            replaying = false;
            BBSRendering.setIris(prevIris);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }


    private static void logReplayError(String where, Throwable e)
    {
        long now = System.currentTimeMillis();

        if (now - lastReplayErrorLog > 1000L)
        {
            lastReplayErrorLog = now;
            LOG.error("[vfx] offscreen {} replay threw", where, e);
        }
    }


    private static void composite(Deferred d, net.minecraft.client.gl.Framebuffer main, int w, int h, int prevDraw, int prevRead)
    {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneCopy.id);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        main.beginWrite(true);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> program);
        RenderSystem.setShaderTexture(0, formFbo.getMainTexture().id);
        RenderSystem.setShaderTexture(1, sceneCopy.getMainTexture().id);

        program.getUniformOrDefault("BlendMode").set(d.mode);
        program.getUniformOrDefault("Factor").set(d.factor);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

        buffer.vertex(-1F, -1F, 0F).texture(0F, 0F);
        buffer.vertex(1F, -1F, 0F).texture(1F, 0F);
        buffer.vertex(1F, 1F, 0F).texture(1F, 1F);
        buffer.vertex(-1F, 1F, 0F).texture(0F, 1F);
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }


    private static void ensureFbos(int w, int h)
    {
        if (formFbo == null)
        {
            formFbo = createColorFbo();
        }

        if (formFbo.getMainTexture().width != w || formFbo.getMainTexture().height != h)
        {
            formFbo.resize(w, h);
        }

        ensureDepthAttachment(formFbo.id, w, h, false);

        if (sceneCopy == null)
        {
            sceneCopy = createColorFbo();
        }

        if (sceneCopy.getMainTexture().width != w || sceneCopy.getMainTexture().height != h)
        {
            sceneCopy.resize(w, h);
        }
    }


    private static Framebuffer createColorFbo()
    {
        Framebuffer fb = new Framebuffer();
        Texture color = new Texture();

        color.setSize(2, 2);
        color.setFilter(GL11.GL_NEAREST);
        color.setWrap(GL13.GL_CLAMP_TO_EDGE);

        fb.attach(color, GL30.GL_COLOR_ATTACHMENT0);
        fb.unbind();

        return fb;
    }


    private static void ensureSceneDepth(int w, int h)
    {
        if (sceneDepthFbo == -1)
        {
            sceneDepthFbo = GL30.glGenFramebuffers();
        }

        ensureDepthAttachment(sceneDepthFbo, w, h, true);
    }


    private static void ensureDepthAttachment(int fboId, int w, int h, boolean scene)
    {
        int tex = scene ? sceneDepthTex : depthTex;
        int tw = scene ? sceneDepthW : depthW;
        int th = scene ? sceneDepthH : depthH;

        if (tex == -1)
        {
            tex = GlStateManager._genTexture();
        }

        if (tw != w || th != h)
        {
            GlStateManager._bindTexture(tex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
            GlStateManager._bindTexture(0);

            int prev = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboId);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, tex, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);

            if (scene)
            {
                sceneDepthTex = tex;
                sceneDepthW = w;
                sceneDepthH = h;
            }
            else
            {
                depthTex = tex;
                depthW = w;
                depthH = h;
            }
        }
    }


    private FormBlend()
    {}


    public record Group(int mode, float factor, Set<String> bones)
    {}


    private record Deferred(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model,
        Matrix4f world, int light, int color, float transition, int mode, float factor)
    {}


    private record PerBone(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model,
        Matrix4f world, int light, int color, float transition, List<String> allBones, List<Group> groups)
    {}
}
