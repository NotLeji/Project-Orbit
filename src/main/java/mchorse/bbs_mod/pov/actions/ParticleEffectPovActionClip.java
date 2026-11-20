package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.item.ItemStack;

/**
 * POV action clip spawning 3D vanilla particles relative to the camera or actor.
 */
public class ParticleEffectPovActionClip extends PovActionClip
{
    public final ValueString particleType = new ValueString("particle_type", "minecraft:crit");
    public final ValueBoolean cameraRelative = new ValueBoolean("camera_relative", false);
    public final KeyframeChannel<Boolean> active = new KeyframeChannel<>("active", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> count = new KeyframeChannel<>("count", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> frequency = new KeyframeChannel<>("frequency", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> offsetX = new KeyframeChannel<>("offset_x", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offsetY = new KeyframeChannel<>("offset_y", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offsetZ = new KeyframeChannel<>("offset_z", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> velocityX = new KeyframeChannel<>("velocity_x", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> velocityY = new KeyframeChannel<>("velocity_y", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> velocityZ = new KeyframeChannel<>("velocity_z", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> spread = new KeyframeChannel<>("spread", KeyframeFactories.FLOAT);
    public final KeyframeChannel<ItemStack> itemStack = new KeyframeChannel<>("item_stack", KeyframeFactories.ITEM_STACK);


    public ParticleEffectPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_PARTICLE_EFFECT);

        this.add(this.particleType);
        this.add(this.cameraRelative);
        this.add(this.active);
        this.add(this.count);
        this.add(this.frequency);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
        this.add(this.velocityX);
        this.add(this.velocityY);
        this.add(this.velocityZ);
        this.add(this.spread);
        this.add(this.itemStack);
    }


    public boolean isActiveAt(float relativeTick)
    {
        if (this.active.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.active.interpolate(relativeTick));
    }


    public int resolveCount(float relativeTick)
    {
        if (this.count.isEmpty())
        {
            return 1;
        }

        Integer value = this.count.interpolate(relativeTick);

        return clamp(value == null ? 1 : value, 0, 256);
    }


    public int resolveFrequency(float relativeTick)
    {
        if (this.frequency.isEmpty())
        {
            return 1;
        }

        Integer value = this.frequency.interpolate(relativeTick);

        return clamp(value == null ? 1 : value, 1, 1000);
    }


    public float resolveFloat(KeyframeChannel<Float> channel, float relativeTick, float fallback)
    {
        if (channel == null || channel.isEmpty())
        {
            return fallback;
        }

        Float value = channel.interpolate(relativeTick);

        return value == null ? fallback : value;
    }


    public ItemStack resolveItemStack(float relativeTick)
    {
        if (this.itemStack.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.itemStack.interpolate(relativeTick, ItemStack.EMPTY);

        return stack == null ? ItemStack.EMPTY : stack;
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_PARTICLE_EFFECT;
    }


    @Override
    protected Clip create()
    {
        return new ParticleEffectPovActionClip();
    }
}
