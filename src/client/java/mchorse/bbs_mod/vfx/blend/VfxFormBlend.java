package mchorse.bbs_mod.vfx.blend;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import com.mojang.logging.LogUtils;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Offscreen form-blend compositing for shader-only blend modes, shaderpack paths, and per-bone
 * blend groups.
 */
public final class VfxFormBlend
{
    private static final Logger LOG = LogUtils.getLogger();

    /** Set while re-rendering a captured form, so the capture hook doesn't recurse. */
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

    private record Bridge(Replay replay, int tick, float transition, int index)
    {}

    private static Bridge captureBridge(IEntity entity)
    {
        return SmearReplayState.has(entity)
            ? new Bridge(SmearReplayState.replay, SmearReplayState.baseTick, SmearReplayState.transition, SmearReplayState.replayIndex)
            : null;
    }

    private record Deferred(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model, Matrix4f world,
        int light, int color, float transition, int mode, float factor, Bridge bridge, boolean withSmear)
    {}

    public record Group(int mode, float factor, Set<String> bones)
    {}

    private record PerBone(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model, Matrix4f world,
        int light, int color, float transition, List<String> allBones, List<Group> groups)
    {}

    private static final List<Deferred> LIST = new ArrayList<>();
    private static final List<PerBone> PER_BONE = new ArrayList<>();

    /**
     * KNOWN ISSUE (1.21.1): re-rendering the smear inside the whole-model replay can lose model parts;
     * 1.21 replays composite the model intact without smear inside the blend replay.
     */
    private static final boolean SMEAR_IN_REPLAY = !FabricLoader.getInstance()
        .getModContainer("minecraft").map((mod) -> mod.getMetadata().getVersion().getFriendlyString().startsWith("1.21")).orElse(false);

    private static long lastReplayErrorLog;


    private VfxFormBlend()
    {}


    public static void defer(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model, Matrix4f world,
        int light, int color, float transition, int mode, float factor)
    {
        LIST.add(new Deferred(renderer, form, entity, proj, model, world, light, color, transition, mode, factor, captureBridge(entity), SMEAR_IN_REPLAY));
    }


    public static void deferPerBone(FormRenderer renderer, Form form, IEntity entity, Matrix4f proj, Matrix4f model, Matrix4f world,
        int light, int color, float transition, List<String> allBones, List<Group> groups)
    {
        PER_BONE.add(new PerBone(renderer, form, entity, proj, model, world, light, color, transition, allBones, groups));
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


    private static void build()
    {
        try
        {
            program = new ShaderProgram(factory(), "form_blend", VertexFormats.POSITION_TEXTURE);
        }
        catch (Exception e)
        {
            LOG.error("[form-blend] shader program build failed", e);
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

        if (program == null || main == null)
        {
            LIST.clear();
            PER_BONE.clear();
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        if (w <= 0 || h <= 0)
        {
            LIST.clear();
            PER_BONE.clear();
            return;
        }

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

                VfxBlendBoneState.begin(hide);

                Deferred d = new Deferred(pb.renderer, pb.form, pb.entity, pb.proj, pb.model, pb.world, pb.light, pb.color, pb.transition, g.mode, g.factor, null, false);

                try
                {
                    renderForm(d, w, h);
                    composite(d, main, w, h, prevDraw, prevRead);
                }
                finally
                {
                    VfxBlendBoneState.end();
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

        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        replaying = true;

        boolean prevIris = BBSRendering.isIrisRaw();

        BBSRendering.setIrisRaw(false);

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

            if (d.withSmear)
            {
                if (d.bridge != null)
                {
                    SmearReplayState.begin(d.bridge.replay(), d.entity, d.bridge.tick(), d.bridge.transition(), d.bridge.index());
                }

                FormUtilsClient.render(d.form, ctx);
            }
            else
            {
                d.renderer.render(ctx);
            }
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
            BBSRendering.setIrisRaw(prevIris);
        }

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }


    private static void logReplayError(String where, Throwable e)
    {
        long now = System.currentTimeMillis();

        if (now - lastReplayErrorLog > 1000L)
        {
            lastReplayErrorLog = now;
            LOG.error("[bbs] offscreen {} replay threw", where, e);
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

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private static void ensureFbos(int w, int h)
    {
        if (formFbo == null)
        {
            formFbo = new Framebuffer();

            Texture color = new Texture();

            color.setSize(2, 2);
            color.setFilter(GL11.GL_NEAREST);
            color.setWrap(GL13.GL_CLAMP_TO_EDGE);

            formFbo.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            formFbo.unbind();
        }

        if (formFbo.getMainTexture().width != w || formFbo.getMainTexture().height != h)
        {
            formFbo.resize(w, h);
        }

        ensureFormDepth(w, h);

        if (sceneCopy == null)
        {
            sceneCopy = new Framebuffer();

            Texture color = new Texture();

            color.setSize(2, 2);
            color.setFilter(GL11.GL_NEAREST);
            color.setWrap(GL13.GL_CLAMP_TO_EDGE);

            sceneCopy.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            sceneCopy.unbind();
        }

        if (sceneCopy.getMainTexture().width != w || sceneCopy.getMainTexture().height != h)
        {
            sceneCopy.resize(w, h);
        }
    }


    private static void ensureFormDepth(int w, int h)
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

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, formFbo.id);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTex, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        }
    }


    private static void ensureSceneDepth(int w, int h)
    {
        if (sceneDepthFbo == -1)
        {
            sceneDepthFbo = GL30.glGenFramebuffers();
        }

        if (sceneDepthTex == -1)
        {
            sceneDepthTex = GlStateManager._genTexture();
        }

        if (sceneDepthW != w || sceneDepthH != h)
        {
            sceneDepthW = w;
            sceneDepthH = h;

            GlStateManager._bindTexture(sceneDepthTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
            GlStateManager._bindTexture(0);

            int prev = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sceneDepthFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, sceneDepthTex, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        }
    }
}
