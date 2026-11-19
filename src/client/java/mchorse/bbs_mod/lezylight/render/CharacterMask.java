package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmMatrices;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.List;

/**
 * Screen-space depth buffer of film actors and model blocks for cel shading and contour masks.
 */
public final class CharacterMask
{
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final double MODEL_BLOCK_RANGE = 64D;

    private static SimpleFramebuffer fbo;
    private static int width;
    private static int height;
    private static boolean present;
    private static boolean capturing;


    /**
     * Returns whether character or group mask depth capture is currently executing.
     */
    public static boolean isCapturing()
    {
        return capturing;
    }


    /**
     * Sets the mask-capturing guard flag so collectors skip duplicate submissions.
     */
    public static void setCapturing(boolean value)
    {
        capturing = value;
    }


    /**
     * Returns the character depth attachment id, or {@code -1} if not yet created.
     */
    public static int getDepthTexture()
    {
        return fbo == null ? -1 : fbo.getDepthAttachment();
    }


    /**
     * Returns whether any character or model block was rendered into the current frame mask.
     */
    public static boolean hasCharacters()
    {
        return present && fbo != null;
    }


    /**
     * Returns whether any light requires character depth separation (cel, outline target, affect filter, or groups).
     */
    public static boolean needsCapture(List<Light> lights)
    {
        if (lights == null || lights.isEmpty())
        {
            return false;
        }

        for (Light light : lights)
        {
            if (light.cel
                || ((light.outline > 0.001F || light.outlineInner > 0.001F) && light.outlineTarget > 0)
                || !light.affectBlocks || !light.affectEntities
                || (light.groupFilter && !light.groups.isEmpty()))
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Clears character mask presence when transitioning to an idle frame with no GPU work.
     */
    public static void clearIfDirty()
    {
        present = false;
    }


    private static void ensureFbo(int w, int h)
    {
        if (fbo != null && width == w && height == h)
        {
            return;
        }

        if (fbo != null)
        {
            fbo.delete();
        }

        fbo = new SimpleFramebuffer(w, h, true, MinecraftClient.IS_SYSTEM_MAC);
        fbo.setClearColor(0F, 0F, 0F, 0F);
        width = w;
        height = h;
    }


    /**
     * Captures film actors and nearby model blocks into the character depth buffer.
     */
    public static void capture(WorldRenderContext context)
    {
        present = false;

        if (!LezyLightAPI.isEnabled())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null)
        {
            return;
        }

        Framebuffer main = mc.getFramebuffer();

        ensureFbo(main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        fbo.clear(MinecraftClient.IS_SYSTEM_MAC);
        fbo.beginWrite(false);

        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        boolean previousIris = BBSRendering.isIris();

        BBSRendering.setIris(false);

        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
        }

        try
        {
            Vec3d cam = context.camera().getPos();
            float tickDelta = context.tickCounter().getTickDelta(false);

            capturing = true;
            drawCharacters((ClientWorld) mc.world, matrices, cam.x, cam.y, cam.z, tickDelta);
            FormUtilsClient.getProvider().draw();
        }
        catch (Throwable ignored)
        {}
        finally
        {
            capturing = false;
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


    private static void drawCharacters(ClientWorld world, MatrixStack matrices,
        double camX, double camY, double camZ, float tickDelta)
    {
        for (BaseFilmController controller : FilmLightTracker.controllers())
        {
            for (IEntity actor : controller.getEntities().values())
            {
                Form form = actor == null ? null : actor.getForm();

                if (form == null)
                {
                    continue;
                }

                float transition = controller.getRenderTransition(actor, tickDelta);

                try
                {
                    Matrix4f model = FilmMatrices.getMatrixForRenderWithRotation(
                        actor, camX, camY, camZ, transition);

                    matrices.push();
                    matrices.multiplyPositionMatrix(model);

                    FormRenderingContext renderContext = new FormRenderingContext()
                        .set(FormRenderType.ENTITY, actor, matrices, FULL_BRIGHT,
                            OverlayTexture.DEFAULT_UV, transition);

                    FormUtilsClient.render(form, renderContext);
                    present = true;
                }
                catch (Throwable ignored)
                {}
                finally
                {
                    matrices.pop();
                }
            }
        }

        double range = MODEL_BLOCK_RANGE;
        double rangeSq = range * range;
        int minChunkX = ((int) Math.floor(camX - range)) >> 4;
        int maxChunkX = ((int) Math.floor(camX + range)) >> 4;
        int minChunkZ = ((int) Math.floor(camZ - range)) >> 4;
        int maxChunkZ = ((int) Math.floor(camZ + range)) >> 4;

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
        {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
            {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ, false);

                if (chunk == null)
                {
                    continue;
                }

                for (BlockEntity blockEntity : chunk.getBlockEntities().values())
                {
                    if (!(blockEntity instanceof ModelBlockEntity modelBlock))
                    {
                        continue;
                    }

                    ModelProperties properties = modelBlock.getProperties();
                    Form form = properties == null ? null : properties.getForm();

                    if (form == null || !properties.isEnabled())
                    {
                        continue;
                    }

                    BlockPos pos = modelBlock.getPos();
                    double dx = pos.getX() + 0.5D - camX;
                    double dy = pos.getY() + 0.5D - camY;
                    double dz = pos.getZ() + 0.5D - camZ;

                    if (dx * dx + dy * dy + dz * dz > rangeSq)
                    {
                        continue;
                    }

                    try
                    {
                        matrices.push();
                        matrices.translate(
                            pos.getX() + 0.5F - camX,
                            pos.getY() - camY,
                            pos.getZ() + 0.5F - camZ);
                        MatrixStackUtils.applyTransform(matrices, properties.getTransform());

                        FormRenderingContext renderContext = new FormRenderingContext()
                            .set(FormRenderType.MODEL_BLOCK, modelBlock.getEntity(), matrices,
                                FULL_BRIGHT, OverlayTexture.DEFAULT_UV, tickDelta);

                        FormUtilsClient.render(form, renderContext);
                        present = true;
                    }
                    catch (Throwable ignored)
                    {}
                    finally
                    {
                        matrices.pop();
                    }
                }
            }
        }
    }


    private CharacterMask()
    {}
}
