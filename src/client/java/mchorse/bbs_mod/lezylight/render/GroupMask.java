package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.systems.RenderSystem;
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
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.iris.PackPatcher;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-light screen-space depth masks restricting group-filtered lights to approved replay categories.
 */
public final class GroupMask
{
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int MAX_FILTERED = 4;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static final SimpleFramebuffer[] SLOTS = new SimpleFramebuffer[MAX_FILTERED];
    private static final Map<Light, Integer> BY_LIGHT = new HashMap<>();

    private static boolean capLogged;
    private static int width;
    private static int height;


    /**
     * Returns the depth attachment texture id for {@code light}, or {@code -1} if unfiltered.
     */
    public static int slotFor(Light light)
    {
        Integer slot = BY_LIGHT.get(light);

        return slot == null ? -1 : SLOTS[slot].getDepthAttachment();
    }


    /**
     * Clears tracked light slots when transitioning to an idle frame.
     */
    public static void clearIfDirty()
    {
        if (!BY_LIGHT.isEmpty())
        {
            BY_LIGHT.clear();
        }
    }


    private static void ensureSize(int w, int h)
    {
        if (width == w && height == h)
        {
            return;
        }

        for (int i = 0; i < MAX_FILTERED; i++)
        {
            if (SLOTS[i] != null)
            {
                SLOTS[i].delete();
                SLOTS[i] = null;
            }
        }

        width = w;
        height = h;
    }


    private static SimpleFramebuffer slot(int i)
    {
        if (SLOTS[i] == null)
        {
            SLOTS[i] = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
            SLOTS[i].setClearColor(0F, 0F, 0F, 0F);
        }

        return SLOTS[i];
    }


    /**
     * Captures per-light approved-replay actor depth slots during world render completion.
     */
    public static void capture(WorldRenderContext context)
    {
        BY_LIGHT.clear();

        if (!LezyLightAPI.isEnabled())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || (IrisCompat.packInUse() && PackPatcher.isCurrentPackPatched()))
        {
            return;
        }

        Vec3d cam = context.camera().getPos();
        List<Light> lights = LightRegistry.getLights(cam.x, cam.y, cam.z, LightCompositor.MAX_SHADED);
        boolean any = false;

        for (Light light : lights)
        {
            if (filtered(light))
            {
                any = true;

                break;
            }
        }

        if (!any)
        {
            return;
        }

        Framebuffer main = mc.getFramebuffer();

        ensureSize(main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        boolean previousIris = BBSRendering.isIris();

        BBSRendering.setIris(false);
        CharacterMask.setCapturing(true);

        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
        }

        int used = 0;

        try
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();

            float tickDelta = context.tickCounter().getTickDelta(false);

            for (Light light : lights)
            {
                if (!filtered(light))
                {
                    continue;
                }

                if (used >= MAX_FILTERED)
                {
                    if (!capLogged)
                    {
                        capLogged = true;
                        LOG.warn("More than {} group-filtered lights in a frame; remaining draw unfiltered",
                            MAX_FILTERED);
                    }

                    break;
                }

                SimpleFramebuffer fbo = slot(used);

                fbo.clear(MinecraftClient.IS_SYSTEM_MAC);
                fbo.beginWrite(false);

                drawActors(light, (ClientWorld) mc.world, matrices, cam, tickDelta);
                FormUtilsClient.getProvider().draw();

                BY_LIGHT.put(light, used);
                used++;
            }
        }
        catch (Throwable ignored)
        {}
        finally
        {
            CharacterMask.setCapturing(false);
            BBSRendering.setIris(previousIris);
        }

        RenderSystem.enableCull();
        RenderSystem.colorMask(true, true, true, true);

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


    private static void drawActors(Light light, ClientWorld world, MatrixStack matrices,
        Vec3d cam, float tickDelta)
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

                if (replay == null || replay.actor.get() || !allowed(light, replay))
                {
                    continue;
                }

                IEntity stub = entry.getValue();
                float transition = controller.getRenderTransition(stub, tickDelta);

                drawForm(stub, matrices, cam, transition);
            }

            Map<String, Integer> actors = controller.getActors();

            if (actors == null)
            {
                continue;
            }

            for (Map.Entry<String, Integer> entry : actors.entrySet())
            {
                Replay replay = replayById(replays, entry.getKey());

                if (replay == null || !allowed(light, replay))
                {
                    continue;
                }

                Entity entity = world.getEntityById(entry.getValue());

                if (entity == null)
                {
                    continue;
                }

                drawForm(new MCEntity(entity), matrices, cam, tickDelta);
            }
        }
    }


    private static boolean filtered(Light light)
    {
        return light.groupFilter && !light.groups.isEmpty();
    }


    private static boolean allowed(Light light, Replay replay)
    {
        return light.groups.contains(Replay.normalizeCategory(replay.category.get()));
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


    private static void drawForm(IEntity actor, MatrixStack matrices, Vec3d cam, float tickDelta)
    {
        Form form = actor.getForm();

        if (form == null)
        {
            return;
        }

        try
        {
            Matrix4f model = FilmMatrices.getMatrixForRenderWithRotation(
                actor, cam.x, cam.y, cam.z, tickDelta);

            matrices.push();
            matrices.multiplyPositionMatrix(model);

            FormRenderingContext renderContext = new FormRenderingContext()
                .set(FormRenderType.ENTITY, actor, matrices, FULL_BRIGHT,
                    OverlayTexture.DEFAULT_UV, tickDelta);

            FormUtilsClient.render(form, renderContext);
        }
        catch (Throwable ignored)
        {}
        finally
        {
            matrices.pop();
        }
    }


    private GroupMask()
    {}
}
