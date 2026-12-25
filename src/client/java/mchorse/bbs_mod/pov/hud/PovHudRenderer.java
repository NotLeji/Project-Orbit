package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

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
     * Insets texture atlas U/V coordinates slightly inward to avoid sampling neighboring sprites under fractional scaling.
     */
    public static float[] insetAtlasUv(float min, float max)
    {
        float span = Math.abs(max - min);

        if (span <= 1.0E-6F)
        {
            return new float[] {min, max};
        }

        float eps = Math.min(2.0E-6F, span * 0.0005F);

        return max > min ? new float[] {min + eps, max - eps} : new float[] {min - eps, max + eps};
    }


    /**
     * Resolves the combined HUD master transform from recorded keyframes and optional {@link PovClip} overrides.
     */
    public static Transform resolveMasterLayout(RecordedHudData hud, float exactTick, PovClip povClip, float clipRelTick)
    {
        Transform masterLayout = (hud == null || hud.layout.isEmpty()) ? Transform.DEFAULT : hud.layout.interpolate(exactTick);

        if (povClip != null)
        {
            masterLayout = povClip.applyHudTransform(masterLayout, clipRelTick);
        }

        return masterLayout;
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
     * Resolves recorded Auto HUD mode ({@link PovClip#HUD_MODE_SURVIVAL}..{@link PovClip#HUD_MODE_SPECTATOR}),
     * falling back to {@code hotbar_status_bars_visible} on legacy recordings without {@code hotbar_game_mode}.
     */
    public static int resolveAutoGameMode(RecordedHudData hud, float exactTick)
    {
        if (hud != null && !hud.gameMode.isEmpty())
        {
            return MathUtils.clamp(hud.gameMode.interpolate(exactTick), PovClip.HUD_MODE_SURVIVAL, PovClip.HUD_MODE_SPECTATOR);
        }

        return resolveStatusBarsVisible(hud, exactTick) ? PovClip.HUD_MODE_SURVIVAL : PovClip.HUD_MODE_CREATIVE;
    }


    /**
     * Resolves effective HUD game mode ({@link PovClip#HUD_MODE_SURVIVAL}..{@link PovClip#HUD_MODE_SPECTATOR})
     * from {@code povClip} and {@code replay}.
     */
    public static int resolveEffectiveGameMode(PovClip povClip, float clipRelTick, Character replay, float exactTick)
    {
        return resolveEffectiveGameMode(povClip, clipRelTick, replay == null ? null : replay.keyframes.hud, exactTick);
    }


    /**
     * Resolves effective HUD game mode ({@link PovClip#HUD_MODE_SURVIVAL}..{@link PovClip#HUD_MODE_SPECTATOR})
     * from {@code povClip} and recorded {@code hud} channels.
     */
    public static int resolveEffectiveGameMode(PovClip povClip, float clipRelTick, RecordedHudData hud, float exactTick)
    {
        int hudGameMode = povClip == null ? PovClip.HUD_MODE_AUTO : povClip.getEffectiveHudGameMode(clipRelTick);

        if (hudGameMode != PovClip.HUD_MODE_AUTO)
        {
            return hudGameMode;
        }

        return hud == null ? PovClip.HUD_MODE_SURVIVAL : resolveAutoGameMode(hud, exactTick);
    }


    /**
     * Returns whether effective POV HUD mode evaluates to Spectator.
     */
    public static boolean isSpectatorMode(PovClip povClip, float clipRelTick, Character replay, float exactTick)
    {
        return resolveEffectiveGameMode(povClip, clipRelTick, replay, exactTick) == PovClip.HUD_MODE_SPECTATOR;
    }


    /**
     * Returns whether effective POV HUD mode evaluates to Spectator from recorded {@code hud} channels.
     */
    public static boolean isSpectatorMode(PovClip povClip, float clipRelTick, RecordedHudData hud, float exactTick)
    {
        return resolveEffectiveGameMode(povClip, clipRelTick, hud, exactTick) == PovClip.HUD_MODE_SPECTATOR;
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
     * Renders crosshair, attack indicator, hotbar slots, vitals, and held item tooltip for {@code replay}.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height,
        boolean clipHud, boolean clipCrosshair, boolean firstPerson,
        boolean guiActive, boolean menuBlocksCrosshair)
    {
        this.render(drawContext, mc, replay, exactTick, originX, originY, width, height,
            clipHud, clipCrosshair, firstPerson, guiActive, menuBlocksCrosshair, null, 0F);
    }


    /**
     * Renders crosshair, attack indicator, hotbar slots, vitals, and held item tooltip for {@code replay}
     * with optional {@link PovClip} HUD scale and offset overrides.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height,
        boolean clipHud, boolean clipCrosshair, boolean firstPerson,
        boolean guiActive, boolean menuBlocksCrosshair,
        PovClip povClip, float clipRelTick)
    {
        this.render(drawContext, mc, replay, exactTick, originX, originY, width, height,
            clipHud, clipCrosshair, firstPerson, guiActive, menuBlocksCrosshair, povClip, clipRelTick, null);
    }


    /**
     * Renders crosshair, attack indicator, hotbar slots, vitals, and held item tooltip for {@code replay}
     * with optional {@link PovClip} overrides and live server {@link LiveActorState}.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height,
        boolean clipHud, boolean clipCrosshair, boolean firstPerson,
        boolean guiActive, boolean menuBlocksCrosshair,
        PovClip povClip, float clipRelTick, LiveActorState liveActor)
    {
        if (drawContext == null || replay == null)
        {
            return;
        }

        CharacterKeyframes keyframes = replay.keyframes;
        RecordedHudData hud = keyframes.hud;
        boolean hudVisible = resolveHudVisible(hud, exactTick);

        if (!clipHud || !hudVisible)
        {
            return;
        }

        int effectiveMode = resolveEffectiveGameMode(povClip, clipRelTick, replay, exactTick);
        boolean spectator = effectiveMode == PovClip.HUD_MODE_SPECTATOR;
        boolean crosshairVisible = resolveCrosshairVisible(hud, exactTick);
        Transform masterLayout = resolveMasterLayout(hud, exactTick, povClip, clipRelTick);
        MatrixStack matrices = drawContext.getMatrices();

        if (PovCrosshairRenderer.shouldRender(true, clipCrosshair && crosshairVisible, firstPerson, guiActive, menuBlocksCrosshair))
        {
            HotbarLayoutTransform.pushAnchored(matrices, originX + Math.round(width * 0.5F), originY + Math.round(height * 0.5F), masterLayout);

            try
            {
                PovCrosshairRenderer.render(drawContext, originX, originY, width, height);

                if (!spectator)
                {
                    AttackIndicatorRenderer.render(drawContext, mc, keyframes, exactTick, originX, originY, width, height);
                }
            }
            finally
            {
                matrices.pop();
            }
        }

        if (spectator)
        {
            return;
        }

        Transform slotsLayout = hud.slotsLayout.isEmpty() ? Transform.DEFAULT : hud.slotsLayout.interpolate(exactTick);
        boolean statusBarsVisible = effectiveMode == PovClip.HUD_MODE_SURVIVAL || effectiveMode == PovClip.HUD_MODE_HARDCORE;

        HotbarLayoutTransform.pushMaster(matrices, originX, originY, width, height, masterLayout);

        HotbarLayoutTransform.pushSubLayout(matrices, slotsLayout, HotbarLayoutTransform.SLOTS_PIVOT_X, HotbarLayoutTransform.SLOTS_PIVOT_Y);
        this.renderHotbarSlots(drawContext, mc, keyframes, exactTick);
        matrices.pop();

        if (statusBarsVisible)
        {
            this.vitals.render(drawContext, mc, hud, exactTick, povClip, clipRelTick, liveActor);
        }

        this.tooltip.render(drawContext, mc, keyframes.getMainHandStack(exactTick), exactTick, statusBarsVisible, guiActive);

        matrices.pop();
    }


    private void renderHotbarSlots(DrawContext drawContext, MinecraftClient mc, CharacterKeyframes keyframes, float exactTick)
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

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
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
}
