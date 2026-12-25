package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.ProjectMatrices;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.collect.ProjectLightTracker;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;

/**
 * Shared framebuffer, actor-mask, scissor, sampler, and uniform helpers across LezyLight render passes.
 */
public final class RenderPassHelper
{
    public static final int FULL_BRIGHT = 0xF000F0;

    private static final boolean WATER_OFF = System.getProperty("lezylight.water.off") != null;


    /**
     * Reallocates {@code current} only when null or resized, clearing with transparent black.
     */
    public static SimpleFramebuffer ensureFramebuffer(SimpleFramebuffer current, int width, int height)
    {
        if (current != null && current.textureWidth == width && current.textureHeight == height)
        {
            return current;
        }

        if (current != null)
        {
            current.delete();
        }

        SimpleFramebuffer created = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);

        created.setClearColor(0F, 0F, 0F, 0F);

        return created;
    }


    /**
     * Copies the depth attachment from {@code srcFbo} into {@code dst}, matching {@code dst}'s
     * depth texture internal format to {@code srcFbo} when needed to avoid GL_INVALID_OPERATION.
     */
    public static void blitDepth(int srcFbo, SimpleFramebuffer dst, int width, int height)
    {
        blitDepthTexture(srcFbo, dst.fbo, dst.getDepthAttachment(), width, height, dst.textureWidth, dst.textureHeight);
    }


    /**
     * Copies the depth attachment from {@code srcFbo} into {@code dstFbo} (backed by {@code dstTex}),
     * matching {@code dstTex}'s internal format to {@code srcFbo} to avoid {@code GL_INVALID_OPERATION}
     * under Sodium/Iris depth formats.
     */
    public static void blitDepthTexture(int srcFbo, int dstFbo, int dstTex, int width, int height)
    {
        blitDepthTexture(srcFbo, dstFbo, dstTex, width, height, width, height);
    }


    private static void blitDepthTexture(int srcFbo, int dstFbo, int dstTex, int srcW, int srcH, int dstW, int dstH)
    {
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        if (dstTex > 0 && srcW == dstW && srcH == dstH)
        {
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, srcFbo);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, dstTex);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, srcW, srcH);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);

            return;
        }

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, srcFbo);

        int srcFormat = queryDepthInternalFormat(GL30.GL_READ_FRAMEBUFFER);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, dstFbo);

        int dstFormat = queryDepthInternalFormat(GL30.GL_READ_FRAMEBUFFER);

        if (srcFormat != 0 && srcFormat != dstFormat)
        {
            matchDepthTextureFormat(dstFbo, dstTex, srcW, srcH, srcFormat);
        }

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, srcFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, dstFbo);
        GL30.glBlitFramebuffer(0, 0, srcW, srcH, 0, 0, dstW, dstH, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
    }


    private static int queryDepthInternalFormat(int target)
    {
        int type = GL30.glGetFramebufferAttachmentParameteri(target, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);

        if (type == GL11.GL_NONE)
        {
            type = GL30.glGetFramebufferAttachmentParameteri(target, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);

            if (type == GL11.GL_NONE)
            {
                return 0;
            }

            int obj = GL30.glGetFramebufferAttachmentParameteri(target, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);

            return attachmentInternalFormat(type, obj);
        }

        int obj = GL30.glGetFramebufferAttachmentParameteri(target, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);

        return attachmentInternalFormat(type, obj);
    }


    private static int attachmentInternalFormat(int type, int obj)
    {
        if (obj == 0)
        {
            return 0;
        }

        if (type == GL30.GL_RENDERBUFFER)
        {
            int prevRb = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);

            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, obj);

            int fmt = GL30.glGetRenderbufferParameteri(GL30.GL_RENDERBUFFER, GL30.GL_RENDERBUFFER_INTERNAL_FORMAT);

            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, prevRb);

            return fmt;
        }

        if (type == GL11.GL_TEXTURE)
        {
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, obj);

            int fmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);

            return fmt;
        }

        return 0;
    }


    private static void matchDepthTextureFormat(int dstFbo, int tex, int width, int height, int srcFormat)
    {
        boolean hasStencil = srcFormat == GL30.GL_DEPTH24_STENCIL8 || srcFormat == GL30.GL_DEPTH32F_STENCIL8;
        int format = hasStencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
        int dataType = srcFormat == GL30.GL_DEPTH32F_STENCIL8
            ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
            : (hasStencil ? GL30.GL_UNSIGNED_INT_24_8 : (srcFormat == GL30.GL_DEPTH_COMPONENT32F || srcFormat == GL11.GL_DEPTH_COMPONENT ? GL11.GL_FLOAT : GL11.GL_UNSIGNED_INT));
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, srcFormat, width, height, 0, format, dataType, (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, dstFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
        GL30.glFramebufferTexture2D(
            GL30.GL_FRAMEBUFFER,
            hasStencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT,
            GL11.GL_TEXTURE_2D,
            tex,
            0
        );
    }


    /**
     * Returns a non-null {@link MatrixStack} initialized from {@code context}.
     */
    public static MatrixStack actorMatrixStack(WorldRenderContext context)
    {
        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
        }

        return matrices;
    }


    /**
     * Restores the main or prior framebuffer binding and viewport after off-screen capture.
     */
    public static void restoreFramebuffer(int prevDraw, int prevRead, Framebuffer main, int[] prevViewport)
    {
        if (prevDraw == main.fbo || prevDraw == 0)
        {
            main.beginWrite(false);
        }
        else
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        }
    }


    /**
     * Visits every active non-actor entity stub and world-backed replay actor across current film controllers.
     */
    public static void forEachFilmActor(ClientWorld world, float tickDelta, ActorVisitor visitor)
    {
        for (BaseProjectController controller : ProjectLightTracker.controllers())
        {
            Project film = controller.film;

            if (film == null)
            {
                continue;
            }

            List<Character> replays = film.replays.getList();

            for (Map.Entry<String, IEntity> entry : controller.getEntities().entrySet())
            {
                Character replay = replayById(replays, entry.getKey());

                if (replay == null || replay.actor.get())
                {
                    continue;
                }

                IEntity stub = entry.getValue();

                visitor.accept(stub, replay, controller.getRenderTransition(stub, tickDelta));
            }

            Map<String, Integer> actors = controller.getActors();

            if (actors == null)
            {
                continue;
            }

            for (Map.Entry<String, Integer> entry : actors.entrySet())
            {
                Character replay = replayById(replays, entry.getKey());

                if (replay == null)
                {
                    continue;
                }

                Entity entity = world.getEntityById(entry.getValue());

                if (entity != null)
                {
                    visitor.accept(new MCEntity(entity), replay, tickDelta);
                }
            }
        }
    }


    /**
     * Renders an actor's form in camera-relative world space into the currently bound mask target.
     */
    public static boolean renderActorForm(IEntity actor, MatrixStack matrices, Vec3d cam, float tickDelta)
    {
        Form form = actor == null ? null : actor.getForm();

        if (form == null)
        {
            return false;
        }

        try
        {
            Matrix4f model = ProjectMatrices.getMatrixForRenderWithRotation(actor, cam.x, cam.y, cam.z, tickDelta);

            matrices.push();
            matrices.multiplyPositionMatrix(model);

            FormRenderingContext renderContext = new FormRenderingContext()
                .set(FormRenderType.ENTITY, actor, matrices, FULL_BRIGHT, OverlayTexture.DEFAULT_UV, tickDelta);

            FormUtilsClient.render(form, renderContext);

            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
        finally
        {
            matrices.pop();
        }
    }


    /**
     * Applies or disables scissor clipping based on a {@link LightScreenRect} classification.
     */
    public static void applyScissor(int fit)
    {
        if (fit == LightScreenRect.PARTIAL)
        {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(LightScreenRect.RECT[0], LightScreenRect.RECT[1],
                LightScreenRect.RECT[2], LightScreenRect.RECT[3]);
        }
        else
        {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }


    /**
     * Draws an additive fullscreen NDC quad using the currently active shader program.
     */
    public static void drawAdditiveFullscreenQuad()
    {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder buffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);

        buffer.vertex(-1F, -1F, 0F);
        buffer.vertex(1F, -1F, 0F);
        buffer.vertex(1F, 1F, 0F);
        buffer.vertex(-1F, 1F, 0F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    /**
     * Sets a sampler uniform to {@code unit} and binds {@code texture} onto {@code GL_TEXTURE0 + unit}.
     */
    public static void bindTextureUnit(ShaderProgram program, String uniformName, int unit, int texture)
    {
        int location = GlUniform.getUniformLocation(program.getGlRef(), uniformName);

        if (location >= 0)
        {
            GlUniform.uniform1(location, unit);
        }

        GL33.glBindSampler(unit, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(texture);
    }


    /**
     * Sets a {@code float} uniform on {@code program} if present.
     */
    public static void setFloat(ShaderProgram program, String name, float value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }


    /**
     * Sets a {@code vec2} uniform on {@code program} if present.
     */
    public static void setVec2(ShaderProgram program, String name, float x, float y)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y);
        }
    }


    /**
     * Sets a {@code vec3} uniform on {@code program} if present.
     */
    public static void setVec3(ShaderProgram program, String name, float x, float y, float z)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z);
        }
    }


    /**
     * Sets a {@code vec4} uniform on {@code program} if present.
     */
    public static void setVec4(ShaderProgram program, String name, float x, float y, float z, float w)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }


    /**
     * Sets a {@code mat4} uniform on {@code program} if present.
     */
    public static void setMatrix(ShaderProgram program, String name, Matrix4f value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }


    /**
     * Encodes {@link Light.Type} into the float index expected by LezyLight GLSL shaders.
     */
    public static float typeIndex(Light light)
    {
        return switch (light.type)
        {
            case SPOT -> 1F;
            case AREA -> 2F;
            case AMBIENT -> 3F;
            case POINT -> 0F;
        };
    }


    /**
     * Returns water surface distance for shaders, honoring {@code -Dlezylight.water.off}.
     */
    public static float waterDist(Light light)
    {
        return WATER_OFF ? -3F : light.waterDist;
    }


    /**
     * Uploads actor shadow slot metadata and matrices for all {@link Light#ACTOR_SLOTS}.
     */
    public static void setActorSlots(ShaderProgram program, Light light)
    {
        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            setVec4(program, "ActorSlot" + slot,
                light.actorTile[slot], light.actorNear[slot], light.actorFar[slot], light.actorTan[slot]);

            if (light.actorTile[slot] >= 0)
            {
                setMatrix(program, "ActorViewProj" + slot, light.actorMatrix[slot]);
            }
        }
    }


    private static Character replayById(List<Character> replays, String id)
    {
        for (Character replay : replays)
        {
            if (replay.getId().equals(id))
            {
                return replay;
            }
        }

        return null;
    }


    private RenderPassHelper()
    {}


    /**
     * Callback invoked per active film replay entity during screen-space mask capture.
     */
    @FunctionalInterface
    public interface ActorVisitor
    {
        void accept(IEntity actor, Character replay, float transition);
    }
}
