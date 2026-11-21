package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Renders POV {@link MenuPovActionClip} overlays ({@code game_menu}, {@code death}, {@code sleep})
 * and supplies crosshair/cursor visibility gates.
 */
public class MenuActionRenderer
{
    private static final Identifier BUTTON_TEX = Identifier.ofVanilla("widget/button");
    private static final Identifier BUTTON_DISABLED_TEX = Identifier.ofVanilla("widget/button_disabled");


    /**
     * Resolves the highest-layer enabled {@link MenuPovActionClip} for {@code replay} at {@code exactTick}.
     */
    public static MenuPovActionClip findActiveMenu(Replay replay, float exactTick)
    {
        if (replay == null)
        {
            return null;
        }

        List<Clip> clips = replay.povActions.getClips((int) Math.floor(exactTick));
        MenuPovActionClip top = null;

        for (Clip clip : clips)
        {
            if (clip.enabled.get() && clip instanceof MenuPovActionClip menu)
            {
                if (top == null || menu.layer.get() >= top.layer.get())
                {
                    top = menu;
                }
            }
        }

        return top;
    }


    /**
     * Returns whether an active menu currently blocks the crosshair.
     */
    public static boolean blocksCrosshair(Replay replay, float exactTick, boolean actionsEnabled)
    {
        if (!actionsEnabled)
        {
            return false;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);

        return menu != null && menu.blocksCrosshair(exactTick - menu.tick.get());
    }


    /**
     * Returns whether an active menu explicitly suppresses cursor rendering (e.g. {@code sleep} without {@code leave_bed}).
     */
    public static boolean hidesCursor(Replay replay, float exactTick, boolean actionsEnabled)
    {
        if (!actionsEnabled)
        {
            return false;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);

        return menu != null && !menu.isCursorVisible(exactTick - menu.tick.get());
    }


    /**
     * Returns whether an active menu wants the cursor forced visible even when {@code cursorVisible} channel is off.
     */
    public static boolean forcesCursor(Replay replay, float exactTick, boolean actionsEnabled)
    {
        if (!actionsEnabled)
        {
            return false;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);

        return menu != null && menu.isCursorVisible(exactTick - menu.tick.get());
    }


    /**
     * Renders the top active menu overlay for {@code replay} at {@code exactTick}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, int height)
    {
        if (drawContext == null || mc == null)
        {
            return;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);

        if (menu == null)
        {
            return;
        }

        drawContext.draw();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        float rel = exactTick - menu.tick.get();
        String type = menu.menuType.get();

        if (MenuPovActionClip.MENU_DEATH.equals(type))
        {
            renderDeathScreen(drawContext, mc, menu, rel, originX, originY, width, height);
        }
        else if (MenuPovActionClip.MENU_SLEEP.equals(type))
        {
            renderSleepScreen(drawContext, mc, menu, rel, originX, originY, width, height);
        }
        else
        {
            renderGameMenu(drawContext, mc, menu, rel, originX, originY, width, height);
        }
    }


    private static void renderGameMenu(DrawContext drawContext, MinecraftClient mc, MenuPovActionClip menu,
        float rel, int originX, int originY, int width, int height)
    {
        int bgAlpha = MathUtils.clamp(Math.round(menu.resolveBgOpacity(rel) * 180F), 0, 255);

        drawContext.fill(originX, originY, originX + width, originY + height, bgAlpha << 24);

        TextRenderer font = mc.textRenderer;
        int centerX = originX + width / 2;
        int topY = originY + height / 4;

        if (font != null)
        {
            drawContext.drawCenteredTextWithShadow(font, "Game Menu", centerX, topY - 16, 0xFFFFFFFF);
        }

        drawFakeButton(drawContext, font, centerX - 102, topY + 8, 204, 20, "Back to Game", true);
        drawFakeButton(drawContext, font, centerX - 102, topY + 32, 98, 20, "Advancements", true);
        drawFakeButton(drawContext, font, centerX + 4, topY + 32, 98, 20, "Statistics", true);
        drawFakeButton(drawContext, font, centerX - 102, topY + 56, 98, 20, "Give Feedback", true);
        drawFakeButton(drawContext, font, centerX + 4, topY + 56, 98, 20, "Report Bugs", true);
        drawFakeButton(drawContext, font, centerX - 102, topY + 80, 98, 20, "Options...", true);
        drawFakeButton(drawContext, font, centerX + 4, topY + 80, 98, 20, "Open to LAN", true);
        drawFakeButton(drawContext, font, centerX - 102, topY + 104, 204, 20, "Save and Quit to Title", true);
    }


    private static void renderDeathScreen(DrawContext drawContext, MinecraftClient mc, MenuPovActionClip menu,
        float rel, int originX, int originY, int width, int height)
    {
        float opacity = menu.resolveBgOpacity(rel);
        int topColor = (Math.round(96F * opacity) << 24) | 0x00500000;
        int bottomColor = (Math.round(128F * opacity) << 24) | 0x00500000;

        drawContext.fillGradient(originX, originY, originX + width, originY + height, topColor, bottomColor);

        TextRenderer font = mc.textRenderer;
        int centerX = originX + width / 2;

        if (font != null)
        {
            MatrixStack matrices = drawContext.getMatrices();

            matrices.push();
            matrices.scale(2F, 2F, 1F);
            drawContext.drawCenteredTextWithShadow(font, "You Died!", centerX / 2, (originY + 30) / 2, 0xFFFFFFFF);
            matrices.pop();

            String deathMsg = menu.resolveDeathMessage(rel);

            if (!deathMsg.isEmpty())
            {
                drawContext.drawCenteredTextWithShadow(font, deathMsg, centerX, originY + 85, 0xFFFFFFFF);
            }

            drawContext.drawCenteredTextWithShadow(font, "Score: §e" + menu.score.get(), centerX, originY + 100, 0xFFFFFFFF);
        }

        boolean active = menu.isButtonsActive(rel);

        drawFakeButton(drawContext, font, centerX - 100, originY + height / 4 + 72, 200, 20, "Respawn", active);
        drawFakeButton(drawContext, font, centerX - 100, originY + height / 4 + 96, 200, 20, "Title Screen", active);
    }


    private static void renderSleepScreen(DrawContext drawContext, MinecraftClient mc, MenuPovActionClip menu,
        float rel, int originX, int originY, int width, int height)
    {
        int alpha = MathUtils.clamp(Math.round(220F * menu.resolveSleepProgress(rel)), 0, 255);

        drawContext.fill(originX, originY, originX + width, originY + height, (alpha << 24) | 0x00101020);

        if (menu.isLeaveBedVisible(rel))
        {
            int centerX = originX + width / 2;

            drawFakeButton(drawContext, mc.textRenderer, centerX - 100, originY + height - 40, 200, 20, "Leave Bed", true);
        }
    }


    private static void drawFakeButton(DrawContext drawContext, TextRenderer font, int x, int y, int w, int h, String label, boolean active)
    {
        drawContext.drawGuiTexture(active ? BUTTON_TEX : BUTTON_DISABLED_TEX, x, y, w, h);

        if (font != null)
        {
            int textColor = active ? 0xFFFFFFFF : 0xFFA0A0A0;

            drawContext.drawCenteredTextWithShadow(font, label, x + w / 2, y + (h - 8) / 2, textColor);
        }
    }
}
