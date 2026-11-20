package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * POV action clip rendering any of the 13 vanilla/POV screen & world atmosphere effects
 * ordered by internal layer ({@code 10..100}).
 */
public class ScreenEffectPovActionClip extends PovActionClip
{
    public static final String EFFECT_SUFFOCATION = "suffocation";
    public static final String EFFECT_UNDERWATER = "underwater";
    public static final String EFFECT_PUMPKIN = "pumpkin";
    public static final String EFFECT_SPYGLASS = "spyglass";
    public static final String EFFECT_FROST = "frost";
    public static final String EFFECT_PORTAL = "portal";
    public static final String EFFECT_FIRE = "fire";
    public static final String EFFECT_VIGNETTE = "vignette";
    public static final String EFFECT_TOTEM = "totem";
    public static final String EFFECT_NAUSEA = "nausea";
    public static final String EFFECT_NIGHT_VISION = "night_vision";
    public static final String EFFECT_BLINDNESS = "blindness";
    public static final String EFFECT_DARKNESS = "darkness";

    public static final List<String> ALL_EFFECTS = List.of(
        EFFECT_SUFFOCATION,
        EFFECT_UNDERWATER,
        EFFECT_PUMPKIN,
        EFFECT_SPYGLASS,
        EFFECT_FROST,
        EFFECT_PORTAL,
        EFFECT_FIRE,
        EFFECT_VIGNETTE,
        EFFECT_TOTEM,
        EFFECT_NAUSEA,
        EFFECT_NIGHT_VISION,
        EFFECT_BLINDNESS,
        EFFECT_DARKNESS
    );

    public final ValueString effectType = new ValueString("effect_type", EFFECT_VIGNETTE);
    public final KeyframeChannel<Float> intensity = new KeyframeChannel<>("intensity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> progress = new KeyframeChannel<>("progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> pulse = new KeyframeChannel<>("pulse", KeyframeFactories.FLOAT);
    public final KeyframeChannel<ItemStack> blockItem = new KeyframeChannel<>("suffocation_block", KeyframeFactories.ITEM_STACK);


    /**
     * Returns the internal compositing layer ({@code 10..100}) for {@code effectType}.
     */
    public static int getEffectLayer(String effectType)
    {
        if (effectType == null)
        {
            return 60;
        }

        return switch (effectType)
        {
            case EFFECT_SUFFOCATION -> 10;
            case EFFECT_UNDERWATER -> 15;
            case EFFECT_PUMPKIN -> 20;
            case EFFECT_SPYGLASS -> 25;
            case EFFECT_FROST -> 30;
            case EFFECT_PORTAL -> 40;
            case EFFECT_FIRE -> 50;
            case EFFECT_VIGNETTE -> 60;
            case EFFECT_BLINDNESS -> 70;
            case EFFECT_DARKNESS -> 75;
            case EFFECT_TOTEM -> 80;
            case EFFECT_NIGHT_VISION -> 90;
            case EFFECT_NAUSEA -> 100;
            default -> 60;
        };
    }


    public ScreenEffectPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_SCREEN_EFFECT);

        this.add(this.effectType);
        this.add(this.intensity);
        this.add(this.progress);
        this.add(this.pulse);
        this.add(this.blockItem);
    }


    public float resolveIntensity(float relativeTick)
    {
        if (this.intensity.isEmpty())
        {
            return 1F;
        }

        Float value = this.intensity.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public float resolveProgress(float relativeTick)
    {
        if (this.progress.isEmpty())
        {
            int dur = Math.max(1, this.duration.get());

            return clamp(relativeTick / dur, 0F, 1F);
        }

        Float value = this.progress.interpolate(relativeTick);

        return clamp(value == null ? 0F : value, 0F, 1F);
    }


    public float resolvePulse(float relativeTick)
    {
        if (this.pulse.isEmpty())
        {
            return 1F;
        }

        Float value = this.pulse.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public ItemStack resolveBlockItem(float relativeTick)
    {
        if (this.blockItem.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.blockItem.interpolate(relativeTick, ItemStack.EMPTY);

        return stack == null ? ItemStack.EMPTY : stack;
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_SCREEN_EFFECT;
    }


    @Override
    protected Clip create()
    {
        return new ScreenEffectPovActionClip();
    }
}
