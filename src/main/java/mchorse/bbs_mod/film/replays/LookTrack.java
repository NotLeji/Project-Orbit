package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * Manages dedicated non-destructive keyframe channels for replay actor look-at orientation.
 */
public class LookTrack
{
    public static final String TRACK_LOOK_YAW = "bbs:look_yaw";
    public static final String TRACK_LOOK_PITCH = "bbs:look_pitch";

    public static final String LEGACY_LOOK_YAW = "bbslezy:look_yaw";
    public static final String LEGACY_LOOK_PITCH = "bbslezy:look_pitch";


    /**
     * Looks up or lazily attaches the look yaw channel on the given keyframes instance.
     */
    @SuppressWarnings("unchecked")
    public static KeyframeChannel<Double> getOrCreateLookYaw(ReplayKeyframes keyframes)
    {
        if (keyframes == null)
        {
            return null;
        }

        BaseValue val = keyframes.get(TRACK_LOOK_YAW);

        if (val instanceof KeyframeChannel<?> ch)
        {
            return (KeyframeChannel<Double>) ch;
        }

        KeyframeChannel<Double> created = new KeyframeChannel<>(TRACK_LOOK_YAW, KeyframeFactories.DOUBLE);

        keyframes.add(created);

        return created;
    }


    /**
     * Looks up or lazily attaches the look pitch channel on the given keyframes instance.
     */
    @SuppressWarnings("unchecked")
    public static KeyframeChannel<Double> getOrCreateLookPitch(ReplayKeyframes keyframes)
    {
        if (keyframes == null)
        {
            return null;
        }

        BaseValue val = keyframes.get(TRACK_LOOK_PITCH);

        if (val instanceof KeyframeChannel<?> ch)
        {
            return (KeyframeChannel<Double>) ch;
        }

        KeyframeChannel<Double> created = new KeyframeChannel<>(TRACK_LOOK_PITCH, KeyframeFactories.DOUBLE);

        keyframes.add(created);

        return created;
    }


    /**
     * Checks if the given keyframes instance contains any look keyframes.
     */
    public static boolean hasLookKeys(ReplayKeyframes keyframes)
    {
        if (keyframes == null)
        {
            return false;
        }

        BaseValue yawVal = keyframes.get(TRACK_LOOK_YAW);

        if (yawVal instanceof KeyframeChannel<?> yawCh && !yawCh.isEmpty())
        {
            return true;
        }

        BaseValue pitchVal = keyframes.get(TRACK_LOOK_PITCH);

        return pitchVal instanceof KeyframeChannel<?> pitchCh && !pitchCh.isEmpty();
    }


    /**
     * Applies look delta offsets to the entity's current and previous rotations.
     * Offsets entity rotation on top of base pose keyframes.
     */
    public static void applyLookDelta(ReplayKeyframes keyframes, float tick, IEntity entity, List<String> groups)
    {
        if (keyframes == null || entity == null)
        {
            return;
        }

        boolean rotationEnabled = groups == null || groups.isEmpty() || !groups.contains(ReplayKeyframes.GROUP_ROTATION);

        if (!rotationEnabled)
        {
            return;
        }

        BaseValue yawVal = keyframes.get(TRACK_LOOK_YAW);

        if (yawVal instanceof KeyframeChannel<?> yawCh && !yawCh.isEmpty())
        {
            double deltaCurrent = ((Number) yawCh.interpolate(tick)).doubleValue();
            double deltaPrev = ((Number) yawCh.interpolate(tick - 1.0F)).doubleValue();

            entity.setYaw((float) (entity.getYaw() + deltaCurrent));
            entity.setHeadYaw((float) (entity.getHeadYaw() + deltaCurrent));
            entity.setBodyYaw((float) (entity.getBodyYaw() + deltaCurrent));

            entity.setPrevYaw((float) (entity.getPrevYaw() + deltaPrev));
            entity.setPrevHeadYaw((float) (entity.getPrevHeadYaw() + deltaPrev));
            entity.setPrevBodyYaw((float) (entity.getPrevBodyYaw() + deltaPrev));
        }

        BaseValue pitchVal = keyframes.get(TRACK_LOOK_PITCH);

        if (pitchVal instanceof KeyframeChannel<?> pitchCh && !pitchCh.isEmpty())
        {
            double deltaCurrent = ((Number) pitchCh.interpolate(tick)).doubleValue();
            double deltaPrev = ((Number) pitchCh.interpolate(tick - 1.0F)).doubleValue();

            entity.setPitch((float) (entity.getPitch() + deltaCurrent));
            entity.setPrevPitch((float) (entity.getPrevPitch() + deltaPrev));
        }
    }


    /**
     * Normalizes an angle delta into the (-180, 180] range to take the shortest turn.
     */
    public static double normalizeDelta(double delta)
    {
        double normalized = (delta % 360.0D + 540.0D) % 360.0D - 180.0D;

        if (normalized <= -180.0D)
        {
            normalized += 360.0D;
        }

        return normalized;
    }
}
