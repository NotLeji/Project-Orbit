package mchorse.bbs_mod.mcp.vision;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.forms.FormRenderLast;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.WorldRenderContextImpl;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.ChunkPos;
import org.joml.Matrix3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Offscreen world renderer for AI vision, running safely at frame boundaries with full GL state restoration.
 */
public class McpVisionRenderer
{
    public static final long CAPTURE_TIMEOUT_MS = 8000L;

    private static final ConcurrentLinkedQueue<PendingCapture> QUEUE = new ConcurrentLinkedQueue<>();
    private static final McpVisionFramebuffer OFFSCREEN_FBO = new McpVisionFramebuffer();

    private static volatile boolean rendering = false;
    private static volatile McpCameraPose activePose;
    private static volatile Consumer<WorldRenderContext> aiFilmRenderHook;
    private static volatile Function<McpCameraPose, McpCameraPose> poseResolverHook;


    public static boolean isRendering()
    {
        return rendering;
    }


    public static McpCameraPose getActivePose()
    {
        return activePose;
    }


    public static void setAiFilmRenderHook(Consumer<WorldRenderContext> hook)
    {
        aiFilmRenderHook = hook;
    }


    public static void setPoseResolverHook(Function<McpCameraPose, McpCameraPose> hook)
    {
        poseResolverHook = hook;
    }


    public static McpCameraPose resolvePoseWithHook(McpCameraPose basePose)
    {
        Function<McpCameraPose, McpCameraPose> resolver = poseResolverHook;

        return resolver != null ? resolver.apply(basePose) : basePose;
    }


    public static void renderAiFilm(WorldRenderContext context)
    {
        if (!rendering || activePose == null || !activePose.isRenderAiFilm())
        {
            return;
        }

        Consumer<WorldRenderContext> hook = aiFilmRenderHook;

        if (hook == null)
        {
            return;
        }

        if (context.matrixStack() == null && context instanceof WorldRenderContextImpl impl)
        {
            MatrixStack matrices = new MatrixStack();
            matrices.multiplyPositionMatrix(context.positionMatrix());
            impl.setMatrixStack(matrices);
        }

        InverseView.set(new Matrix3f().rotation(context.camera().getRotation()));
        boolean renderLast = FormRenderLast.open();

        try
        {
            hook.accept(context);
        }
        finally
        {
            FormRenderLast.close(renderLast);
        }
    }


    public static boolean shouldHideEntity(Entity entity)
    {
        if (!rendering || activePose == null || entity == null)
        {
            return false;
        }

        if (!activePose.isHideAiAvatar() && !"ai_eye".equals(activePose.getMode()))
        {
            return false;
        }

        return entity.getUuid().equals(McpAgentManager.getInstance().getDefaultSession().getAgentUuid());
    }


    public static CaptureResult requestCapture(McpCameraPose pose)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.world == null || mc.player == null)
        {
            throw new IllegalStateException("Minecraft client world is not active");
        }

        if (mc.isOnThread())
        {
            return captureImmediate(pose, mc.getRenderTickCounter());
        }

        CompletableFuture<CaptureResult> future = new CompletableFuture<>();
        QUEUE.add(new PendingCapture(pose, future));

        try
        {
            return future.get(CAPTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        }
        catch (Exception e)
        {
            throw new RuntimeException("Offscreen vision capture timed out or failed: " + e.getMessage(), e);
        }
    }


    public static void processPendingCaptures(RenderTickCounter tickCounter)
    {
        if (rendering)
        {
            return;
        }

        PendingCapture item = QUEUE.poll();

        if (item != null)
        {
            try
            {
                item.future().complete(captureImmediate(item.pose(), tickCounter));
            }
            catch (Throwable t)
            {
                item.future().completeExceptionally(t);
            }

            return;
        }

        McpOffscreenVideoExporter.getInstance().stepFrame(tickCounter);
    }


    public static CaptureResult captureImmediate(McpCameraPose requestedPose, RenderTickCounter tickCounter)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld clientWorld = mc.world;

        if (clientWorld == null || mc.player == null)
        {
            throw new IllegalStateException("Minecraft client world is not active");
        }

        McpCameraPose pose = resolvePoseWithHook(requestedPose);
        SimpleFramebuffer fbo = OFFSCREEN_FBO.ensureSize(pose.getWidth(), pose.getHeight());
        Framebuffer prevFramebuffer = mc.framebuffer;
        int prevDrawFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        boolean prevHudHidden = mc.options.hudHidden;
        boolean prevChunkCulling = mc.chunkCullingEnabled;
        HitResult prevCrosshair = mc.crosshairTarget;
        Entity prevTargeted = mc.targetedEntity;

        boolean irisActive = IrisCompat.packInUse();
        boolean irisFallback = false;
        String renderWarning = "";

        rendering = true;
        activePose = pose;
        mc.options.hudHidden = pose.isHideHud();
        mc.framebuffer = fbo;

        try
        {
            fbo.beginWrite(true);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            mc.gameRenderer.renderWorld(tickCounter);
            fbo.endWrite();

            byte[] png = OFFSCREEN_FBO.capturePngBytes();
            JsonObject meta = buildCaptureMetadata(mc, clientWorld, pose, irisActive, irisFallback, renderWarning);

            return new CaptureResult(png, meta);
        }
        catch (Throwable t)
        {
            if (irisActive)
            {
                irisFallback = true;
                renderWarning = "Iris offscreen world render failed: " + t.getMessage();
                byte[] fallbackPng = captureFallbackBytes(OFFSCREEN_FBO);
                JsonObject meta = buildCaptureMetadata(mc, clientWorld, pose, true, true, renderWarning);

                return new CaptureResult(fallbackPng, meta);
            }

            throw new RuntimeException("Offscreen vision render failed: " + t.getMessage(), t);
        }
        finally
        {
            rendering = false;
            activePose = null;
            mc.framebuffer = prevFramebuffer;
            mc.options.hudHidden = prevHudHidden;
            mc.chunkCullingEnabled = prevChunkCulling;
            mc.crosshairTarget = prevCrosshair;
            mc.targetedEntity = prevTargeted;

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);

            if (prevFramebuffer != null)
            {
                prevFramebuffer.beginWrite(false);
            }
        }
    }


    public static byte[] captureRgbImmediate(McpCameraPose requestedPose, RenderTickCounter tickCounter)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || mc.player == null)
        {
            throw new IllegalStateException("Minecraft client world is not active");
        }

        McpCameraPose pose = resolvePoseWithHook(requestedPose);
        SimpleFramebuffer fbo = OFFSCREEN_FBO.ensureSize(pose.getWidth(), pose.getHeight());
        Framebuffer prevFramebuffer = mc.framebuffer;
        int prevDrawFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        boolean prevHudHidden = mc.options.hudHidden;
        boolean prevChunkCulling = mc.chunkCullingEnabled;
        HitResult prevCrosshair = mc.crosshairTarget;
        Entity prevTargeted = mc.targetedEntity;

        rendering = true;
        activePose = pose;
        mc.options.hudHidden = pose.isHideHud();
        mc.framebuffer = fbo;

        try
        {
            fbo.beginWrite(true);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            mc.gameRenderer.renderWorld(tickCounter);
            fbo.endWrite();

            return OFFSCREEN_FBO.captureRgbBytes();
        }
        finally
        {
            rendering = false;
            activePose = null;
            mc.framebuffer = prevFramebuffer;
            mc.options.hudHidden = prevHudHidden;
            mc.chunkCullingEnabled = prevChunkCulling;
            mc.crosshairTarget = prevCrosshair;
            mc.targetedEntity = prevTargeted;

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);

            if (prevFramebuffer != null)
            {
                prevFramebuffer.beginWrite(false);
            }
        }
    }


    public static void destroy()
    {
        McpOffscreenVideoExporter.getInstance().cancel();
        QUEUE.clear();
        OFFSCREEN_FBO.destroy();
    }


    private static byte[] captureFallbackBytes(McpVisionFramebuffer fbo)
    {
        try
        {
            return fbo.capturePngBytes();
        }
        catch (Exception e)
        {
            throw new RuntimeException("Iris fallback readback failed: " + e.getMessage(), e);
        }
    }


    private static JsonObject buildCaptureMetadata(
        MinecraftClient mc,
        ClientWorld clientWorld,
        McpCameraPose pose,
        boolean irisActive,
        boolean irisFallback,
        String warning
    )
    {
        ChunkPos camChunk = new ChunkPos((int) Math.floor(pose.getX()) >> 4, (int) Math.floor(pose.getZ()) >> 4);
        boolean chunksLoaded = clientWorld.isChunkLoaded(camChunk.x, camChunk.z);
        double distToUser = mc.player.getPos().distanceTo(new net.minecraft.util.math.Vec3d(pose.getX(), pose.getY(), pose.getZ()));

        boolean sameDimension = true;
        McpAgentPlayer agent = McpAgentManager.getInstance().getAgentIfPresent();

        if (agent != null)
        {
            sameDimension = agent.getServerWorld().getRegistryKey().getValue().equals(clientWorld.getRegistryKey().getValue());
        }

        JsonObject meta = new JsonObject();
        meta.addProperty("width", pose.getWidth());
        meta.addProperty("height", pose.getHeight());
        meta.addProperty("mode", pose.getMode());
        meta.addProperty("x", pose.getX());
        meta.addProperty("y", pose.getY());
        meta.addProperty("z", pose.getZ());
        meta.addProperty("yaw", pose.getYaw());
        meta.addProperty("pitch", pose.getPitch());
        meta.addProperty("roll", pose.getRoll());
        meta.addProperty("fov", pose.getFov());
        meta.addProperty("sameDimension", sameDimension);
        meta.addProperty("chunksLoadedOnClient", chunksLoaded);
        meta.addProperty("distanceToUser", distToUser);
        meta.addProperty("irisActive", irisActive);
        meta.addProperty("irisFallback", irisFallback);

        if (warning != null && !warning.isEmpty())
        {
            meta.addProperty("warning", warning);
        }

        return meta;
    }


    private record PendingCapture(McpCameraPose pose, CompletableFuture<CaptureResult> future)
    {}


    public record CaptureResult(byte[] pngBytes, JsonObject metadata)
    {}
}
