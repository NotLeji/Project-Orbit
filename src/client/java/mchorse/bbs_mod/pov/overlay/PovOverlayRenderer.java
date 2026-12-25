package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.VideoExportSession;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.ChatPovActionClip;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.gui.GuiActionRenderer;
import mchorse.bbs_mod.pov.gui.LiveGuiPreviewRenderer;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import java.util.function.Consumer;

/**
 * Master pre-blit POV overlay coordinator rendering screen effects, fake HUD/vitals/crosshair,
 * chat history + input + suggestor, boss bars, toasts, status effects, menus, and custom cursor,
 * while gating every layer by the active {@link PovClip} toggles.
 */
public class PovOverlayRenderer
{
    private static boolean renderedThisFrame;
    private static boolean renderingPov;
    private static float lastPreviewScaledHeight;


    public static boolean isRenderingPov()
    {
        return renderingPov;
    }


    /**
     * Resolves live server {@code ActorEntity} combat and death state for {@code replay} across
     * active world playback or the currently open film editor controller.
     */
    public static LiveActorState resolveLiveActorState(Character replay)
    {
        if (replay == null)
        {
            return null;
        }

        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.controller != null)
        {
            return playback.controller.getLiveActorState(replay);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            if (filmPanel.getController() != null && filmPanel.getController().editorController != null)
            {
                return filmPanel.getController().editorController.getLiveActorState(replay);
            }
        }

        return null;
    }


    public static void beginFrame()
    {
        renderedThisFrame = false;

        if (PovHandRenderer.isInHandEditor())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getWindow() == null)
        {
            return;
        }

        OverlayTarget target = resolveCurrentTarget(mc, mc.getRenderTickCounter().getTickDelta(false));

        if (target != null && target.replay != null)
        {
            ScreenEffectActionRenderer.syncWorldEffects(target.replay, target.exactTick, target.screenEffects, target.actions);
        }
        else
        {
            PovSpyglassZoomHelper.reset();
            PovNauseaApplier.reset();
            PovDarknessHelper.reset();
        }
    }


    /**
     * Per-tick update invoked from {@code Films.update()} for 3D particle emission.
     */
    public static void tick()
    {
        if (BBSModClient.getFilms().getRecorder() != null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.world == null)
        {
            return;
        }

        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.replay != null)
        {
            boolean actionsEnabled = playback.povClip == null || playback.povClip.isActionsActive(playback.tick - playback.povClip.tick.get());

            ParticleActionRenderer.tickReplayParticles(mc, playback.replay, playback.tick, actionsEnabled);

            return;
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            Project film = filmPanel.getData();

            if (film != null && filmPanel.isVisible())
            {
                int tick = (int) Math.floor(PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), 0F));
                OverlayTarget target = resolveEditorTarget(filmPanel, film, tick);

                if (target != null && target.replay != null)
                {
                    ParticleActionRenderer.tickReplayParticles(mc, target.replay, tick, target.actions);
                }
            }
        }
    }


    /**
     * Pre-blit entry point invoked at {@code BBSRendering.onWorldRenderEnd()} before {@code glBlitFramebuffer}.
     */
    public static void renderWorldEnd()
    {
        if (PovHandRenderer.isInHandEditor())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getWindow() == null)
        {
            return;
        }

        if (!isExportProjectionActive())
        {
            lastPreviewScaledHeight = (float) (Math.max(1, mc.getWindow().getFramebufferHeight())
                / Math.max(0.5D, mc.getWindow().getScaleFactor()));
        }

        float tickDelta = mc.getRenderTickCounter().getTickDelta(false);
        OverlayTarget target = resolveCurrentTarget(mc, tickDelta);

        if (target != null && target.replay != null)
        {
            renderWithGuiProjection(mc, target);
            renderedThisFrame = true;

            return;
        }

        if (BBSModClient.getFilms().getRecorder() != null)
        {
            LiveGuiPreviewRenderer.renderIfActive(mc);
        }

        PovSpyglassZoomHelper.reset();
        PovNauseaApplier.reset();
        PovDarknessHelper.reset();
    }


    private static OverlayTarget resolveCurrentTarget(MinecraftClient mc, float tickDelta)
    {
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.replay != null)
        {
            return targetFromPlayback(playback, tickDelta);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            Project film = filmPanel.getData();

            if (film != null && filmPanel.isVisible())
            {
                float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);

                return resolveEditorTarget(filmPanel, film, cursor);
            }
        }

        return null;
    }


    /**
     * Fallback HUD render hook invoked from {@code Films.renderHud()} when {@code onWorldRenderEnd}
     * was skipped for the current frame.
     */
    public static void renderHudFallback(DrawContext drawContext, float tickDelta)
    {
        if (renderedThisFrame || PovHandRenderer.isInHandEditor())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (mc == null || mc.getWindow() == null || playback == null || playback.replay == null)
        {
            return;
        }

        int width = Math.max(1, mc.getWindow().getScaledWidth());
        int height = Math.max(1, mc.getWindow().getScaledHeight());
        OverlayTarget target = targetFromPlayback(playback, tickDelta);

        render(drawContext, mc, target, 0, 0, width, height);
        drawContext.draw();
    }


    /**
     * Renders all active POV layers during live world playback.
     */
    public static void renderPlayback(MinecraftClient mc, PovPlaybackContext playback, float tickDelta)
    {
        if (mc == null || playback == null || playback.replay == null)
        {
            return;
        }

        OverlayTarget target = targetFromPlayback(playback, tickDelta);

        renderWithGuiProjection(mc, target);
    }


    /**
     * Renders all active POV layers inside an open {@link UIProjectPanel}.
     */
    public static void renderEditor(MinecraftClient mc, UIProjectPanel filmPanel, float tickDelta)
    {
        Project film = filmPanel.getData();

        if (film == null || !filmPanel.isVisible())
        {
            PovSpyglassZoomHelper.reset();
            PovNauseaApplier.reset();
            PovDarknessHelper.reset();

            return;
        }

        float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);
        OverlayTarget target = resolveEditorTarget(filmPanel, film, cursor);

        if (target == null || target.replay == null)
        {
            PovSpyglassZoomHelper.reset();
            PovNauseaApplier.reset();
            PovDarknessHelper.reset();

            return;
        }

        renderWithGuiProjection(mc, target);
    }


    /**
     * Computes vanilla auto GUI scale factor from explicit framebuffer dimensions.
     */
    public static int computeAutoGuiScale(int fbWidth, int fbHeight, boolean forceUnicode)
    {
        int scale = 1;

        while (scale < fbWidth && scale < fbHeight && fbWidth / (scale + 1) >= 320 && fbHeight / (scale + 1) >= 240)
        {
            scale++;
        }

        if (forceUnicode && scale % 2 != 0 && scale > 1)
        {
            scale++;
        }

        return scale;
    }


    /**
     * Resolves {@code [scaledWidth, scaledHeight, nextCachedPreviewScaledHeight]} while keeping
     * export UI scale locked to the preview scale factor across resize and warm-up frames.
     */
    public static float[] resolveProjectionSize(int fbWidth, int fbHeight, double scaleFactor,
        boolean exporting, float cachedPreviewScaledHeight, boolean forceUnicode)
    {
        int safeFbW = Math.max(1, fbWidth);
        int safeFbH = Math.max(1, fbHeight);
        double safeScale = Math.max(0.5D, scaleFactor);
        float scaledWidth = (float) (safeFbW / safeScale);
        float scaledHeight = (float) (safeFbH / safeScale);
        float nextCached = cachedPreviewScaledHeight;

        if (exporting)
        {
            if (cachedPreviewScaledHeight > 1F)
            {
                scaledHeight = cachedPreviewScaledHeight;
                scaledWidth = scaledHeight * (safeFbW / (float) safeFbH);
            }
            else
            {
                int autoScale = computeAutoGuiScale(safeFbW, safeFbH, forceUnicode);

                scaledWidth = safeFbW / (float) autoScale;
                scaledHeight = safeFbH / (float) autoScale;
            }
        }
        else
        {
            nextCached = scaledHeight;
        }

        return new float[] {scaledWidth, scaledHeight, nextCached};
    }


    /**
     * Returns whether any export resize, scheduled export action, or recording session is active.
     */
    public static boolean isExportProjectionActive()
    {
        return VideoExportSession.isAnyExportActive()
            || BBSRendering.isExportSizeActive()
            || BBSRendering.hasPendingExportAction()
            || (BBSModClient.getVideoRecorder() != null && BBSModClient.getVideoRecorder().isRecording());
    }


    private static void renderWithGuiProjection(MinecraftClient mc, OverlayTarget target)
    {
        int fbWidth = Math.max(1, mc.getWindow().getFramebufferWidth());
        int fbHeight = Math.max(1, mc.getWindow().getFramebufferHeight());
        double scaleFactor = Math.max(0.5D, mc.getWindow().getScaleFactor());
        float[] proj = resolveProjectionSize(fbWidth, fbHeight, scaleFactor,
            isExportProjectionActive(), lastPreviewScaledHeight, mc.forcesUnicodeFont());
        float scaledWidth = proj[0];
        float scaledHeight = proj[1];

        lastPreviewScaledHeight = proj[2];

        int intWidth = Math.max(1, Math.round(scaledWidth));
        int intHeight = Math.max(1, Math.round(scaledHeight));

        renderInOrthoGui(mc, scaledWidth, scaledHeight, (drawContext) -> render(drawContext, mc, target, 0, 0, intWidth, intHeight));
    }


    /**
     * Runs {@code drawer} inside a clean 2D GUI orthographic projection matching Minecraft's
     * screen pass and restores the prior projection and modelview matrices afterwards.
     */
    public static void renderInOrthoGui(MinecraftClient mc, float scaledWidth, float scaledHeight, Consumer<DrawContext> drawer)
    {
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4f ortho = new Matrix4f().setOrtho(0F, scaledWidth, scaledHeight, 0F, 1000F, 21000F);
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);
        mvStack.pushMatrix();
        mvStack.translation(0F, 0F, -11000F);
        RenderSystem.applyModelViewMatrix();
        DiffuseLighting.enableGuiDepthLighting();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        DrawContext drawContext = new DrawContext(mc, mc.getBufferBuilders().getEntityVertexConsumers());

        try
        {
            drawer.accept(drawContext);
            drawContext.draw();
        }
        finally
        {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    /**
     * Core composite pipeline rendering all POV overlays inside {@code (originX, originY, width, height)}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, OverlayTarget target,
        int originX, int originY, int width, int height)
    {
        if (drawContext == null || target == null || target.replay == null)
        {
            return;
        }

        boolean prevRenderingPov = renderingPov;

        renderingPov = true;

        try
        {
            renderLayers(drawContext, mc, target, originX, originY, width, height);
        }
        finally
        {
            renderingPov = prevRenderingPov;
        }
    }


    private static void renderLayers(DrawContext drawContext, MinecraftClient mc, OverlayTarget target,
        int originX, int originY, int width, int height)
    {

        Character replay = target.replay;
        float exactTick = target.exactTick;
        boolean spectator = PovHudRenderer.isSpectatorMode(target.povClip, target.clipRelTick, replay, exactTick);

        ScreenEffectActionRenderer.renderAndSync(drawContext, mc, replay, exactTick, originX, originY, width, height, target.screenEffects, target.actions);

        GuiPovActionClip activeGui = (!spectator && target.actions && target.gui) ? GuiActionRenderer.findActiveGui(replay, exactTick) : null;
        boolean guiActive = activeGui != null;
        boolean hideEffectsForInventory = guiActive && GuiActionRenderer.isInventoryGui(activeGui);
        LiveActorState menuActor = target.gui ? target.liveActor : null;
        boolean menuBlocksCrosshair = MenuActionRenderer.blocksCrosshair(replay, exactTick, target.actions && target.gui, menuActor);

        PovHudRenderer.getInstance().render(
            drawContext,
            mc,
            replay,
            exactTick,
            originX,
            originY,
            width,
            height,
            target.hud,
            target.crosshair,
            target.firstPerson,
            guiActive,
            menuBlocksCrosshair,
            target.povClip,
            target.clipRelTick,
            target.liveActor
        );

        if (target.actions)
        {
            boolean hudVisible = target.hud && PovHudRenderer.resolveHudVisible(replay.keyframes.hud, exactTick);

            if (hudVisible)
            {
                Transform hudLayout = PovHudRenderer.resolveMasterLayout(replay.keyframes.hud, exactTick, target.povClip, target.clipRelTick);

                renderAnchored(drawContext, originX, originY + height, hudLayout,
                    () -> renderChat(drawContext, mc, target.film, replay, exactTick, originX, originY, width, height));

                if (!spectator)
                {
                    renderAnchored(drawContext, originX + width * 0.5F, originY, hudLayout,
                        () -> BossBarActionRenderer.render(drawContext, mc, replay, exactTick, originX, originY, width));
                    renderAnchored(drawContext, originX + width, originY, hudLayout,
                        () -> ToastActionRenderer.render(drawContext, mc, replay, exactTick, originX, originY, width));
                }
            }

            if (!spectator)
            {
                StatusEffectsActionRenderer.renderHud(drawContext, mc, replay, exactTick, originX, originY, width, hideEffectsForInventory, target.hud, target.povClip, target.clipRelTick);
            }

            if (activeGui != null)
            {
                GuiActionRenderer.GuiRenderBounds bounds = GuiActionRenderer.render(
                    drawContext, mc, replay, activeGui, exactTick, originX, originY, width, height, target.povClip, target.clipRelTick
                );

                if (hideEffectsForInventory && bounds != null)
                {
                    int sidebarX = bounds.right() + 2;
                    int availWidth = Math.max(0, originX + width - sidebarX);
                    float guiScale = target.povClip == null ? 1F : target.povClip.getEffectiveGuiScale(target.clipRelTick);

                    StatusEffectsActionRenderer.renderInventorySidebar(drawContext, mc, replay, exactTick, sidebarX, bounds.top(), availWidth, guiScale);
                }
            }
        }

        if (target.gui && (target.actions || MenuActionRenderer.isLiveDeathActive(target.liveActor, exactTick)))
        {
            MenuActionRenderer.render(drawContext, mc, replay, exactTick, originX, originY, width, height, target.povClip, target.clipRelTick, target.liveActor);
        }

        if (target.cursor)
        {
            boolean forceVisible = MenuActionRenderer.forcesCursor(replay, exactTick, target.actions && target.gui, menuActor);
            boolean forceHidden = MenuActionRenderer.hidesCursor(replay, exactTick, target.actions && target.gui, menuActor);

            PovCursorRenderer.render(drawContext, mc, replay, exactTick, originX, originY, width, height, forceVisible, forceHidden, activeGui, target.povClip, target.clipRelTick);
        }
    }


    private static void renderAnchored(DrawContext drawContext, float anchorX, float anchorY,
        Transform hudLayout, Runnable renderAction)
    {
        MatrixStack matrices = drawContext.getMatrices();

        HotbarLayoutTransform.pushAnchored(matrices, anchorX, anchorY, hudLayout);

        try
        {
            renderAction.run();
        }
        finally
        {
            matrices.pop();
        }
    }


    private static void renderChat(DrawContext drawContext, MinecraftClient mc, Project film, Character replay,
        float exactTick, int originX, int originY, int width, int height)
    {
        ChatPovActionClip activeChat = null;

        for (Clip clip : replay.povActions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof ChatPovActionClip chat)
            {
                if (activeChat == null || chat.layer.get() >= activeChat.layer.get())
                {
                    activeChat = chat;
                }
            }
        }

        boolean chatOpen = false;
        int scroll = 0;

        if (activeChat != null)
        {
            float rel = exactTick - activeChat.tick.get();

            chatOpen = !activeChat.chatBarVisible.isEmpty() && Boolean.TRUE.equals(activeChat.chatBarVisible.interpolate(rel));
            scroll = activeChat.chatScroll.isEmpty() ? 0 : activeChat.chatScroll.interpolate(rel);
        }

        ChatHistoryRenderer.render(drawContext, mc, film, replay, exactTick, originX, originY, width, height, chatOpen, scroll);

        if (activeChat != null && chatOpen)
        {
            float rel = exactTick - activeChat.tick.get();

            ChatInputBarRenderer.render(drawContext, mc, activeChat, rel, exactTick, originX, originY, width, height);

            boolean showRec = activeChat.showRecommendations.isEmpty() || Boolean.TRUE.equals(activeChat.showRecommendations.interpolate(rel));

            if (showRec)
            {
                String text = activeChat.chatText.isEmpty() ? "" : activeChat.chatText.interpolate(rel);
                int len = text == null ? 0 : text.length();
                int cursorPos = activeChat.chatCursorPos.isEmpty() ? len : activeChat.chatCursorPos.interpolate(rel);

                ChatCommandSuggestor.render(drawContext, mc, film, text, cursorPos, originX, originY, width, height);
            }
        }
    }


    private static OverlayTarget targetFromPlayback(PovPlaybackContext playback, float tickDelta)
    {
        float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, tickDelta);
        float exactTick = playback.replay.getTick(cursor);
        PovClip clip = playback.povClip;
        float rel = clip == null ? 0F : cursor - clip.tick.get();

        return new OverlayTarget(
            playback.film,
            playback.replay,
            exactTick,
            clip == null || clip.isHudActive(rel),
            clip == null || clip.isGuiActive(rel),
            clip == null || clip.isCrosshairActive(rel),
            clip == null || clip.isActionsActive(rel),
            clip == null || clip.isScreenEffectsActive(rel),
            clip == null || clip.isCursorActive(rel),
            clip == null || clip.getEffectivePerspective(rel) == 0,
            clip,
            rel,
            resolveLiveActorState(playback.replay)
        );
    }


    private static OverlayTarget resolveEditorTarget(UIProjectPanel filmPanel, Project film, float cursor)
    {
        int mode = filmPanel.getController().getRenderPovMode();

        if (mode == UIProjectController.CAMERA_MODE_POV)
        {
            Character replay = filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : null;

            if (replay == null)
            {
                replay = film.getFirstPersonReplay();
            }

            if (replay == null && !film.replays.getList().isEmpty())
            {
                replay = film.replays.getList().get(0);
            }

            if (replay == null)
            {
                return null;
            }

            int intCursor = (int) Math.floor(cursor);
            PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, intCursor);

            if (activeClip == null && filmPanel.cameraEditor != null && filmPanel.cameraEditor.getClip() instanceof PovClip selected && selected.isInside(intCursor))
            {
                activeClip = selected;
            }

            if (activeClip != null)
            {
                Character clipReplay = PovCameraClips.resolveReplay(film, activeClip);

                if (clipReplay != null && clipReplay != replay)
                {
                    activeClip = null;
                }
            }

            return new OverlayTarget(film, replay, replay.getTick(cursor), true, true, true, true, true, true, true, activeClip, activeClip == null ? 0F : cursor - activeClip.tick.get(), resolveLiveActorState(replay));
        }

        if (mode == UIProjectController.CAMERA_MODE_CAMERA)
        {
            PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

            if (activeClip == null)
            {
                return null;
            }

            Character replay = PovCameraClips.resolveReplay(film, activeClip);

            float rel = cursor - activeClip.tick.get();

            return replay == null ? null : new OverlayTarget(
                film,
                replay,
                replay.getTick(cursor),
                activeClip.isHudActive(rel),
                activeClip.isGuiActive(rel),
                activeClip.isCrosshairActive(rel),
                activeClip.isActionsActive(rel),
                activeClip.isScreenEffectsActive(rel),
                activeClip.isCursorActive(rel),
                activeClip.getEffectivePerspective(rel) == 0,
                activeClip,
                rel,
                resolveLiveActorState(replay)
            );
        }

        return null;
    }


    /**
     * Resolved POV overlay rendering target and per-layer {@link PovClip} output toggles.
     */
    public record OverlayTarget(
        Project film,
        Character replay,
        float exactTick,
        boolean hud,
        boolean gui,
        boolean crosshair,
        boolean actions,
        boolean screenEffects,
        boolean cursor,
        boolean firstPerson,
        PovClip povClip,
        float clipRelTick,
        LiveActorState liveActor
    )
    {
        public OverlayTarget(Project film, Character replay, float exactTick,
            boolean hud, boolean gui, boolean crosshair, boolean actions,
            boolean screenEffects, boolean cursor, boolean firstPerson)
        {
            this(film, replay, exactTick, hud, gui, crosshair, actions, screenEffects, cursor, firstPerson, null, 0F, null);
        }


        public OverlayTarget(Project film, Character replay, float exactTick,
            boolean hud, boolean gui, boolean crosshair, boolean actions,
            boolean screenEffects, boolean cursor, boolean firstPerson,
            PovClip povClip, float clipRelTick)
        {
            this(film, replay, exactTick, hud, gui, crosshair, actions, screenEffects, cursor, firstPerson, povClip, clipRelTick, null);
        }
    }
}
