package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.ColorHelper;

/**
 * Renders the held item name tooltip above the fake hotbar, fading over {@code 40 * notificationDisplayTime} ticks.
 */
public class HeldItemTooltipRenderer
{
    public static final float BASE_FADE_TICKS = 40F;
    public static final int STATUS_BARS_OFFSET_Y = 59;
    public static final int NO_STATUS_BARS_SHIFT_Y = 14;

    private ItemStack lastStack;
    private float changeTick;
    private boolean initialized;


    /**
     * Computes maximum fade duration in ticks from {@code notificationDisplayTime}.
     */
    public static float computeMaxFadeTicks(float notificationDisplayTime)
    {
        return Math.max(0F, BASE_FADE_TICKS * notificationDisplayTime);
    }


    /**
     * Computes vanilla {@code 0..255} alpha from remaining tooltip fade ticks.
     */
    public static int computeAlpha(float remainingTicks)
    {
        if (remainingTicks <= 0F)
        {
            return 0;
        }

        return Math.min(255, Math.round(remainingTicks * 256F / 10F));
    }


    /**
     * Computes the tooltip Y coordinate in screen/HUD pixels, shifting {@code +14} downward when status bars are hidden.
     */
    public static int computeTooltipY(int baseHeight, boolean statusBarsVisible)
    {
        return baseHeight - STATUS_BARS_OFFSET_Y + (statusBarsVisible ? 0 : NO_STATUS_BARS_SHIFT_Y);
    }


    /**
     * Returns whether the held item tooltip should draw for the current state.
     */
    public static boolean shouldRender(boolean stackEmpty, int alpha, boolean guiActive)
    {
        return !stackEmpty && alpha > 0 && !guiActive;
    }


    /**
     * Resets tracked held-item fade state.
     */
    public void reset()
    {
        this.lastStack = null;
        this.changeTick = 0F;
        this.initialized = false;
    }


    /**
     * Updates stack change tracking and draws the tooltip if visible and non-empty.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, ItemStack currentStack, float exactTick, boolean statusBarsVisible, boolean guiActive)
    {
        ItemStack safeStack = currentStack == null ? ItemStack.EMPTY : currentStack;

        if (safeStack.isEmpty())
        {
            this.lastStack = null;
            this.initialized = true;

            return;
        }

        if (!this.initialized || this.lastStack == null || !ItemStack.areItemsAndComponentsEqual(this.lastStack, safeStack) || exactTick < this.changeTick)
        {
            this.lastStack = safeStack.copy();
            this.changeTick = exactTick;
            this.initialized = true;
        }

        float notifyScale = mc != null && mc.options != null ? mc.options.getNotificationDisplayTime().getValue().floatValue() : 1F;
        float maxFade = computeMaxFadeTicks(notifyScale);
        float remaining = maxFade - Math.max(0F, exactTick - this.changeTick);
        int alpha = computeAlpha(remaining);

        if (!shouldRender(safeStack.isEmpty(), alpha, guiActive) || mc == null || mc.textRenderer == null)
        {
            return;
        }

        TextRenderer textRenderer = mc.textRenderer;
        MutableText text = Text.empty().append(safeStack.getName()).formatted(safeStack.getRarity().getFormatting());

        if (safeStack.contains(DataComponentTypes.CUSTOM_NAME))
        {
            text.formatted(Formatting.ITALIC);
        }

        int width = textRenderer.getWidth(text);
        int x = (182 - width) / 2;
        int y = computeTooltipY(22, statusBarsVisible);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawContext.drawTextWithBackground(textRenderer, text, x, y, width, ColorHelper.Argb.withAlpha(alpha, 0xFFFFFF));
        RenderSystem.disableBlend();
    }
}
