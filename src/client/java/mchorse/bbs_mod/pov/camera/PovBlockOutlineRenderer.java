package mchorse.bbs_mod.pov.camera;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

/**
 * Renders the {@code 5.0D} camera-raycasted block outline in POV editor and playback modes.
 */
public class PovBlockOutlineRenderer
{
    public static final double REACH_DISTANCE = 5D;
    public static final float OUTLINE_ALPHA = 0.4F;

    private static boolean registered;


    /**
     * Registers Fabric world render listeners for POV block outline drawing and vanilla outline suppression.
     */
    public static void register()
    {
        if (registered)
        {
            return;
        }

        registered = true;
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, hitResult) -> !isActive());
        WorldRenderEvents.AFTER_ENTITIES.register(PovBlockOutlineRenderer::render);
    }


    /**
     * Returns whether {@code clip} enables POV block outline rendering.
     */
    public static boolean shouldRenderForClip(PovClip clip)
    {
        return shouldRenderForClip(clip, 0F);
    }


    /**
     * Returns whether {@code clip} enables POV block outline rendering at {@code cursor}.
     */
    public static boolean shouldRenderForClip(PovClip clip, float cursor)
    {
        if (clip == null)
        {
            return false;
        }

        float relativeTick = cursor - clip.tick.get();

        return clip.isHeadLookActive(relativeTick) && clip.isBlockOutlineActive(relativeTick);
    }


    /**
     * Returns whether POV block outline rendering is active for current playback or film editor state.
     */
    public static boolean isActive()
    {
        if (PovHandRenderer.isInHandEditor())
        {
            return false;
        }

        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null)
        {
            if (playback.povClip != null)
            {
                return shouldRenderForClip(playback.povClip, playback.cursor);
            }

            return playback.film != null && playback.film.hasFirstPerson();
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
        {
            Film film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return false;
            }

            int mode = filmPanel.getController().getPovMode();

            if (mode == UIFilmController.CAMERA_MODE_POV)
            {
                return true;
            }

            if (mode == UIFilmController.CAMERA_MODE_CAMERA)
            {
                float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), 0F);
                PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

                return shouldRenderForClip(activeClip, cursor);
            }
        }

        return false;
    }


    private static void render(WorldRenderContext context)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.world == null || context == null || !isActive())
        {
            return;
        }

        if (BBSModClient.getFilms().getRecorder() != null)
        {
            return;
        }

        Camera camera = context.camera();
        Vec3d start = camera.getPos();
        Vec3d dir = new Vec3d(camera.getHorizontalPlane());
        Vec3d end = start.add(dir.multiply(REACH_DISTANCE));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ShapeContext.absent()));

        if (hit == null || hit.getType() != HitResult.Type.BLOCK)
        {
            return;
        }

        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.world.getBlockState(pos);

        if (state.isAir() || !mc.world.getWorldBorder().contains(pos))
        {
            return;
        }

        VoxelShape shape = state.getOutlineShape(mc.world, pos, ShapeContext.absent());

        if (shape.isEmpty())
        {
            return;
        }

        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
        }

        VertexConsumerProvider consumers = context.consumers();
        VertexConsumerProvider.Immediate immediate = consumers instanceof VertexConsumerProvider.Immediate ? (VertexConsumerProvider.Immediate) consumers : mc.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer consumer = immediate.getBuffer(RenderLayer.getLines());

        WorldRenderer.drawShapeOutline(
            matrices,
            consumer,
            shape,
            pos.getX() - start.x,
            pos.getY() - start.y,
            pos.getZ() - start.z,
            0F,
            0F,
            0F,
            OUTLINE_ALPHA,
            false
        );
        immediate.draw(RenderLayer.getLines());
    }
}
