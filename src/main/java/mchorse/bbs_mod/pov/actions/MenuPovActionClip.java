package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * POV action clip displaying non-container menus ({@code game_menu}, {@code death}, {@code sleep}).
 */
public class MenuPovActionClip extends PovActionClip
{
    public static final String MENU_GAME_MENU = "game_menu";
    public static final String MENU_DEATH = "death";
    public static final String MENU_SLEEP = "sleep";

    public static final List<String> MENU_TYPES = List.of(MENU_GAME_MENU, MENU_DEATH, MENU_SLEEP);

    public final ValueString menuType = new ValueString("menu_type", MENU_GAME_MENU);
    public final KeyframeChannel<Float> bgOpacity = new KeyframeChannel<>("bg_opacity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<String> deathMessage = new KeyframeChannel<>("death_message", KeyframeFactories.STRING);
    public final ValueInt score = new ValueInt("score", 0, 0, Integer.MAX_VALUE);
    public final KeyframeChannel<Boolean> buttonsActive = new KeyframeChannel<>("buttons_active", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> leaveBed = new KeyframeChannel<>("leave_bed", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> sleepProgress = new KeyframeChannel<>("sleep_progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> cursorVisible = new KeyframeChannel<>("cursor_visible", KeyframeFactories.BOOLEAN);


    public MenuPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_MENU);

        this.add(this.menuType);
        this.add(this.bgOpacity);
        this.add(this.deathMessage);
        this.add(this.score);
        this.add(this.buttonsActive);
        this.add(this.leaveBed);
        this.add(this.sleepProgress);
        this.add(this.cursorVisible);
    }


    public float resolveBgOpacity(float relativeTick)
    {
        if (this.bgOpacity.isEmpty())
        {
            return 1F;
        }

        Float value = this.bgOpacity.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public String resolveDeathMessage(float relativeTick)
    {
        if (this.deathMessage.isEmpty())
        {
            return "";
        }

        String value = this.deathMessage.interpolate(relativeTick);

        return value == null ? "" : value;
    }


    public boolean isButtonsActive(float relativeTick)
    {
        if (this.buttonsActive.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.buttonsActive.interpolate(relativeTick));
    }


    public boolean isLeaveBedVisible(float relativeTick)
    {
        if (this.leaveBed.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.leaveBed.interpolate(relativeTick));
    }


    public float resolveSleepProgress(float relativeTick)
    {
        if (this.sleepProgress.isEmpty())
        {
            return 1F;
        }

        Float value = this.sleepProgress.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public boolean isCursorVisible(float relativeTick)
    {
        if (MENU_SLEEP.equals(this.menuType.get()) && !this.isLeaveBedVisible(relativeTick))
        {
            return false;
        }

        if (this.cursorVisible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.cursorVisible.interpolate(relativeTick));
    }


    /**
     * Returns whether this menu blocks crosshair and attack indicator at {@code relativeTick}.
     * Sleep screens unblock crosshair once {@code leave_bed} disappears ({@code false}).
     */
    public boolean blocksCrosshair(float relativeTick)
    {
        if (MENU_SLEEP.equals(this.menuType.get()))
        {
            return this.isLeaveBedVisible(relativeTick);
        }

        return true;
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_MENU;
    }


    @Override
    protected Clip create()
    {
        return new MenuPovActionClip();
    }
}
