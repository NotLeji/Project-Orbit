package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * POV action clip representing a vanilla-style BossBar slot (layers {@code 12..20}).
 */
public class BossBarPovActionClip extends PovActionClip
{
    public static final String STATE_DRAGON = "dragon";
    public static final String STATE_WITHER = "wither";
    public static final String STATE_RAID = "raid";
    public static final String STATE_CUSTOM = "custom";

    public static final List<String> STATES = List.of(STATE_DRAGON, STATE_WITHER, STATE_RAID, STATE_CUSTOM);

    public static final List<String> COLORS = List.of(
        "pink", "blue", "red", "green", "yellow", "purple", "white"
    );

    public static final List<String> STYLES = List.of(
        "progress", "notched_6", "notched_10", "notched_12", "notched_20"
    );

    public final ValueString state = new ValueString("state", STATE_DRAGON);
    public final KeyframeChannel<String> name = new KeyframeChannel<>("name", KeyframeFactories.STRING);
    public final KeyframeChannel<Float> percent = new KeyframeChannel<>("percent", KeyframeFactories.FLOAT);
    public final KeyframeChannel<String> color = new KeyframeChannel<>("color", KeyframeFactories.STRING);
    public final KeyframeChannel<String> style = new KeyframeChannel<>("style", KeyframeFactories.STRING);


    public BossBarPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_BOSS_BAR_MIN);

        this.add(this.state);
        this.add(this.name);
        this.add(this.percent);
        this.add(this.color);
        this.add(this.style);
    }


    /**
     * Applies preset title, color, and style defaults matching {@code dragon}, {@code wither}, or {@code raid}.
     */
    public void applyStatePreset(String stateId)
    {
        String safeState = stateId == null ? STATE_CUSTOM : stateId;

        this.state.set(safeState);

        if (STATE_DRAGON.equals(safeState))
        {
            constant(this.name, 0F, "Ender Dragon");
            constant(this.color, 0F, "pink");
            constant(this.style, 0F, "progress");
        }
        else if (STATE_WITHER.equals(safeState))
        {
            constant(this.name, 0F, "Wither");
            constant(this.color, 0F, "purple");
            constant(this.style, 0F, "progress");
        }
        else if (STATE_RAID.equals(safeState))
        {
            constant(this.name, 0F, "Raid");
            constant(this.color, 0F, "red");
            constant(this.style, 0F, "notched_10");
        }
    }


    public String resolveName(float relativeTick)
    {
        if (this.name.isEmpty())
        {
            return switch (this.state.get())
            {
                case STATE_WITHER -> "Wither";
                case STATE_RAID -> "Raid";
                case STATE_DRAGON -> "Ender Dragon";
                default -> "Boss";
            };
        }

        String value = this.name.interpolate(relativeTick);

        return value == null ? "" : value;
    }


    public float resolvePercent(float relativeTick)
    {
        if (this.percent.isEmpty())
        {
            return 1F;
        }

        Float value = this.percent.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public String resolveColor(float relativeTick)
    {
        if (this.color.isEmpty())
        {
            return switch (this.state.get())
            {
                case STATE_WITHER -> "purple";
                case STATE_RAID -> "red";
                default -> "pink";
            };
        }

        String value = this.color.interpolate(relativeTick);

        return COLORS.contains(value) ? value : "pink";
    }


    public String resolveStyle(float relativeTick)
    {
        if (this.style.isEmpty())
        {
            return STATE_RAID.equals(this.state.get()) ? "notched_10" : "progress";
        }

        String value = this.style.interpolate(relativeTick);

        return STYLES.contains(value) ? value : "progress";
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_BOSS_BAR_MIN;
    }


    @Override
    protected Clip create()
    {
        return new BossBarPovActionClip();
    }
}
