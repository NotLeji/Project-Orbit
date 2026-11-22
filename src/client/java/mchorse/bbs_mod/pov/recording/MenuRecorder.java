package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mixin.client.DeathScreenPovAccessor;
import mchorse.bbs_mod.pov.actions.MenuPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.overlay.ChatMorphHelper;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Captures {@link MenuPovActionClip} tracks ({@code game_menu}, {@code death}, {@code sleep}
 * including the {@code 100..110} sleep fadeout after {@link SleepingChatScreen} closes while
 * {@code sleepTimer > 0}) and sub-tick cursor motion while a menu is open.
 */
public class MenuRecorder
{
    private static final float CURSOR_TICK_THRESHOLD = 0.05F;
    private static final float CURSOR_POS_THRESHOLD = 0.005F;
    private static final float CURSOR_HOLD_OFFSET = 0.05F;

    private MenuPovActionClip activeClip;
    private String activeType = "";
    private boolean lastButtonsActive;
    private boolean lastLeaveBed;
    private boolean lastCursorVisible;
    private float lastSleepProgress = -1F;
    private String lastDeathMessage = "";

    private boolean hasCursor;
    private float lastCursorSampleTick = -1F;
    private float lastCursorTx;
    private float lastCursorTy;
    private String actorName = "";


    /**
     * Computes vanilla {@code 0..100..110} sleep overlay progress in {@code [0, 1]}.
     */
    public static float computeSleepProgress(int sleepTimer)
    {
        if (sleepTimer <= 0)
        {
            return 0F;
        }

        float progress = sleepTimer / 100F;

        if (progress > 1F)
        {
            progress = 1F - (sleepTimer - 100F) / 10F;
        }

        return MathUtils.clamp(progress, 0F, 1F);
    }


    /**
     * Captures active menu state at {@code tick} when {@code bake_actions} is enabled.
     */
    public void capture(MinecraftClient mc, ClientPlayerEntity player, RecordedPovActions actions, RecordedHudData hud, int tick)
    {
        if (mc == null || player == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            this.closeActiveClip(hud, tick);

            return;
        }

        Screen screen = mc.currentScreen;
        int sleepTimer = player.getSleepTimer();
        String detectedType = resolveMenuType(screen, sleepTimer);

        if (detectedType == null)
        {
            this.closeActiveClip(hud, tick);

            return;
        }

        if (this.activeClip == null || !detectedType.equals(this.activeType))
        {
            this.closeActiveClip(hud, tick);
            this.openClip(mc, player, actions, detectedType, screen, sleepTimer, tick);
        }
        else
        {
            this.updateClip(mc, player, screen, sleepTimer, tick);
        }

        this.updateCursorState(mc, hud, screen, detectedType, tick);
    }


    /**
     * Samples sub-tick cursor coordinates while an interactive menu screen is open.
     */
    public void sampleCursor(MinecraftClient mc, RecordedHudData hud, float exactTick)
    {
        if (mc == null || hud == null || this.activeClip == null || mc.getWindow() == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        boolean showCursor = this.shouldShowCursor(mc.currentScreen, this.activeType);

        if (!showCursor)
        {
            return;
        }

        if (this.hasCursor && exactTick - this.lastCursorSampleTick <= CURSOR_TICK_THRESHOLD)
        {
            return;
        }

        int scaledW = Math.max(1, mc.getWindow().getScaledWidth());
        int scaledH = Math.max(1, mc.getWindow().getScaledHeight());
        double mouseX = mc.mouse.getX() * scaledW / Math.max(1, mc.getWindow().getWidth());
        double mouseY = mc.mouse.getY() * scaledH / Math.max(1, mc.getWindow().getHeight());
        float tx = (float) ((mouseX - scaledW * 0.5D) / HotbarLayoutTransform.PIXELS_PER_UNIT);
        float ty = (float) ((scaledH * 0.5D - mouseY) / HotbarLayoutTransform.PIXELS_PER_UNIT);

        if (this.hasCursor && Math.abs(tx - this.lastCursorTx) <= CURSOR_POS_THRESHOLD && Math.abs(ty - this.lastCursorTy) <= CURSOR_POS_THRESHOLD)
        {
            return;
        }

        if (!this.hasCursor && exactTick > CURSOR_HOLD_OFFSET)
        {
            Transform hold = new Transform();

            hold.translate.set(tx, ty, 0F);
            PovActionClip.linear(hud.cursorLayout, Math.max(0F, exactTick - CURSOR_HOLD_OFFSET), hold);
        }

        Transform layout = new Transform();

        layout.translate.set(tx, ty, 0F);
        PovActionClip.linear(hud.cursorLayout, exactTick, layout);

        this.hasCursor = true;
        this.lastCursorSampleTick = exactTick;
        this.lastCursorTx = tx;
        this.lastCursorTy = ty;
    }


    public void setActorName(String actorName)
    {
        this.actorName = actorName == null ? "" : actorName;
    }


    /**
     * Closes any open menu clip cleanly at {@code endTick}.
     */
    public void finish(RecordedHudData hud, int endTick)
    {
        this.closeActiveClip(hud, endTick);
    }


    private void openClip(MinecraftClient mc, ClientPlayerEntity player, RecordedPovActions actions, String type, Screen screen, int sleepTimer, int tick)
    {
        this.activeClip = new MenuPovActionClip();
        this.activeClip.tick.set(tick);
        this.activeClip.duration.set(1);
        this.activeClip.layer.set(RecordedPovActions.LAYER_MENU);
        this.activeClip.menuType.set(type);
        this.activeType = type;

        PovActionClip.constant(this.activeClip.bgOpacity, 0F, 1F);

        if (MenuPovActionClip.MENU_DEATH.equals(type))
        {
            String msg = this.resolveRecordedDeathMessage(player, screen);
            boolean active = isDeathButtonsActive(screen);

            this.activeClip.score.set(Math.max(0, player.getScore()));
            PovActionClip.constant(this.activeClip.deathMessage, 0F, msg);
            PovActionClip.constant(this.activeClip.buttonsActive, 0F, active);
            PovActionClip.constant(this.activeClip.cursorVisible, 0F, true);
            this.lastDeathMessage = msg;
            this.lastButtonsActive = active;
            this.lastCursorVisible = true;
        }
        else if (MenuPovActionClip.MENU_SLEEP.equals(type))
        {
            boolean leaveBed = screen instanceof SleepingChatScreen;
            float progress = computeSleepProgress(sleepTimer);

            PovActionClip.constant(this.activeClip.leaveBed, 0F, leaveBed);
            PovActionClip.linear(this.activeClip.sleepProgress, 0F, progress);
            PovActionClip.constant(this.activeClip.cursorVisible, 0F, leaveBed);
            this.lastLeaveBed = leaveBed;
            this.lastSleepProgress = progress;
            this.lastCursorVisible = leaveBed;
        }
        else
        {
            PovActionClip.constant(this.activeClip.cursorVisible, 0F, true);
            this.lastCursorVisible = true;
        }

        actions.addClip(this.activeClip);
    }


    private void updateClip(MinecraftClient mc, ClientPlayerEntity player, Screen screen, int sleepTimer, int tick)
    {
        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));

        if (MenuPovActionClip.MENU_DEATH.equals(this.activeType))
        {
            String msg = this.resolveRecordedDeathMessage(player, screen);
            boolean active = isDeathButtonsActive(screen);

            this.activeClip.score.set(Math.max(0, player.getScore()));

            if (!msg.equals(this.lastDeathMessage))
            {
                PovActionClip.constant(this.activeClip.deathMessage, (float) rel, msg);
                this.lastDeathMessage = msg;
            }

            if (active != this.lastButtonsActive)
            {
                PovActionClip.constant(this.activeClip.buttonsActive, (float) rel, active);
                this.lastButtonsActive = active;
            }
        }
        else if (MenuPovActionClip.MENU_SLEEP.equals(this.activeType))
        {
            boolean leaveBed = screen instanceof SleepingChatScreen;
            float progress = computeSleepProgress(sleepTimer);

            if (leaveBed != this.lastLeaveBed)
            {
                PovActionClip.constant(this.activeClip.leaveBed, (float) rel, leaveBed);
                PovActionClip.constant(this.activeClip.cursorVisible, (float) rel, leaveBed);
                this.lastLeaveBed = leaveBed;
                this.lastCursorVisible = leaveBed;
            }

            if (Math.abs(progress - this.lastSleepProgress) > 0.001F)
            {
                PovActionClip.linear(this.activeClip.sleepProgress, (float) rel, progress);
                this.lastSleepProgress = progress;
            }
        }
    }


    private void updateCursorState(MinecraftClient mc, RecordedHudData hud, Screen screen, String type, int tick)
    {
        if (hud == null)
        {
            return;
        }

        boolean visible = this.shouldShowCursor(screen, type);

        if (visible != this.lastCursorVisible || !this.hasCursor)
        {
            PovActionClip.constant(hud.cursorVisible, (float) tick, visible);
            this.lastCursorVisible = visible;
        }

        if (visible)
        {
            this.sampleCursor(mc, hud, (float) tick);
        }
    }


    private void closeActiveClip(RecordedHudData hud, int tick)
    {
        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);

        if (hud != null && this.lastCursorVisible)
        {
            PovActionClip.constant(hud.cursorVisible, (float) tick, false);
        }

        this.activeClip = null;
        this.activeType = "";
        this.lastCursorVisible = false;
        this.lastSleepProgress = -1F;
        this.hasCursor = false;
    }


    private boolean shouldShowCursor(Screen screen, String type)
    {
        if (MenuPovActionClip.MENU_SLEEP.equals(type))
        {
            return screen instanceof SleepingChatScreen;
        }

        return MenuPovActionClip.MENU_GAME_MENU.equals(type) || MenuPovActionClip.MENU_DEATH.equals(type);
    }


    private static String resolveMenuType(Screen screen, int sleepTimer)
    {
        if (screen instanceof DeathScreen)
        {
            return MenuPovActionClip.MENU_DEATH;
        }

        if (screen instanceof GameMenuScreen)
        {
            return MenuPovActionClip.MENU_GAME_MENU;
        }

        if (screen instanceof SleepingChatScreen || sleepTimer > 0)
        {
            return MenuPovActionClip.MENU_SLEEP;
        }

        return null;
    }


    private String resolveRecordedDeathMessage(ClientPlayerEntity player, Screen screen)
    {
        String msg = readDeathMessage(screen);

        if (player != null && !this.actorName.isEmpty())
        {
            return ChatMorphHelper.replacePlayerName(msg, player.getName().getString(), this.actorName);
        }

        return msg;
    }


    private static String readDeathMessage(Screen screen)
    {
        if (screen instanceof DeathScreenPovAccessor accessor)
        {
            Text msg = accessor.bbs$getMessage();

            return msg == null ? "" : msg.getString();
        }

        return "";
    }


    private static boolean isDeathButtonsActive(Screen screen)
    {
        if (screen instanceof DeathScreenPovAccessor accessor)
        {
            return accessor.bbs$getTicksSinceDeath() >= 20;
        }

        return true;
    }
}
