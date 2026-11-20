package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Orchestrates the fake POV HUD: master {@code hotbar_layout}, nested sub-layouts
 * ({@code slots}, {@code hearts}, {@code food}, {@code exp}), hotbar items, conditional left offhand,
 * {@link VitalsRenderer}, {@link HeldItemTooltipRenderer}, {@link PovCrosshairRenderer}, and
 * {@link AttackIndicatorRenderer}.
 */
public class PovHudRenderer
{
    public static final int HOTBAR_WIDTH = 182;
    public static final int HOTBAR_HEIGHT = 22;

    private static final Identifier HOTBAR_TEXTURE = Identifier.ofVanilla("hud/hotbar");
    private static final Identifier HOTBAR_SELECTION_TEXTURE = Identifier.ofVanilla("hud/hotbar_selection");
    private static final Identifier HOTBAR_OFFHAND_LEFT_TEXTURE = Identifier.ofVanilla("hud/hotbar_offhand_left");

    private static final PovHudRenderer INSTANCE = new PovHudRenderer();

    private final VitalsRenderer vitals = new VitalsRenderer();
    private final HeldItemTooltipRenderer tooltip = new HeldItemTooltipRenderer();


    public static PovHudRenderer getInstance()
    {
        return INSTANCE;
    }


    /**
     * Returns whether {@code hotbar_visible} evaluates to {@code true} (default {@code true}).
     */
    public static boolean resolveHudVisible(RecordedHudData hud, float exactTick)
    {
        if (hud == null || hud.visible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(hud.visible.interpolate(exactTick));
    }


    /**
     * Returns whether {@code hotbar_status_bars_visible} evaluates to {@code true} (default {@code true}).
     */
    public static boolean resolveStatusBarsVisible(RecordedHudData hud, float exactTick)
    {
        if (hud == null || hud.statusBarsVisible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(hud.statusBarsVisible.interpolate(exactTick));
    }


    /**
     * Returns whether {@code hotbar_crosshair} evaluates to {@code true} (default {@code true}).
     */
    public static boolean resolveCrosshairVisible(RecordedHudData hud, float exactTick)
    {
        if (hud == null || hud.crosshair.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(hud.crosshair.interpolate(exactTick));
    }


    /**
     * Returns whether the conditional left offhand slot should render ({@code !offhandEmpty}).
     */
    public static boolean shouldShowOffhandSlot(boolean offhandEmpty)
    {
        return !offhandEmpty;
    }


    /**
     * Computes the {@code 24x23} hotbar selection highlight X offset inside HUD space.
     */
    public static int computeSelectionX(int selectedSlot)
    {
        return selectedSlot * 20 - 1;
    }


    /**
     * Renders the POV HUD during {@code BBSRendering.onWorldRenderEnd()} for active playback or open film panel.
     */
    public static void renderWorldEnd()
    {
        if (PreviewSnap.active || PovHandRenderer.isInHandEditor())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getWindow() == null)
        {
            return;
        }

        RenderTarget target = resolveRenderTarget(mc);

        if (target == null)
        {
            return;
        }

        float scaledWidth = (float) (mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaleFactor());
        float scaledHeight = (float) (mc.getWindow().getFramebufferHeight() / mc.getWindow().getScaleFactor());
        int intWidth = Math.max(1, mc.getWindow().getScaledWidth());
        int intHeight = Math.max(1, mc.getWindow().getScaledHeight());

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
            INSTANCE.render(drawContext, mc, target.replay, target.exactTick, 0, 0, intWidth, intHeight, target.drawHud, target.drawCrosshair, target.firstPerson, false, false);
            drawContext.draw();
        }
        finally
        {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        }
    }


    private static RenderTarget resolveRenderTarget(MinecraftClient mc)
    {
        float tickDelta = mc.getRenderTickCounter().getTickDelta(false);
        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.replay != null)
        {
            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, tickDelta);
            boolean drawHud = playback.povClip == null || playback.povClip.hud.get();
            boolean firstPerson = playback.povClip == null || playback.povClip.perspective.get() == 0;
            boolean drawCrosshair = playback.povClip == null || playback.povClip.crosshair.get();

            return new RenderTarget(playback.replay, playback.replay.getTick(cursor), drawHud, drawCrosshair, firstPerson);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
        {
            Film film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return null;
            }

            int mode = filmPanel.getController().getPovMode();
            float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);

            if (mode == UIFilmController.CAMERA_MODE_POV)
            {
                Replay replay = resolveEditorReplay(filmPanel, film);

                return replay == null ? null : new RenderTarget(replay, replay.getTick(cursor), true, true, true);
            }

            if (mode == UIFilmController.CAMERA_MODE_CAMERA)
            {
                PovClip activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

                if (activeClip == null)
                {
                    return null;
                }

                Replay replay = PovCameraClips.resolveReplay(film, activeClip);

                return replay == null ? null : new RenderTarget(
                    replay,
                    replay.getTick(cursor),
                    activeClip.hud.get(),
                    activeClip.crosshair.get(),
                    activeClip.perspective.get() == 0
                );
            }
        }

        return null;
    }


    private static Replay resolveEditorReplay(UIFilmPanel filmPanel, Film film)
    {
        Replay replay = filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : null;

        if (replay == null)
        {
            replay = film.getFirstPersonReplay();
        }

        if (replay == null && !film.replays.getList().isEmpty())
        {
            replay = film.replays.getList().get(0);
        }

        return replay;
    }


    /**
     * Renders crosshair, attack indicator, hotbar slots, vitals, and held item tooltip for {@code replay}.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height,
        boolean clipHud, boolean clipCrosshair, boolean firstPerson,
        boolean guiActive, boolean menuBlocksCrosshair)
    {
        if (drawContext == null || replay == null)
        {
            return;
        }

        ReplayKeyframes keyframes = replay.keyframes;
        RecordedHudData hud = keyframes.hud;
        boolean hudVisible = resolveHudVisible(hud, exactTick);
        boolean crosshairVisible = resolveCrosshairVisible(hud, exactTick);

        if (PovCrosshairRenderer.shouldRender(clipHud && hudVisible, clipCrosshair && crosshairVisible, firstPerson, guiActive, menuBlocksCrosshair))
        {
            PovCrosshairRenderer.render(drawContext, originX, originY, width, height);
            AttackIndicatorRenderer.render(drawContext, mc, keyframes, exactTick, originX, originY, width, height);
        }

        if (!clipHud || !hudVisible)
        {
            return;
        }

        Transform masterLayout = hud.layout.isEmpty() ? Transform.DEFAULT : hud.layout.interpolate(exactTick);
        Transform slotsLayout = hud.slotsLayout.isEmpty() ? Transform.DEFAULT : hud.slotsLayout.interpolate(exactTick);
        boolean statusBarsVisible = resolveStatusBarsVisible(hud, exactTick);
        MatrixStack matrices = drawContext.getMatrices();

        HotbarLayoutTransform.pushMaster(matrices, originX, originY, width, height, masterLayout);

        HotbarLayoutTransform.pushSubLayout(matrices, slotsLayout, HotbarLayoutTransform.SLOTS_PIVOT_X, HotbarLayoutTransform.SLOTS_PIVOT_Y);
        this.renderHotbarSlots(drawContext, mc, keyframes, exactTick);
        matrices.pop();

        if (statusBarsVisible)
        {
            this.vitals.render(drawContext, mc, hud, exactTick);
        }

        this.tooltip.render(drawContext, mc, keyframes.getMainHandStack(exactTick), exactTick, statusBarsVisible, guiActive);

        matrices.pop();
    }


    private void renderHotbarSlots(DrawContext drawContext, MinecraftClient mc, ReplayKeyframes keyframes, float exactTick)
    {
        int selectedSlot = keyframes.getSelectedSlot(exactTick);
        ItemStack offhand = keyframes.offHand.isEmpty() ? ItemStack.EMPTY : keyframes.offHand.interpolate(exactTick, ItemStack.EMPTY);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        drawContext.drawGuiTexture(HOTBAR_TEXTURE, 0, 0, HOTBAR_WIDTH, HOTBAR_HEIGHT);
        drawContext.drawGuiTexture(HOTBAR_SELECTION_TEXTURE, computeSelectionX(selectedSlot), -1, 24, 23);

        if (shouldShowOffhandSlot(offhand.isEmpty()))
        {
            drawContext.drawGuiTexture(HOTBAR_OFFHAND_LEFT_TEXTURE, -29, -1, 29, 24);
        }

        RenderSystem.disableBlend();

        for (int i = 0; i < ReplayKeyframes.HOTBAR_SIZE; i++)
        {
            ItemStack stack = keyframes.hotbar.get(i).isEmpty() ? ItemStack.EMPTY : keyframes.hotbar.get(i).interpolate(exactTick, ItemStack.EMPTY);

            if (!stack.isEmpty())
            {
                this.renderSlotItem(drawContext, mc, stack, 3 + i * 20, 3);
            }
        }

        if (shouldShowOffhandSlot(offhand.isEmpty()))
        {
            this.renderSlotItem(drawContext, mc, offhand, -26, 3);
        }
    }


    private void renderSlotItem(DrawContext drawContext, MinecraftClient mc, ItemStack stack, int x, int y)
    {
        FormUtilsClient.getProvider().setUI(true);

        try
        {
            drawContext.drawItem(stack, x, y);

            if (mc != null && mc.textRenderer != null)
            {
                drawContext.drawItemInSlot(mc.textRenderer, stack, x, y);
            }
        }
        finally
        {
            FormUtilsClient.getProvider().setUI(false);
        }
    }


    private record RenderTarget(Replay replay, float exactTick, boolean drawHud, boolean drawCrosshair, boolean firstPerson)
    {}
}
