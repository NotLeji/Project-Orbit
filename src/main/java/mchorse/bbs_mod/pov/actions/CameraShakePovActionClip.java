package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * POV action clip driving vanilla {@code tiltViewWhenHurt} / death camera & hand shake.
 */
public class CameraShakePovActionClip extends PovActionClip
{
    public final KeyframeChannel<Boolean> active = new KeyframeChannel<>("active", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> hurtTime = new KeyframeChannel<>("hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> maxHurtTime = new KeyframeChannel<>("max_hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> damageTiltYaw = new KeyframeChannel<>("damage_tilt_yaw", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> deathTime = new KeyframeChannel<>("death_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> intensity = new KeyframeChannel<>("intensity", KeyframeFactories.FLOAT);


    public CameraShakePovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_CAMERA_SHAKE);

        this.add(this.active);
        this.add(this.hurtTime);
        this.add(this.maxHurtTime);
        this.add(this.damageTiltYaw);
        this.add(this.deathTime);
        this.add(this.intensity);
    }


    public boolean isActiveAt(float relativeTick)
    {
        if (this.active.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.active.interpolate(relativeTick));
    }


    public int resolveHurtTime(float relativeTick)
    {
        if (this.hurtTime.isEmpty())
        {
            return 0;
        }

        Integer value = this.hurtTime.interpolate(relativeTick);

        return clamp(value == null ? 0 : value, 0, 200);
    }


    public int resolveMaxHurtTime(float relativeTick)
    {
        if (this.maxHurtTime.isEmpty())
        {
            return 10;
        }

        Integer value = this.maxHurtTime.interpolate(relativeTick);

        return Math.max(1, value == null ? 10 : value);
    }


    public float resolveDamageTiltYaw(float relativeTick)
    {
        if (this.damageTiltYaw.isEmpty())
        {
            return 0F;
        }

        Float value = this.damageTiltYaw.interpolate(relativeTick);

        return value == null ? 0F : value;
    }


    public int resolveDeathTime(float relativeTick)
    {
        if (this.deathTime.isEmpty())
        {
            return 0;
        }

        Integer value = this.deathTime.interpolate(relativeTick);

        return clamp(value == null ? 0 : value, 0, 20);
    }


    public float resolveIntensity(float relativeTick)
    {
        if (this.intensity.isEmpty())
        {
            return 1F;
        }

        Float value = this.intensity.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 5F);
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_CAMERA_SHAKE;
    }


    @Override
    protected Clip create()
    {
        return new CameraShakePovActionClip();
    }
}
