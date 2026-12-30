package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.List;
import java.util.Map;

/**
 * Manages dedicated non-destructive keyframe channels for replay actor look-at orientation.
 */
public class LookTrack
{
    public static final String TRACK_LOOK_YAW = "bbs:look_yaw";
    public static final String TRACK_LOOK_PITCH = "bbs:look_pitch";
    public static final String TRACK_LOOK_AT = "bbs:look_at";

    public static final String LEGACY_LOOK_YAW = "bbslezy:look_yaw";
    public static final String LEGACY_LOOK_PITCH = "bbslezy:look_pitch";


    /**
     * Looks up or lazily attaches the look yaw channel on the given keyframes instance.
     */
    @SuppressWarnings("unchecked")
    public static KeyframeChannel<Double> getOrCreateLookYaw(CharacterKeyframes keyframes)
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
    public static KeyframeChannel<Double> getOrCreateLookPitch(CharacterKeyframes keyframes)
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
     * Looks up or lazily attaches the keyframeable live look-at target channel.
     */
    @SuppressWarnings("unchecked")
    public static KeyframeChannel<LookAtTarget> getOrCreateLookAt(CharacterKeyframes keyframes)
    {
        if (keyframes == null)
        {
            return null;
        }

        BaseValue val = keyframes.get(TRACK_LOOK_AT);

        if (val instanceof KeyframeChannel<?> ch)
        {
            return (KeyframeChannel<LookAtTarget>) ch;
        }

        KeyframeChannel<LookAtTarget> created = new KeyframeChannel<>(TRACK_LOOK_AT, KeyframeFactories.LOOK_AT);

        keyframes.add(created);

        return created;
    }


    /**
     * Checks if the given keyframes instance contains any look keyframes.
     */
    public static boolean hasLookKeys(CharacterKeyframes keyframes)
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

        if (pitchVal instanceof KeyframeChannel<?> pitchCh && !pitchCh.isEmpty())
        {
            return true;
        }

        BaseValue lookAtVal = keyframes.get(TRACK_LOOK_AT);

        return lookAtVal instanceof KeyframeChannel<?> lookAtCh && !lookAtCh.isEmpty();
    }


    /**
     * Applies look delta offsets to the entity's current and previous rotations.
     * Offsets entity rotation on top of base pose keyframes.
     */
    public static void applyLookDelta(CharacterKeyframes keyframes, float tick, IEntity entity, List<String> groups)
    {
        if (keyframes == null || entity == null)
        {
            return;
        }

        boolean rotationEnabled = groups == null || groups.isEmpty() || !groups.contains(CharacterKeyframes.GROUP_ROTATION);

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
     * Evaluates the live keyframeable look-at channel non-destructively against the target replay
     * without altering any base rotation keyframes.
     */
    @SuppressWarnings("unchecked")
    public static void applyLiveLookAt(Character replay, List<Character> replays, float filmTick, IEntity entity, List<String> groups)
    {
        if (replay == null || replay.keyframes == null || entity == null || replays == null || replays.isEmpty())
        {
            return;
        }

        float currentTick = replay.getTick(filmTick);
        float prevTick = replay.getTick(filmTick - 1F);

        applyLiveLookAt(replay.keyframes, currentTick, prevTick, (id) -> findReplayById(replays, id), filmTick, entity, groups);
    }


    /**
     * Indexed O(1) lookup variant of {@link #applyLiveLookAt(Character, List, float, IEntity, List)}.
     */
    public static void applyLiveLookAt(Character replay, Map<String, Character> replayById, float filmTick, IEntity entity, List<String> groups)
    {
        if (replay == null || replay.keyframes == null || entity == null || replayById == null || replayById.isEmpty())
        {
            return;
        }

        float currentTick = replay.getTick(filmTick);
        float prevTick = replay.getTick(filmTick - 1F);

        applyLiveLookAt(replay.keyframes, currentTick, prevTick, (id) ->
        {
            if (id == null || id.isEmpty())
            {
                return null;
            }

            Character candidate = replayById.get(id);

            return candidate != null && candidate.keyframes != null ? new ResolvedTarget(candidate, candidate.keyframes) : null;
        }, filmTick, entity, groups);
    }


    /**
     * Evaluates the live keyframeable look-at channel against a map of replay keyframes.
     */
    public static void applyLiveLookAt(CharacterKeyframes keyframes, Map<String, CharacterKeyframes> targets, float filmTick, IEntity entity, List<String> groups)
    {
        if (keyframes == null || entity == null || targets == null || targets.isEmpty())
        {
            return;
        }

        applyLiveLookAt(keyframes, filmTick, filmTick - 1F, (id) ->
        {
            CharacterKeyframes target = targets.get(id);

            return target == null || target == keyframes ? null : new ResolvedTarget(null, target);
        }, filmTick, entity, groups);
    }


    @SuppressWarnings("unchecked")
    private static void applyLiveLookAt(CharacterKeyframes keyframes, float currentTick, float prevTick, TargetLookup targetLookup, float filmTick, IEntity entity, List<String> groups)
    {
        boolean rotationEnabled = groups == null || groups.isEmpty() || !groups.contains(CharacterKeyframes.GROUP_ROTATION);

        if (!rotationEnabled)
        {
            return;
        }

        BaseValue lookAtVal = keyframes.get(TRACK_LOOK_AT);

        if (!(lookAtVal instanceof KeyframeChannel<?> rawChannel) || rawChannel.isEmpty())
        {
            return;
        }

        KeyframeChannel<LookAtTarget> channel = (KeyframeChannel<LookAtTarget>) rawChannel;
        double additiveYaw = getChannelDelta(keyframes, TRACK_LOOK_YAW, currentTick);
        double additivePrevYaw = getChannelDelta(keyframes, TRACK_LOOK_YAW, prevTick);
        double additivePitch = getChannelDelta(keyframes, TRACK_LOOK_PITCH, currentTick);
        double additivePrevPitch = getChannelDelta(keyframes, TRACK_LOOK_PITCH, prevTick);

        double baseYaw = entity.getYaw() - additiveYaw;
        double baseHeadYaw = entity.getHeadYaw() - additiveYaw;
        double baseBodyYaw = entity.getBodyYaw() - additiveYaw;
        double basePitch = entity.getPitch() - additivePitch;

        double basePrevYaw = entity.getPrevYaw() - additivePrevYaw;
        double basePrevHeadYaw = entity.getPrevHeadYaw() - additivePrevYaw;
        double basePrevBodyYaw = entity.getPrevBodyYaw() - additivePrevYaw;
        double basePrevPitch = entity.getPrevPitch() - additivePrevPitch;

        LookAtTarget current = channel.interpolate(currentTick);
        double[] currentRot = resolveRotation(keyframes, currentTick, targetLookup, filmTick, current, baseYaw, baseHeadYaw, baseBodyYaw, basePitch);

        entity.setYaw((float) (currentRot[0] + additiveYaw));
        entity.setHeadYaw((float) (currentRot[1] + additiveYaw));
        entity.setBodyYaw((float) (currentRot[2] + additiveYaw));
        entity.setPitch((float) (currentRot[3] + additivePitch));

        LookAtTarget prev = channel.interpolate(prevTick);
        double[] prevRot = resolveRotation(keyframes, prevTick, targetLookup, filmTick - 1F, prev, basePrevYaw, basePrevHeadYaw, basePrevBodyYaw, basePrevPitch);

        entity.setPrevYaw((float) (prevRot[0] + additivePrevYaw));
        entity.setPrevHeadYaw((float) (prevRot[1] + additivePrevYaw));
        entity.setPrevBodyYaw((float) (prevRot[2] + additivePrevYaw));
        entity.setPrevPitch((float) (prevRot[3] + additivePrevPitch));
    }
    private static double getChannelDelta(CharacterKeyframes keyframes, String id, float tick)
    {
        BaseValue val = keyframes.get(id);

        if (val instanceof KeyframeChannel<?> ch && !ch.isEmpty())
        {
            return ((Number) ch.interpolate(tick)).doubleValue();
        }

        return 0D;
    }


    private static double[] resolveRotation(CharacterKeyframes source, float sourceTick, TargetLookup targetLookup, float filmTick, LookAtTarget targetState, double baseYaw, double baseHeadYaw, double baseBodyYaw, double basePitch)
    {
        if (targetState == null)
        {
            return new double[] {baseYaw, baseHeadYaw, baseBodyYaw, basePitch};
        }

        if (targetState.previous != null)
        {
            double[] from = resolveSingleTarget(source, sourceTick, targetLookup, filmTick, targetState.previous, baseYaw, baseHeadYaw, baseBodyYaw, basePitch);
            double[] to = resolveSingleTarget(source, sourceTick, targetLookup, filmTick, targetState, baseYaw, baseHeadYaw, baseBodyYaw, basePitch);
            double blend = MathUtils.clamp(targetState.blend, 0D, 1D);

            return new double[] {
                from[0] + normalizeDelta(to[0] - from[0]) * blend,
                from[1] + normalizeDelta(to[1] - from[1]) * blend,
                from[2] + normalizeDelta(to[2] - from[2]) * blend,
                from[3] + (to[3] - from[3]) * blend
            };
        }

        return resolveSingleTarget(source, sourceTick, targetLookup, filmTick, targetState, baseYaw, baseHeadYaw, baseBodyYaw, basePitch);
    }


    private static double[] resolveSingleTarget(CharacterKeyframes source, float sourceTick, TargetLookup targetLookup, float filmTick, LookAtTarget state, double baseYaw, double baseHeadYaw, double baseBodyYaw, double basePitch)
    {
        if (state == null || !state.hasTarget())
        {
            return new double[] {baseYaw, baseHeadYaw, baseBodyYaw, basePitch};
        }

        double weight = MathUtils.clamp(state.weight, 0D, 1D);

        if (weight <= 0D)
        {
            return new double[] {baseYaw, baseHeadYaw, baseBodyYaw, basePitch};
        }

        ResolvedTarget resolved = targetLookup.resolve(state.replay);

        if (resolved == null || resolved.keyframes == null || resolved.keyframes == source)
        {
            return new double[] {baseYaw, baseHeadYaw, baseBodyYaw, basePitch};
        }

        float targetTick = resolved.replay == null ? filmTick : resolved.replay.getTick(filmTick);

        double sx = source.x.interpolate(sourceTick);
        double sy = source.y.interpolate(sourceTick);
        double sz = source.z.interpolate(sourceTick);

        double tx = resolved.keyframes.x.interpolate(targetTick);
        double ty = resolved.keyframes.y.interpolate(targetTick);
        double tz = resolved.keyframes.z.interpolate(targetTick);

        double dx = tx - sx;
        double dy = ty - sy;
        double dz = tz - sz;

        if (dx == 0D && dy == 0D && dz == 0D)
        {
            return new double[] {baseYaw, baseHeadYaw, baseBodyYaw, basePitch};
        }

        double aimYaw = Math.atan2(dz, dx) * (180D / Math.PI) - 90D;
        double outYaw = baseYaw + normalizeDelta(aimYaw - baseYaw) * weight;
        double outHeadYaw = baseHeadYaw + normalizeDelta(aimYaw - baseHeadYaw) * weight;
        double outBodyYaw = baseBodyYaw + normalizeDelta(aimYaw - baseBodyYaw) * weight;
        double outPitch = basePitch;

        if (state.pitch)
        {
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            double aimPitch = -Math.atan2(dy, horizontal) * (180D / Math.PI);

            outPitch = basePitch + (aimPitch - basePitch) * weight;
        }

        return new double[] {outYaw, outHeadYaw, outBodyYaw, outPitch};
    }


    private static ResolvedTarget findReplayById(List<Character> replays, String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        for (Character candidate : replays)
        {
            if (candidate != null && id.equals(candidate.getId()) && candidate.keyframes != null)
            {
                return new ResolvedTarget(candidate, candidate.keyframes);
            }
        }

        return null;
    }


    @FunctionalInterface
    private interface TargetLookup
    {
        ResolvedTarget resolve(String id);
    }


    private record ResolvedTarget(Character replay, CharacterKeyframes keyframes)
    {}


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
