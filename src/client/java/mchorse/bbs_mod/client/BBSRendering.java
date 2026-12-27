package mchorse.bbs_mod.client;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.lezylight.render.VolumetricPass;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import mchorse.bbs_mod.pov.recording.PovRecordingSession;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.api.events.ModelBlockEntityUpdateCallback;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.WorldProjectController;
import mchorse.bbs_mod.forms.FormRenderLast;
import mchorse.bbs_mod.vfx.blend.FormBlend;
import mchorse.bbs_mod.vfx.blend.VfxOIT;
import mchorse.bbs_mod.vfx.camera.BbsVfxImpactState;
import mchorse.bbs_mod.vfx.beam.BeamHeat;
import mchorse.bbs_mod.vfx.beam.BeamVolume;
import mchorse.bbs_mod.vfx.dome.DomeVolume;
import mchorse.bbs_mod.vfx.explosion.CracksVolume;
import mchorse.bbs_mod.vfx.explosion.ExplosionSmokeVolume;
import mchorse.bbs_mod.vfx.explosion.SmokeVolume;
import mchorse.bbs_mod.vfx.impact.ImpactShader;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import mchorse.bbs_mod.vfx.wind.WindVolume;
import mchorse.bbs_mod.vfx.smear.AtlasDissolve;
import mchorse.bbs_mod.vfx.smear.DissolveTexture;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.forms.structure.StructureWand;
import mchorse.bbs_mod.graphics.screen.DeepGlowPass;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.DualPreviewLayout;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.cubic.model.ModelSetupQueue;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.WorldRenderContextImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.WindowFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class BBSRendering
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Cached rendered model blocks
     */
    public static final Set<ModelBlockEntity> capturedModelBlocks = new HashSet<>();
    private static final Set<ModelBlockEntity> shadowRenderedModelBlocks = Collections.newSetFromMap(new IdentityHashMap<>());

    public static boolean canRender;

    public static boolean renderingWorld;
    public static int lastAction;

    public static final Matrix4f camera = new Matrix4f();

    private static boolean customSize;
    private static boolean exportSizeActive;
    private static boolean iris;
    private static boolean sodium;
    private static boolean optifine;

    private static int width;
    private static int height;

    /* Orbit distance for the orthographic projection; negative = perspective.
     * Re-armed every frame by the film editor's orbit camera (which is set up
     * from Camera#update, between renderWorld's HEAD and its projection use),
     * so it can never go stale when another controller takes over. */
    private static float orthoDistance = -1F;

    private static boolean toggleFramebuffer;
    private static Framebuffer framebuffer;
    private static Framebuffer clientFramebuffer;
    private static Texture texture;
    private static mchorse.bbs_mod.graphics.Framebuffer /* NECESSARY */ exportFramebuffer;
    private static Texture secondaryTexture;
    private static mchorse.bbs_mod.graphics.Framebuffer secondaryExportFramebuffer;
    private static boolean dualPreviewEnabled;
    private static int activePreviewSlot;
    private static boolean secondaryReady;
    private static float secondaryAspect;
    private static final Vector3d[] previewCameraPositions = new Vector3d[] { new Vector3d(), new Vector3d() };
    private static final boolean[] previewCameraValid = new boolean[] { false, false };

    private static Runnable pendingExportResolutionAction;

    public static int getMotionBlur()
    {
        return getMotionBlur(BBSSettings.videoFrameRate.get(), getMotionBlurFactor());
    }

    public static int getMotionBlur(double fps, int target)
    {
        int i = 0;

        while (fps < target)
        {
            fps *= 2;

            i++;
        }

        return i;
    }

    public static int getMotionBlurFactor()
    {
        return getMotionBlurFactor(BBSSettings.videoMotionBlur.get());
    }

    public static int getMotionBlurFactor(int integer)
    {
        return integer == 0 ? 0 : (int) Math.pow(2, 6 + integer);
    }

    public static int getVideoWidth()
    {
        return width == 0 ? BBSSettings.videoWidth.get() : width;
    }

    public static int getVideoHeight()
    {
        return height == 0 ? BBSSettings.videoHeight.get() : height;
    }

    public static int getVideoFrameRate()
    {
        int frameRate = BBSSettings.videoFrameRate.get();

        return frameRate * (1 << getMotionBlur(frameRate, getMotionBlurFactor()));
    }

    public static File getVideoFolder()
    {
        File movies = new File(BBSMod.getSettingsFolder().getParentFile(), "movies");
        File exportPath = new File(BBSSettings.videoExportPath.get());

        if (exportPath.isDirectory())
        {
            movies = exportPath;
        }

        movies.mkdirs();

        return movies;
    }

    public static boolean canReplaceFramebuffer()
    {
        if (McpVisionRenderer.isRendering())
        {
            return false;
        }

        /* The world always renders at the export size. The interface (HUD) is drawn after the
         * world but still into our export framebuffer — toggleFramebuffer stays on until the blit —
         * so it must use the export size too. Otherwise it renders at the real window size and, when
         * the window can't physically reach the requested resolution, comes out stretched in the
         * file. Excluded while a BBS editor is open so the film panel's own UI keeps rendering at the
         * real window size. */
        return customSize && (renderingWorld || (toggleFramebuffer && UIScreen.getCurrentMenu() == null));
    }

    public static boolean isCustomSize()
    {
        return customSize;
    }


    public static boolean isExportSizeActive()
    {
        return exportSizeActive;
    }


    public static void setExportSizeActive(boolean active)
    {
        exportSizeActive = active;
    }


    public static boolean hasPendingExportAction()
    {
        return pendingExportResolutionAction != null;
    }

    public static void setCustomSize(boolean customSize)
    {
        setCustomSize(customSize, 0, 0);
    }

    public static void setCustomSize(boolean customSize, int w, int h)
    {
        int newWidth = !customSize ? 0 : w;
        int newHeight = !customSize ? 0 : h;

        /* No-op when nothing actually changes. A redundant setCustomSize(false)
         * — e.g. a film panel disappearing while custom size is already off, which
         * happens when the dashboard is first lazily created by the teleport/record
         * keybinds — must NOT resize the vanilla framebuffers: that stalls the GPU
         * and freezes the screen for a frame even though the state didn't change. */
        if (BBSRendering.customSize == customSize && width == newWidth && height == newHeight)
        {
            return;
        }

        if (newWidth > 0 && newHeight > 0)
        {
            LOGGER.info("[BBS film] setCustomSize customSize={} w={} h={} (stored width/height will be {})",
                customSize, w, h, customSize ? w + "/" + h : "0/0");
        }
        else
        {
            LOGGER.debug("[BBS film] setCustomSize customSize={} w={} h={}", customSize, w, h);
        }
        BBSRendering.customSize = customSize;

        width = newWidth;
        height = newHeight;
        secondaryReady = false;

        if (!customSize)
        {
            exportSizeActive = false;
            previewCameraValid[0] = false;
            previewCameraValid[1] = false;
            resizeExtraFramebuffers();
        }
    }

    public static void setDualPreviewEnabled(boolean enabled)
    {
        if (dualPreviewEnabled == enabled)
        {
            return;
        }

        dualPreviewEnabled = enabled;
        activePreviewSlot = 0;
        secondaryReady = false;
        previewCameraValid[0] = false;
        previewCameraValid[1] = false;

        if (!enabled)
        {
            if (secondaryExportFramebuffer != null)
            {
                secondaryExportFramebuffer.delete();
                secondaryExportFramebuffer = null;
            }

            if (secondaryTexture != null)
            {
                secondaryTexture.delete();
                secondaryTexture = null;
            }
        }
    }

    public static boolean isDualPreviewEnabled()
    {
        return dualPreviewEnabled;
    }


    public static boolean isDualPreviewActive()
    {
        if (!dualPreviewEnabled || !customSize || BBSModClient.getVideoRecorder().isRecording() || exportSizeActive)
        {
            return false;
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu instanceof UIDashboard dashboard)
        {
            return dashboard.main.isVisible() && dashboard.getPanels().panel instanceof UIProjectPanel;
        }

        return false;
    }


    public static void setSecondaryAspect(float aspect)
    {
        secondaryAspect = aspect > 0F ? aspect : 0F;
    }


    public static boolean isUnfocusedDualPreviewFrame(UIBaseMenu menu)
    {
        return isDualPreviewActive()
            && menu instanceof UIDashboard dashboard
            && dashboard.getPanels().panel instanceof UIProjectPanel panel
            && panel.getController().shouldPreserveGizmoPlacement();
    }


    public static int getActivePreviewSlot()
    {
        return isDualPreviewActive() ? activePreviewSlot : 0;
    }


    public static void recordPreviewCameraPosition(int slot, double x, double y, double z)
    {
        int clamped = DualPreviewLayout.clampSlot(slot);

        previewCameraPositions[clamped].set(x, y, z);
        previewCameraValid[clamped] = true;
    }


    public static Vector3d getPreviewCameraPosition(int slot)
    {
        return previewCameraPositions[DualPreviewLayout.clampSlot(slot)];
    }


    public static boolean isPreviewCameraValid(int slot)
    {
        return previewCameraValid[DualPreviewLayout.clampSlot(slot)];
    }


    public static Texture getTexture()
    {
        if (texture == null)
        {
            texture = createOutputTexture();
        }

        return texture;
    }


    public static Texture getTexture(int slot)
    {
        if (slot == 1 && secondaryReady && secondaryTexture != null)
        {
            return secondaryTexture;
        }

        return getTexture();
    }


    private static Texture getSecondaryTexture()
    {
        if (secondaryTexture == null)
        {
            secondaryTexture = createOutputTexture();
        }

        return secondaryTexture;
    }


    private static Texture createOutputTexture()
    {
        Texture created = new Texture();

        created.setFormat(TextureFormat.RGB_U8);
        created.setFilter(GL11.GL_NEAREST);

        return created;
    }


    private static mchorse.bbs_mod.graphics.Framebuffer ensureBlitFramebuffer(boolean secondary, Texture targetTexture)
    {
        mchorse.bbs_mod.graphics.Framebuffer fbo = secondary ? secondaryExportFramebuffer : exportFramebuffer;

        if (fbo == null)
        {
            fbo = new mchorse.bbs_mod.graphics.Framebuffer();
            fbo.attach(targetTexture, GL30.GL_COLOR_ATTACHMENT0);
            fbo.unbind();

            if (secondary)
            {
                secondaryExportFramebuffer = fbo;
            }
            else
            {
                exportFramebuffer = fbo;
            }
        }

        return fbo;
    }

    public static void startTick()
    {
        capturedModelBlocks.clear();
    }


    public static void clearShadowRenderedModelBlocks()
    {
        shadowRenderedModelBlocks.clear();
    }


    public static boolean isModelBlockShadowRendered(ModelBlockEntity entity)
    {
        return shadowRenderedModelBlocks.contains(entity);
    }


    public static void markModelBlockShadowRendered(ModelBlockEntity entity)
    {
        if (entity != null)
        {
            shadowRenderedModelBlocks.add(entity);
        }
    }


    private static void renderModelBlockShadows(WorldRenderContext context)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || capturedModelBlocks.isEmpty())
        {
            return;
        }

        MatrixStack matrices = context.matrixStack();

        if (matrices == null)
        {
            return;
        }

        Camera camera = context.camera();
        Vec3d camPos = camera.getPos();
        Iterator<ModelBlockEntity> it = capturedModelBlocks.iterator();
        float tickDelta = context.tickCounter().getTickDelta(false);

        while (it.hasNext())
        {
            ModelBlockEntity entity = it.next();

            if (entity == null || entity.isRemoved() || entity.getWorld() != mc.world)
            {
                it.remove();

                continue;
            }

            ModelProperties properties = entity.getProperties();
            Form form = properties.getForm();

            if (form == null || !form.shaderShadow.get())
            {
                continue;
            }

            if (isModelBlockShadowRendered(entity))
            {
                continue;
            }

            BlockPos pos = entity.getPos();
            double dx = pos.getX() + 0.5D - camPos.x;
            double dy = pos.getY() + 0.5D - camPos.y;
            double dz = pos.getZ() + 0.5D - camPos.z;

            if (!properties.isGlobal() && dx * dx + dy * dy + dz * dz > 512D * 512D)
            {
                continue;
            }

            matrices.push();

            try
            {
                matrices.translate(pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z);
                mc.getBlockEntityRenderDispatcher().render(entity, tickDelta, matrices, context.consumers());
                markModelBlockShadowRendered(entity);
            }
            finally
            {
                matrices.pop();
            }
        }

        RenderSystem.enableDepthTest();
    }


    public static void setup()
    {
        iris = FabricLoader.getInstance().isModLoaded("iris");
        sodium = FabricLoader.getInstance().isModLoaded("sodium");
        optifine = FabricLoader.getInstance().isModLoaded("optifabric");

        ModelBlockEntityUpdateCallback.EVENT.register((entity) ->
        {
            if (entity.getWorld().isClient())
            {
                capturedModelBlocks.add(entity);
            }
        });

        if (!iris)
        {
            return;
        }

        IrisUtils.setup();
    }

    /* Framebuffers */

    public static Framebuffer getFramebuffer()
    {
        return framebuffer;
    }

    public static void setupFramebuffer()
    {
        Window window = MinecraftClient.getInstance().getWindow();

        framebuffer = new WindowFramebuffer(window.getFramebufferWidth(), window.getFramebufferHeight());
    }

    public static void resizeExtraFramebuffers()
    {
        Set<Framebuffer> buffers = new HashSet<>();
        MinecraftClient mc = MinecraftClient.getInstance();

        buffers.add(mc.worldRenderer.getEntityOutlinesFramebuffer());
        buffers.add(mc.worldRenderer.getTranslucentFramebuffer());
        buffers.add(mc.worldRenderer.getEntityFramebuffer());
        buffers.add(mc.worldRenderer.getParticlesFramebuffer());
        buffers.add(mc.worldRenderer.getWeatherFramebuffer());
        buffers.add(mc.worldRenderer.getCloudsFramebuffer());

        for (Framebuffer buffer : buffers)
        {
            resizeFramebuffer(buffer);
        }
    }

    public static void resizeFramebuffer(Framebuffer framebuffer)
    {
        if (framebuffer == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getFramebufferWidth();
        int h = mc.getWindow().getFramebufferHeight();

        if (framebuffer.textureWidth == w && framebuffer.textureHeight == h)
        {
            return;
        }

        framebuffer.resize(w, h, MinecraftClient.IS_SYSTEM_MAC);
    }

    public static void toggleFramebuffer(boolean toggleFramebuffer)
    {
        if (toggleFramebuffer == BBSRendering.toggleFramebuffer)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Window window = mc.getWindow();

        BBSRendering.toggleFramebuffer = toggleFramebuffer;

        if (toggleFramebuffer)
        {
            int w = mc.getWindow().getFramebufferWidth();
            int h = mc.getWindow().getFramebufferHeight();

            resizeExtraFramebuffers();

            if (framebuffer.textureWidth != w || framebuffer.textureHeight != h)
            {
                framebuffer.resize(w, h, MinecraftClient.IS_SYSTEM_MAC);
            }

            clientFramebuffer = mc.getFramebuffer();

            reassignFramebuffer(framebuffer);

            framebuffer.beginWrite(true);
        }
        else
        {
            int drawW = window.getFramebufferWidth();
            int drawH = window.getFramebufferHeight();
            reassignFramebuffer(clientFramebuffer);

            mc.getFramebuffer().beginWrite(true);

            if (width != 0)
            {
                /* When the film panel is open, the UI draws the preview texture in its block; do not
                 * blit our framebuffer to the full window or the preview would stretch to full screen. */
                UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
                boolean filmPanelShowing = currentMenu instanceof UIDashboard dashboard
                    && dashboard.getPanels().panel instanceof UIProjectPanel;
                if (!filmPanelShowing)
                {
                    framebuffer.draw(drawW, drawH);
                }
            }
        }
    }

    private static void reassignFramebuffer(Framebuffer framebuffer)
    {
        MinecraftClient.getInstance().framebuffer = framebuffer;
    }

    /* Rendering */

    public static void onWorldRenderBegin()
    {
        if (McpVisionRenderer.isRendering())
        {
            renderingWorld = true;

            return;
        }

        boolean dualActive = isDualPreviewActive();

        if (!dualActive && (previewCameraValid[0] || previewCameraValid[1]))
        {
            previewCameraValid[0] = false;
            previewCameraValid[1] = false;
        }

        activePreviewSlot = DualPreviewLayout.nextSlot(activePreviewSlot, dualActive);
        PovOverlayRenderer.beginFrame();

        if (orthoDistance > 0F)
        {
            /* Give back the culling disabled for the previous ortho frame
             * (see setOrthoDistance); re-armed by the orbit if still on. */
            MinecraftClient.getInstance().chunkCullingEnabled = true;

            if (sodium)
            {
                SodiumUtils.restorePointCameraCulling();
            }
        }

        orthoDistance = -1F;

        MinecraftClient mc = MinecraftClient.getInstance();

        /* The frame boundary the profiler's counters roll over on; the flag is mirrored here
         * so the hot-path checks read a plain static boolean. */
        BBSProfiler.enabled = BBSSettings.profilerOverlay != null && BBSSettings.profilerOverlay.get();
        BBSProfiler.frame();
        RenderFrame.nextFrame();

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        /* Keep the focused pane's captured gizmo placement intact on the unfocused pane's
         * alternating frame so the 3D gizmo never flickers at half framerate. */
        if (!isUnfocusedDualPreviewFrame(menu))
        {
            Gizmo.INSTANCE.forgetPlacement();
        }

        /* The budgeted tail of model loading: VAO bakes for whatever the background loader
         * finished, a few milliseconds' worth per frame instead of all of them at once. */
        ModelSetupQueue.drain();

        BBSModClient.getVideos().startFrame();
        BBSModClient.getFilms().startRenderFrame(mc.getRenderTickCounter().getTickDelta(false));

        if (menu != null)
        {
            menu.startRenderFrame(mc.getRenderTickCounter().getTickDelta(false));
        }

        renderingWorld = true;

        if (!customSize)
        {
            return;
        }

        toggleFramebuffer(true);
    }

    public static void onWorldRenderEnd()
    {
        if (McpVisionRenderer.isRendering())
        {
            DeepGlowPass.clearQueuedVfxBloom();
            VolumetricPass.renderPost();
            renderingWorld = false;

            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        PovRecordingSession.sampleCursor(mc.getRenderTickCounter().getTickDelta(false));
        PovOverlayRenderer.renderWorldEnd();

        VfxOIT.render(mc.getFramebuffer());
        WindVolume.render(mc.getFramebuffer());
        BeamVolume.render(mc.getFramebuffer());
        CracksVolume.render(mc.getFramebuffer());
        DomeVolume.render(mc.getFramebuffer());
        SmokeVolume.render(mc.getFramebuffer());
        ExplosionSmokeVolume.render(mc.getFramebuffer());
        BeamHeat.render(mc.getFramebuffer());
        DeepGlowPass.renderQueuedVfxBloom(mc.getFramebuffer());
        FormBlend.render(mc.getFramebuffer());

        if (BbsVfxImpactState.active && BbsVfxImpactState.silhouette > 0.004F)
        {
            ImpactSilhouette.render();
        }

        ImpactShader.render(mc.getFramebuffer());
        BbsVfxImpactState.reset();
        DissolveTexture.processPending();
        AtlasDissolve.processPending();

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            DrawContext drawContext = new DrawContext(mc, mc.getBufferBuilders().getEntityVertexConsumers());
            Batcher2D batcher = new Batcher2D(drawContext);

            FrameOverlays.render(batcher.getContext().getMatrices(), batcher, controller.getContext());
        }

        if (!customSize)
        {
            VolumetricPass.renderPost();
            renderingWorld = false;

            return;
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard)
        {
            if (dashboard.getPanels().panel instanceof UIProjectPanel panel)
            {
                int renderMode = panel.getController().getRenderPovMode();

                if (!isDualPreviewActive() || renderMode == UIProjectController.CAMERA_MODE_CAMERA || renderMode == UIProjectController.CAMERA_MODE_POV)
                {
                    FrameOverlays.render(currentMenu.context.batcher.getContext().getMatrices(), currentMenu.context.batcher, panel.getRunner().getContext());
                }
            }
        }

        VolumetricPass.renderPost();
        renderingWorld = false;
    }

    public static void onRenderBeforeScreen()
    {
        int slot = getActivePreviewSlot();
        boolean secondary = slot == 1;
        Texture targetTexture = secondary ? getSecondaryTexture() : getTexture();
        int targetWidth = getVideoWidth();
        int targetHeight = getVideoHeight();

        if (targetTexture.width != targetWidth || targetTexture.height != targetHeight)
        {
            targetTexture.bind();
            targetTexture.setSize(targetWidth, targetHeight);
            targetTexture.unbind();
        }

        mchorse.bbs_mod.graphics.Framebuffer targetFbo = ensureBlitFramebuffer(secondary, targetTexture);

        /* The export framebuffer is rendered at the display's native resolution, which on
         * HiDPI screens (such as Retina) is larger than the requested video size. Downscale
         * it into the export texture with a linear blit so the recording stays at the
         * resolution the user asked for (and gains free supersampling). A plain
         * glCopyTexSubImage2D can't rescale, so it would copy the full-size frame and
         * overflow the video recorder's frame buffer (macOS crashes in storeVecColor_BGR_UB). */
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, targetFbo.id);
        GL30.glBlitFramebuffer(
            0, 0, framebuffer.textureWidth, framebuffer.textureHeight,
            0, 0, targetWidth, targetHeight,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR
        );

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        if (secondary)
        {
            secondaryReady = true;
        }

        renderRecordingOverlay();

        toggleFramebuffer(false);

        if (pendingExportResolutionAction != null)
        {
            Runnable action = pendingExportResolutionAction;
            pendingExportResolutionAction = null;
            MinecraftClient.getInstance().execute(action);
        }
    }

    public static void scheduleAfterNextExportFrame(Runnable action)
    {
        pendingExportResolutionAction = action;
    }

    public static void onRenderChunkLayer(Matrix4f positionMatrix)
    {
        WorldRenderContextImpl worldRenderContext = new WorldRenderContextImpl();
        MinecraftClient mc = MinecraftClient.getInstance();

        worldRenderContext.prepare(
            mc.worldRenderer, mc.getRenderTickCounter(), false,
            mc.gameRenderer.getCamera(), mc.gameRenderer, mc.gameRenderer.getLightmapTextureManager(),
            RenderSystem.getProjectionMatrix(), positionMatrix, mc.getBufferBuilders().getEntityVertexConsumers(), mc.getProfiler(), false, mc.world
        );

        if (isIrisShadersEnabled())
        {
            renderCoolStuff(worldRenderContext);
        }
    }

    public static void renderHud(DrawContext drawContext, float tickDelta)
    {
        Batcher2D batcher2D = new Batcher2D(drawContext);

        BBSModClient.getFilms().renderHud(batcher2D, tickDelta);
        StructureWand.renderHud(batcher2D);
    }

    /**
     * Draw the recording countdown / frame-counter overlay. This is operator UI: it is drawn from
     * {@link #onRenderBeforeScreen()} after the export blit but before the buffer is copied to the
     * screen, so it shows up on screen but is never captured into the file.
     */
    private static void renderRecordingOverlay()
    {
        if (!BBSSettings.recordingOverlays.get() || UIScreen.getCurrentMenu() != null)
        {
            return;
        }

        String label;

        if (BBSModClient.isVideoExportDelayPending())
        {
            int countdown = Math.max(0, (int) Math.ceil(BBSModClient.getVideoExportDelayRemainingMs() / 50D));

            label = String.valueOf(countdown / 20F);
        }
        else if (BBSModClient.getVideoRecorder().isRecording())
        {
            int count = BBSModClient.getVideoRecorder().getCounter();

            label = UIKeys.FILM_VIDEO_RECORDING.format(
                count,
                BBSModClient.getKeyRecordVideo().getBoundKeyLocalizedText().getString()
            ).get();
        }
        else
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        DrawContext drawContext = new DrawContext(mc, mc.getBufferBuilders().getEntityVertexConsumers());

        renderRecordingTimerOverlay(new Batcher2D(drawContext), label);

        drawContext.draw();
    }

    public static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label)
    {
        renderRecordingTimerOverlay(batcher2D, label, 5, 5);
    }

    public static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label, int x, int y)
    {
        int iconX = x + 16;

        batcher2D.icon(Icons.SPHERE, Colors.RED | Colors.A100, iconX, y, 1F, 0F);
        batcher2D.textCard(label, iconX + 3, y + 4, Colors.WHITE, Colors.A50);
    }

    /** Whether the entity pass opened the render-last scope — false when one was already open. */
    private static boolean entityPassRenderLast;

    /**
     * The world's entity pass: between these two calls vanilla draws the actors, model blocks
     * and morphed players, and without a shader pack {@link #renderCoolStuff} draws the films
     * at its end — one render-last scope spans it all, so a form set to render last draws after
     * every other form of the frame. Under Iris the films run earlier, at the solid layer, in a
     * scope of their own; this one still covers what the entity loop drew.
     */
    public static void beginEntityPass()
    {
        entityPassRenderLast = FormRenderLast.open();
    }

    public static void endEntityPass()
    {
        FormRenderLast.close(entityPassRenderLast);

        entityPassRenderLast = false;
    }

    public static void renderCoolStuff(WorldRenderContext worldRenderContext)
    {
        /* 1.21's Fabric no longer threads a matrix stack through the world render
         * context (it carries a position matrix instead), so rebuild one from the
         * view matrix for forms and gizmos that still render against a stack. */
        if (worldRenderContext.matrixStack() == null && worldRenderContext instanceof WorldRenderContextImpl impl)
        {
            MatrixStack matrices = new MatrixStack();

            matrices.multiplyPositionMatrix(worldRenderContext.positionMatrix());
            impl.setMatrixStack(matrices);
        }

        /* Feed the world camera orientation into the holder that replaced
         * RenderSystem's inverse view rotation matrix (removed in 1.21.1), so
         * billboards and particles keep facing the camera in world space. */
        InverseView.set(new Matrix3f().rotation(worldRenderContext.camera().getRotation()));

        /* A scope over everything drawn here, for when this runs on its own — under Iris, at the
         * solid layer: forms set to render last draw when it closes, after the last replay, still
         * in this pass. Inside the entity pass's scope this opens nothing and they wait for it. */
        boolean renderLast = FormRenderLast.open();

        try
        {
            if (McpVisionRenderer.isRendering())
            {
                McpVisionRenderer.renderAiFilm(worldRenderContext);
            }
            else
            {
                if (MinecraftClient.getInstance().currentScreen instanceof UIScreen screen)
                {
                    screen.renderInWorld(worldRenderContext);
                }

                BBSModClient.getFilms().render(worldRenderContext);

                if (isIrisShadowPass())
                {
                    renderModelBlockShadows(worldRenderContext);
                }
            }
        }
        finally
        {
            FormRenderLast.close(renderLast);
        }
    }

    public static boolean isOptifinePresent()
    {
        return optifine;
    }

    public static boolean isRenderingWorld()
    {
        return renderingWorld;
    }

    /**
     * Arm the orthographic projection for the current frame. Pass the orbit
     * camera's distance to the pivot; negative disables. The value is reset
     * at the beginning of every world render, so the caller must re-arm it
     * each frame for as long as ortho should stay on.
     */
    public static void setOrthoDistance(float distance)
    {
        orthoDistance = distance;

        if (distance > 0F)
        {
            /* The chunk occlusion culling walks sections outward from the
             * camera POINT, which is only sound for a perspective projection —
             * under ortho's parallel sightlines it over-culls sections near
             * the screen edges. Disable it for the frame (Sodium honours the
             * same flag); the frustum and render distance still cull. Sodium's
             * own point-camera heuristics get the same treatment. */
            MinecraftClient.getInstance().chunkCullingEnabled = false;

            if (sodium)
            {
                SodiumUtils.disablePointCameraCulling();
            }
        }
    }

    public static boolean isOrthoActive()
    {
        return orthoDistance > 0F;
    }

    /**
     * Build the orthographic projection replacing the given perspective one
     * (returns the input untouched when ortho is not armed). FOV and aspect are
     * derived from the perspective matrix itself, so the ortho frame height
     * matches the perspective frame height at the orbit pivot's distance: the
     * subject keeps its size when toggling projections, and the scroll zoom
     * keeps working through the orbit distance.
     *
     * @param minHalfHeight a lower bound on the frame's half height, and the
     *        slack behind the camera plane the near plane is given; the frustum
     *        culling matrix is built with a loose bound on both, so culling
     *        stays conservative when zoomed all the way in.
     */
    public static Matrix4f getOrthoProjection(GameRenderer renderer, Matrix4f perspective, float minHalfHeight)
    {
        if (McpVisionRenderer.isRendering())
        {
            return perspective;
        }

        Matrix4f base = perspective;

        if (isDualPreviewActive() && getActivePreviewSlot() == 1 && secondaryAspect > 0F)
        {
            base = new Matrix4f(perspective);
            base.m00(perspective.m11() / secondaryAspect);
        }

        if (orthoDistance <= 0F)
        {
            return base;
        }

        float tanHalfFov = 1F / base.m11();
        float aspect = base.m11() / base.m00();
        float halfHeight = Math.max(minHalfHeight, orthoDistance * tanHalfFov);
        float halfWidth = halfHeight * aspect;

        /* The near plane sits exactly at the camera, the way a perspective one
         * effectively does: under ortho's parallel sightlines everything BEHIND
         * the camera projects into the frame as well, so a hillside the camera
         * stands in paints itself over the subject, and no amount of orbiting
         * gets past it. Clipping at the camera plane drops precisely what the
         * eye has already passed and nothing the eye still faces — pushing the
         * plane any further in would slice the ground in front of the camera
         * and leave a hole where it was. Zooming in walks the camera towards
         * the pivot, so the zoom doubles as the control over how much of an
         * obstacle in front gets cut.
         *
         * The far plane is the one vanilla builds its perspective with, which
         * already bounds everything the game draws; together with the near
         * plane it keeps the box tight enough for the frustum to cull with,
         * which matters here because chunk occlusion culling is off (see
         * setOrthoDistance). */
        float near = -minHalfHeight;
        float far = renderer.getFarPlaneDistance();

        return new Matrix4f().setOrtho(-halfWidth, halfWidth, -halfHeight, halfHeight, near, far);
    }

    public static boolean isIrisShadersEnabled()
    {
        if (!iris)
        {
            return false;
        }

        return IrisUtils.isShaderPackEnabled();
    }


    public static boolean isIris()
    {
        return iris;
    }


    public static void setIris(boolean value)
    {
        iris = value;
    }


    public static void toggleIrisShaders()
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.toggleShaders();
    }

    /**
     * Whether a shader pack is shading this very draw. Unlike {@link #isIrisShadersEnabled()}
     * it turns off inside {@link #renderOffscreen(Runnable)}, where our own programs take over.
     */
    public static boolean isIrisWorldShadersEnabled()
    {
        return iris && renderingWorld && IrisUtils.shouldOverrideShaders();
    }

    /** Render into a framebuffer of ours: see {@link IrisUtils#renderOffscreen(Runnable)}. */
    public static void renderOffscreen(Runnable render)
    {
        if (iris)
        {
            IrisUtils.renderOffscreen(render);
        }
        else
        {
            render.run();
        }
    }

    public static boolean isIrisShadowPass()
    {
        if (!iris)
        {
            return false;
        }

        return IrisUtils.isShadowPass();
    }

    public static boolean isRenderingOffscreen()
    {
        return iris && IrisUtils.isRenderingOffscreen();
    }

    /**
     * Hold the vertex layout Iris hands out steady while a render layer's buffer is uploaded
     * outside of the immediate provider's own draw — the deferred translucent pass ends and
     * uploads those buffers itself (see CustomVertexConsumerProvider#draw). Without it a form
     * drawn where the level isn't rendering, like the form editor's viewport, gets its plain
     * entity vertices read at Iris' extended stride and shreds into stretched triangles. Returns
     * the previous state, to be handed back to {@link #endIrisBufferUpload(boolean)}.
     */
    public static boolean beginIrisBufferUpload(BufferBuilder builder)
    {
        if (!iris)
        {
            return false;
        }

        return IrisUtils.beginBufferUpload(builder);
    }

    public static void endIrisBufferUpload(boolean extended)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.endBufferUpload(extended);
    }

    /**
     * Iris considers a vanilla core program applied during world rendering a stray
     * draw into its G-buffers and masks its color/depth writes. Reporting that the
     * main framebuffer isn't bound (like vanilla render targets do via bindWrite)
     * turns both core shader overrides and that masking off.
     */
    public static void setIrisMainBound(boolean bound)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.setMainBound(bound);
    }

    public static void onDeleteTexture(int id)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.onDeleteTexture(id);
    }


    public static void trackTexture(Texture texture)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.trackTexture(texture);
    }

    public static float[] calculateTangents(float[] t, float[] v, float[] n, float[] u)
    {
        if (!iris)
        {
            return t;
        }

        return IrisUtils.calculateTangents(t, v, n, u);
    }

    public static float[] calculateTangents(float[] v, float[] n, float[] u)
    {
        if (!iris)
        {
            return v;
        }

        return IrisUtils.calculateTangents(v, n, u);
    }

    public static void addUniforms(List<CachedUniform> list, Map<String, ShaderCurves.ShaderVariable> variableMap)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.addUniforms(list, variableMap);
    }

    public static List<String> getShadersSliderOptions()
    {
        if (!iris)
        {
            return Collections.emptyList();
        }

        return IrisUtils.getSliderProperties();
    }

    public static Map<String, String> getShadersLanguageMap(String language)
    {
        if (!iris)
        {
            return Collections.emptyMap();
        }

        return IrisUtils.getShadersLanguageMap(language);
    }

    /* Curves */

    public static Long getTimeOfDay()
    {
        Double value = getCurveValue(ShaderCurves.SUN_ROTATION, CurveClip::getValues);

        return value == null ? null : (long) (value * 1000L);
    }

    public static Double getBrightness()
    {
        return getCurveValue(ShaderCurves.BRIGHTNESS, CurveClip::getValues);
    }

    public static Double getWeather()
    {
        return getCurveValue(ShaderCurves.WEATHER, CurveClip::getValues);
    }

    public static float getSunHorizontalRotation()
    {
        Double value = getCurveValue(ShaderCurves.SUN_HORIZONTAL_ROTATION, CurveClip::getValues);

        return value == null ? 0F : value.floatValue();
    }

    public static Integer getChromaSkyColorArgb()
    {
        return getCurveValue(CurveClip.CHROMA_SKY_COLOR, CurveClip::getColorValues);
    }

    /** Camera work takes priority; films played without a camera supply missing values. */
    private static <T> T getCurveValue(String key, Function<CameraClipContext, Map<String, T>> values)
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            T value = values.apply(controller.getContext()).get(key);

            if (value != null)
            {
                return value;
            }
        }

        if (BBSModClient.getFilms() != null)
        {
            for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
            {
                if (controller instanceof WorldProjectController worldFilm)
                {
                    T value = values.apply(worldFilm.getContext()).get(key);

                    if (value != null)
                    {
                        return value;
                    }
                }
            }
        }

        return null;
    }

    public static Function<VertexConsumer, VertexConsumer> getColorConsumer(Color color)
    {
        if (sodium)
        {
            return (b) -> SodiumUtils.createVertexBuffer(b, color);
        }

        return (b) -> new RecolorVertexConsumer(b, color);
    }
}