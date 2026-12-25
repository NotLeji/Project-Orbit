package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.gui.GuiStandardLayoutRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.Transform;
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

    public static final int GAME_MENU_WIDTH = 204;
    public static final int GAME_MENU_HEIGHT = 140;
    public static final int DEATH_MENU_WIDTH = 200;
    public static final int DEATH_MENU_HEIGHT = 122;
    public static final int SLEEP_BUTTON_WIDTH = 200;
    public static final int SLEEP_BUTTON_HEIGHT = 20;


    /**
     * Computes the centered widget bounding box {@code [x, y, w, h]} used to pivot menu transforms.
     */
    public static int[] computeMenuBox(String type, int originX, int originY, int width, int height)
    {
        if (MenuPovActionClip.MENU_DEATH.equals(type))
        {
            int boxX = originX + (width - DEATH_MENU_WIDTH) / 2;
            int boxY = originY + (height - DEATH_MENU_HEIGHT) / 2;

            return new int[] {boxX, boxY, DEATH_MENU_WIDTH, DEATH_MENU_HEIGHT};
        }

        if (MenuPovActionClip.MENU_SLEEP.equals(type))
        {
            int boxX = originX + (width - SLEEP_BUTTON_WIDTH) / 2;
            int boxY = originY + height - 40;

            return new int[] {boxX, boxY, SLEEP_BUTTON_WIDTH, SLEEP_BUTTON_HEIGHT};
        }

        int boxX = originX + (width - GAME_MENU_WIDTH) / 2;
        int boxY = originY + (height - GAME_MENU_HEIGHT) / 2;

        return new int[] {boxX, boxY, GAME_MENU_WIDTH, GAME_MENU_HEIGHT};
    }


    /**
     * Resolves the highest-layer enabled {@link MenuPovActionClip} for {@code replay} at {@code exactTick}.
     */
    public static MenuPovActionClip findActiveMenu(Character replay, float exactTick)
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
     * Returns whether a live actor death state should display a POV Death Screen at {@code exactTick}.
     */
    public static boolean isLiveDeathActive(LiveActorState liveActor, float exactTick)
    {
        return liveActor != null && liveActor.isDeadAt(exactTick);
    }


    /**
     * Resolves the Death Screen message in priority order: {@link PovClip} override, recorded
     * {@link MenuPovActionClip} message, then live {@code ActorEntity} death message.
     */
    public static String resolveDeathScreenMessage(String clipCustomMessage, String menuMessage, String liveActorMessage)
    {
        if (clipCustomMessage != null && !clipCustomMessage.isEmpty())
        {
            return clipCustomMessage;
        }

        if (menuMessage != null && !menuMessage.isEmpty())
        {
            return menuMessage;
        }

        return liveActorMessage != null && !liveActorMessage.isEmpty() ? liveActorMessage : "";
    }


    /**
     * Returns whether an active menu currently blocks the crosshair.
     */
    public static boolean blocksCrosshair(Character replay, float exactTick, boolean actionsEnabled)
    {
        return blocksCrosshair(replay, exactTick, actionsEnabled, null);
    }


    /**
     * Returns whether an active menu or live actor death screen currently blocks the crosshair.
     */
    public static boolean blocksCrosshair(Character replay, float exactTick, boolean actionsEnabled, LiveActorState liveActor)
    {
        if (isLiveDeathActive(liveActor, exactTick))
        {
            return true;
        }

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
    public static boolean hidesCursor(Character replay, float exactTick, boolean actionsEnabled)
    {
        return hidesCursor(replay, exactTick, actionsEnabled, null);
    }


    /**
     * Returns whether an active menu suppresses cursor rendering while no live death screen is shown.
     */
    public static boolean hidesCursor(Character replay, float exactTick, boolean actionsEnabled, LiveActorState liveActor)
    {
        if (isLiveDeathActive(liveActor, exactTick) || !actionsEnabled)
        {
            return false;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);

        return menu != null && !menu.isCursorVisible(exactTick - menu.tick.get());
    }


    /**
     * Returns whether an active menu wants the cursor forced visible even when {@code cursorVisible} channel is off.
     */
    public static boolean forcesCursor(Character replay, float exactTick, boolean actionsEnabled)
    {
        return forcesCursor(replay, exactTick, actionsEnabled, null);
    }


    /**
     * Returns whether an active menu or live actor death screen wants the cursor forced visible.
     */
    public static boolean forcesCursor(Character replay, float exactTick, boolean actionsEnabled, LiveActorState liveActor)
    {
        if (isLiveDeathActive(liveActor, exactTick))
        {
            return true;
        }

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
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height)
    {
        render(drawContext, mc, replay, exactTick, originX, originY, width, height, null, 0F, null);
    }


    /**
     * Renders the top active menu overlay for {@code replay} at {@code exactTick},
     * applying {@link PovClip} GUI scale and offset transforms to menu controls.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height, PovClip povClip, float clipRelTick)
    {
        render(drawContext, mc, replay, exactTick, originX, originY, width, height, povClip, clipRelTick, null);
    }


    /**
     * Renders the active {@link MenuPovActionClip} overlay or synthesized live {@link LiveActorState}
     * Death Screen for {@code replay} at {@code exactTick}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int originX, int originY, int width, int height, PovClip povClip, float clipRelTick, LiveActorState liveActor)
    {
        if (drawContext == null || mc == null)
        {
            return;
        }

        MenuPovActionClip menu = findActiveMenu(replay, exactTick);
        boolean liveDeath = menu == null && isLiveDeathActive(liveActor, exactTick);

        if (menu == null && !liveDeath)
        {
            return;
        }

        drawContext.draw();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        float rel = menu != null ? exactTick - menu.tick.get() : 0F;
        String type = liveDeath ? MenuPovActionClip.MENU_DEATH : menu.menuType.get();
        Transform guiLayout = povClip != null ? povClip.applyGuiTransform(Transform.DEFAULT, clipRelTick) : Transform.DEFAULT;
        int[] box = computeMenuBox(type, originX, originY, width, height);
        float bgOpacity = menu != null ? menu.resolveBgOpacity(rel) : 1F;
        float sleepProgress = menu != null ? menu.resolveSleepProgress(rel) : 1F;

        renderBackgroundDim(drawContext, bgOpacity, sleepProgress, type, originX, originY, width, height);
        GuiStandardLayoutRenderer.pushGuiTransform(drawContext, box[0], box[1], box[2], box[3], guiLayout, 1F);

        try
        {
            if (MenuPovActionClip.MENU_DEATH.equals(type))
            {
                String clipMsg = povClip != null ? povClip.getEffectiveDeathMessage(clipRelTick) : "";
                String menuMsg = menu != null ? menu.resolveDeathMessage(rel) : "";
                String liveMsg = liveActor != null ? liveActor.deathMessage : "";
                String deathMsg = resolveDeathScreenMessage(clipMsg, menuMsg, liveMsg);

                if (replay != null && mc.player != null && !replay.nameTag.get().isEmpty())
                {
                    deathMsg = ChatMorphHelper.replacePlayerName(deathMsg, mc.player.getName().getString(), replay.nameTag.get());
                }
                int score = menu != null ? menu.score.get() : 0;
                boolean buttonsActive = menu != null ? menu.isButtonsActive(rel) : liveActor.getDeathAge(exactTick) >= 20;

                renderDeathScreenBody(drawContext, mc, deathMsg, score, buttonsActive, box[0], box[1], box[2]);
            }
            else if (MenuPovActionClip.MENU_SLEEP.equals(type))
            {
                renderSleepScreenBody(drawContext, mc, menu, rel, box[0], box[1]);
            }
            else
            {
                renderGameMenuBody(drawContext, mc, box[0], box[1], box[2]);
            }
        }
        finally
        {
            GuiStandardLayoutRenderer.popGuiTransform(drawContext);
        }
    }


    private static void renderBackgroundDim(DrawContext drawContext, float bgOpacity, float sleepProgress,
        String type, int originX, int originY, int width, int height)
    {
        if (MenuPovActionClip.MENU_DEATH.equals(type))
        {
            int topColor = (Math.round(96F * bgOpacity) << 24) | 0x00500000;
            int bottomColor = (Math.round(128F * bgOpacity) << 24) | 0x00500000;

            drawContext.fillGradient(originX, originY, originX + width, originY + height, topColor, bottomColor);
        }
        else if (MenuPovActionClip.MENU_SLEEP.equals(type))
        {
            int alpha = MathUtils.clamp(Math.round(220F * sleepProgress), 0, 255);

            drawContext.fill(originX, originY, originX + width, originY + height, (alpha << 24) | 0x00101020);
        }
        else
        {
            int bgAlpha = MathUtils.clamp(Math.round(bgOpacity * 180F), 0, 255);

            drawContext.fill(originX, originY, originX + width, originY + height, bgAlpha << 24);
        }

        drawContext.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }


    private static void renderGameMenuBody(DrawContext drawContext, MinecraftClient mc,
        int boxX, int boxY, int boxW)
    {
        TextRenderer font = mc.textRenderer;
        int centerX = boxX + boxW / 2;

        if (font != null)
        {
            drawContext.drawCenteredTextWithShadow(font, "Game Menu", centerX, boxY, 0xFFFFFFFF);
        }

        drawFakeButton(drawContext, font, boxX, boxY + 24, 204, 20, "Back to Game", true);
        drawFakeButton(drawContext, font, boxX, boxY + 48, 98, 20, "Advancements", true);
        drawFakeButton(drawContext, font, boxX + 106, boxY + 48, 98, 20, "Statistics", true);
        drawFakeButton(drawContext, font, boxX, boxY + 72, 98, 20, "Give Feedback", true);
        drawFakeButton(drawContext, font, boxX + 106, boxY + 72, 98, 20, "Report Bugs", true);
        drawFakeButton(drawContext, font, boxX, boxY + 96, 98, 20, "Options...", true);
        drawFakeButton(drawContext, font, boxX + 106, boxY + 96, 98, 20, "Open to LAN", true);
        drawFakeButton(drawContext, font, boxX, boxY + 120, 204, 20, "Save and Quit to Title", true);
    }


    private static void renderDeathScreenBody(DrawContext drawContext, MinecraftClient mc, String deathMsg,
        int score, boolean active, int boxX, int boxY, int boxW)
    {
        TextRenderer font = mc.textRenderer;
        int centerX = boxX + boxW / 2;

        if (font != null)
        {
            MatrixStack matrices = drawContext.getMatrices();

            matrices.push();
            matrices.translate(centerX, boxY, 0F);
            matrices.scale(2F, 2F, 1F);
            drawContext.drawCenteredTextWithShadow(font, "You Died!", 0, 0, 0xFFFFFFFF);
            matrices.pop();

            if (deathMsg != null && !deathMsg.isEmpty())
            {
                drawContext.drawCenteredTextWithShadow(font, deathMsg, centerX, boxY + 34, 0xFFFFFFFF);
            }

            drawContext.drawCenteredTextWithShadow(font, "Score: §e" + score, centerX, boxY + 49, 0xFFFFFFFF);
        }

        drawFakeButton(drawContext, font, boxX, boxY + 78, 200, 20, "Respawn", active);
        drawFakeButton(drawContext, font, boxX, boxY + 102, 200, 20, "Title Screen", active);
    }


    private static void renderSleepScreenBody(DrawContext drawContext, MinecraftClient mc, MenuPovActionClip menu,
        float rel, int boxX, int boxY)
    {
        if (menu.isLeaveBedVisible(rel))
        {
            drawFakeButton(drawContext, mc.textRenderer, boxX, boxY, SLEEP_BUTTON_WIDTH, SLEEP_BUTTON_HEIGHT, "Leave Bed", true);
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
