package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.client.BBSRendering;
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
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.iris.PackPatcher;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stencil-resolved screen-space actor category map for patched Iris pack group filtering.
 */
public final class CategoryMask
{
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int MAX_CATEGORIES = 24;
    private static final int NO_CATEGORY = 25;
    private static final float ALL_GROUPS = 16777215.0F;
    private static final Map<String, Integer> CATEGORIES = new LinkedHashMap<>();
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static int fbo = -1;
    private static int colorTex = -1;
    private static int depthStencilTex = -1;
    private static int width;
    private static int height;
    private static boolean incompleteLogged;
    private static boolean captured;


    /**
     * Returns the R8 category-index texture id, or {@code -1} before capture.
     */
    public static int getColorTexture()
    {
        return colorTex;
    }


    /**
     * Returns whether the current frame holds a valid captured category map.
     */
    public static boolean hasCategories()
    {
        return captured && colorTex > 0;
    }


    /**
     * Returns whether any active light filters actors by replay category.
     */
    public static boolean anyGroupFilteredLight(List<Light> lights)
    {
        if (lights == null || lights.isEmpty())
        {
            return false;
        }

        for (Light light : lights)
        {
            if (light.groupFilter && !light.groups.isEmpty())
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Clears cached category state when no group-filtered lights are active.
     */
    public static void clearIfDirty()
    {
        if (captured || !CATEGORIES.isEmpty())
        {
            captured = false;
            CATEGORIES.clear();
        }
    }


    /**
     * Encodes {@code light}'s permitted replay categories as a 24-bit exact float bitmask.
     */
    public static float groupBits(Light light)
    {
        if (!light.groupFilter || light.groups.isEmpty())
        {
            return ALL_GROUPS;
        }

        int bits = 0;

        for (String group : light.groups)
        {
            Integer index = CATEGORIES.get(group);

            if (index != null)
            {
                bits |= 1 << (index - 1);
            }
        }

        return (float) bits;
    }


    /**
     * Stamps film actors into stencil and resolves their category indices into an R8 texture.
     */
    public static void capture(WorldRenderContext context)
    {
        CATEGORIES.clear();
        captured = false;

        if (!LezyLightAPI.isEnabled())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || !IrisCompat.packInUse() || !PackPatcher.isCurrentPackPatched())
        {
            return;
        }

        Framebuffer main = mc.getFramebuffer();

        ensureFbo(main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        IntBuffer viewport = BufferUtils.createIntBuffer(4);

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL11.glViewport(0, 0, width, height);

        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        GL11.glStencilMask(0xFF);
        GL11.glClearColor(0F, 0F, 0F, 0F);
        GL11.glClearDepth(1D);
        GL11.glClearStencil(0);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT);

        boolean previousIris = BBSRendering.isIris();

        BBSRendering.setIris(false);
        CharacterMask.setCapturing(true);

        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
        }

        try
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);

            stampActors((ClientWorld) mc.world, matrices, context.camera().getPos(),
                context.tickCounter().getTickDelta(false));
            FormUtilsClient.getProvider().draw();
            captured = true;
        }
        catch (Throwable ignored)
        {}
        finally
        {
            CharacterMask.setCapturing(false);
        }

        resolveStencilToColor();
        BBSRendering.setIris(previousIris);

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        GL11.glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));

        if (prevDraw == main.fbo || prevDraw == 0)
        {
            main.beginWrite(false);
        }
        else
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        }
    }


    private static void resolveStencilToColor()
    {
        float[] shaderColor = RenderSystem.getShaderColor();
        Matrix4f prevProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().identity(), VertexSorter.BY_DISTANCE);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.colorMask(true, true, true, true);
        GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);

        int used = Math.min(CATEGORIES.size(), MAX_CATEGORIES);

        for (int i = 1; i <= used; i++)
        {
            drawResolveQuad(i);
        }

        drawResolveQuad(NO_CATEGORY);
        GL11.glDisable(GL11.GL_STENCIL_TEST);

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(prevProjection, VertexSorter.BY_DISTANCE);
        RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
    }


    private static void drawResolveQuad(int index)
    {
        float indexColor = index / 255.0F;

        GL11.glStencilFunc(GL11.GL_EQUAL, index, 0xFF);

        BufferBuilder buffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        buffer.vertex(-1F, -1F, 0F).color(indexColor, 0F, 0F, 1F);
        buffer.vertex(1F, -1F, 0F).color(indexColor, 0F, 0F, 1F);
        buffer.vertex(1F, 1F, 0F).color(indexColor, 0F, 0F, 1F);
        buffer.vertex(-1F, 1F, 0F).color(indexColor, 0F, 0F, 1F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private static void deleteFbo()
    {
        if (fbo != -1)
        {
            GL30.glDeleteFramebuffers(fbo);
            GL11.glDeleteTextures(colorTex);
            GL11.glDeleteTextures(depthStencilTex);
            fbo = -1;
            colorTex = -1;
            depthStencilTex = -1;
        }
    }


    private static void ensureFbo(int w, int h)
    {
        if (fbo != -1 && width == w && height == h)
        {
            return;
        }

        deleteFbo();
        width = w;
        height = h;

        colorTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, colorTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, w, h, 0,
            GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);

        depthStencilTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthStencilTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH24_STENCIL8, w, h, 0,
            GL30.GL_DEPTH_STENCIL, GL30.GL_UNSIGNED_INT_24_8, (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
            GL11.GL_TEXTURE_2D, colorTex, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT,
            GL11.GL_TEXTURE_2D, depthStencilTex, 0);

        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE && !incompleteLogged)
        {
            incompleteLogged = true;
            LOG.warn("Category mask framebuffer incomplete; group filter disabled for Iris packs");
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }


    private static void stampActors(ClientWorld world, MatrixStack matrices, Vec3d cam, float tickDelta)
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
                float transition = controller.getRenderTransition(stub, tickDelta);

                stamp(stub, categoryIndex(replay), matrices, cam, transition);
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

                if (entity == null)
                {
                    continue;
                }

                stamp(new MCEntity(entity), categoryIndex(replay), matrices, cam, tickDelta);
            }
        }
    }


    private static int categoryIndex(Replay replay)
    {
        String name = Replay.normalizeCategory(replay.category.get());

        if (name.isEmpty())
        {
            return NO_CATEGORY;
        }

        Integer index = CATEGORIES.get(name);

        if (index == null)
        {
            index = Math.min(CATEGORIES.size() + 1, MAX_CATEGORIES);
            CATEGORIES.put(name, index);
        }

        return index;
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


    private static void stamp(IEntity actor, int category, MatrixStack matrices, Vec3d cam, float tickDelta)
    {
        Form form = actor.getForm();

        if (form == null)
        {
            return;
        }

        try
        {
            GL11.glStencilFunc(GL11.GL_ALWAYS, category, 0xFF);

            Matrix4f model = FilmMatrices.getMatrixForRenderWithRotation(actor, cam.x, cam.y, cam.z, tickDelta);

            matrices.push();
            matrices.multiplyPositionMatrix(model);

            FormRenderingContext context = new FormRenderingContext()
                .set(FormRenderType.ENTITY, actor, matrices, FULL_BRIGHT, OverlayTexture.DEFAULT_UV, tickDelta);

            FormUtilsClient.render(form, context);
        }
        catch (Throwable ignored)
        {}
        finally
        {
            matrices.pop();
        }
    }


    private CategoryMask()
    {}
}
