package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmMatrices;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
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
        for (BaseFilmController controller : FilmLightTracker.controllers())
        {
            Film film = controller.film;

            if (film == null)
            {
                continue;
            }

            List<Replay> replays = film.replays.getList();

            for (Map.Entry<String, IEntity> entry : controller.getEntities().entrySet())
            {
                Replay replay = replayById(replays, entry.getKey());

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
                Replay replay = replayById(replays, entry.getKey());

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
            Matrix4f model = FilmMatrices.getMatrixForRenderWithRotation(actor, cam.x, cam.y, cam.z, tickDelta);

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


    private static Replay replayById(List<Replay> replays, String id)
    {
        for (Replay replay : replays)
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
        void accept(IEntity actor, Replay replay, float transition);
    }
}
