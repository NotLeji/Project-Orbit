package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.BossBarPovActionClip;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders up to 9 stacked vanilla-style boss bars from active {@link BossBarPovActionClip} tracks
 * at {@code y = 12 + slot * 19}.
 */
public class BossBarActionRenderer
{
    public static final int MAX_BARS = 9;
    public static final int BAR_WIDTH = 182;
    public static final int BAR_HEIGHT = 5;
    public static final int BASE_Y = 12;
    public static final int ROW_STRIDE = 19;


    /**
     * Computes vertical Y position for boss bar slot {@code 0..8}.
     */
    public static int computeSlotY(int originY, int slot)
    {
        return originY + BASE_Y + slot * ROW_STRIDE;
    }


    /**
     * Renders up to 9 active boss bars for {@code replay} at {@code exactTick}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width)
    {
        if (drawContext == null || mc == null || replay == null)
        {
            return;
        }

        List<BossBarPovActionClip> active = new ArrayList<>();

        for (Clip clip : replay.povActions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof BossBarPovActionClip bossBar)
            {
                active.add(bossBar);
            }
        }

        if (active.isEmpty())
        {
            return;
        }

        active.sort(Comparator.comparingInt((BossBarPovActionClip b) -> b.layer.get()).thenComparingInt(b -> b.tick.get()));

        int count = Math.min(MAX_BARS, active.size());
        int barX = originX + width / 2 - BAR_WIDTH / 2;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (int slot = 0; slot < count; slot++)
        {
            BossBarPovActionClip clip = active.get(slot);
            float rel = exactTick - clip.tick.get();
            int y = computeSlotY(originY, slot);

            renderSingleBar(drawContext, mc, clip, rel, barX, y, originX + width / 2);
        }

        RenderSystem.disableBlend();
    }


    private static void renderSingleBar(DrawContext drawContext, MinecraftClient mc, BossBarPovActionClip clip,
        float rel, int x, int y, int centerX)
    {
        String color = clip.resolveColor(rel);
        String style = clip.resolveStyle(rel);
        float percent = clip.resolvePercent(rel);
        int fillWidth = Math.round(percent * BAR_WIDTH);

        Identifier bg = Identifier.ofVanilla("boss_bar/" + color + "_background");
        Identifier progress = Identifier.ofVanilla("boss_bar/" + color + "_progress");

        drawContext.drawGuiTexture(bg, x, y, BAR_WIDTH, BAR_HEIGHT);

        if (!"progress".equals(style))
        {
            drawContext.drawGuiTexture(Identifier.ofVanilla("boss_bar/" + style + "_background"), x, y, BAR_WIDTH, BAR_HEIGHT);
        }

        if (fillWidth > 0)
        {
            drawContext.drawGuiTexture(progress, BAR_WIDTH, BAR_HEIGHT, 0, 0, x, y, fillWidth, BAR_HEIGHT);

            if (!"progress".equals(style))
            {
                drawContext.drawGuiTexture(Identifier.ofVanilla("boss_bar/" + style + "_progress"), BAR_WIDTH, BAR_HEIGHT, 0, 0, x, y, fillWidth, BAR_HEIGHT);
            }
        }

        String name = clip.resolveName(rel);

        if (mc.textRenderer != null && !name.isEmpty())
        {
            int textW = mc.textRenderer.getWidth(name);

            drawContext.drawTextWithShadow(mc.textRenderer, name, centerX - textW / 2, y - 9, 0xFFFFFFFF);
        }
    }
}
