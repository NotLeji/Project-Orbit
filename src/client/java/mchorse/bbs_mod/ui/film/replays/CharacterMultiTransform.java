package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure math and batch keyframe helpers for multi-replay selection transforms:
 * centroid calculation, Y-axis group orbit rotation, move-to-target at the playhead,
 * and shifting every keyframe (plus action clips) across a group of replays.
 */
public final class CharacterMultiTransform
{
    /**
     * Computes the arithmetic centroid of {@code positions}, or the origin when empty.
     */
    public static Vector3d computeCentroid(List<Vector3d> positions)
    {
        if (positions == null || positions.isEmpty())
        {
            return new Vector3d();
        }

        double x = 0D;
        double y = 0D;
        double z = 0D;

        for (Vector3d position : positions)
        {
            x += position.x;
            y += position.y;
            z += position.z;
        }

        double inv = 1D / positions.size();

        return new Vector3d(x * inv, y * inv, z * inv);
    }


    /**
     * Rotates {@code position} horizontally around {@code pivot} by {@code deltaYawDeg},
     * matching Minecraft/BBS's {@code rotateY(-yaw)} convention so that turning a group by
     * +90 degrees swings +Z toward -X alongside each replay's yaw increment.
     */
    public static Vector3d rotateAroundPivot(Vector3d position, Vector3d pivot, double deltaYawDeg)
    {
        double dx = position.x - pivot.x;
        double dz = position.z - pivot.z;
        double radians = Math.toRadians(deltaYawDeg);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        double rx = dx * cos - dz * sin;
        double rz = dx * sin + dz * cos;

        return new Vector3d(pivot.x + rx, position.y, pivot.z + rz);
    }


    /**
     * Resolves the replay-local tick a write at {@code cursor} should land on, honouring
     * looping replays through {@link Character#getTick(int)}.
     */
    public static float writeTick(Character replay, float cursor)
    {
        int whole = (int) cursor;

        return replay.getTick(whole) + (cursor - whole);
    }


    /**
     * Translates a group of replays at {@code cursor} so that the centroid of
     * {@code startPositions} lands on {@code targetCenter}, preserving relative offsets.
     */
    public static void moveGroupAtTick(List<Character> replays, List<Vector3d> startPositions, Vector3d targetCenter, float cursor)
    {
        if (replays == null || startPositions == null || targetCenter == null || replays.isEmpty() || replays.size() != startPositions.size())
        {
            return;
        }

        List<CharacterKeyframes> targets = new ArrayList<>(replays.size());
        float[] ticks = new float[replays.size()];

        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);

            targets.add(replay.keyframes);
            ticks[i] = writeTick(replay, cursor);
        }

        moveGroupKeyframesAtTick(targets, startPositions, targetCenter, ticks);
    }


    /**
     * Translates a group of {@link CharacterKeyframes} at per-replay target ticks so that the
     * centroid of {@code startPositions} lands on {@code targetCenter}.
     */
    public static void moveGroupKeyframesAtTick(List<CharacterKeyframes> targets, List<Vector3d> startPositions, Vector3d targetCenter, float[] ticks)
    {
        if (targets == null || startPositions == null || targetCenter == null || ticks == null
            || targets.isEmpty() || targets.size() != startPositions.size() || targets.size() != ticks.length)
        {
            return;
        }

        if (targets.size() == 1)
        {
            CharacterKeyframes keyframes = targets.get(0);
            float tick = ticks[0];

            keyframes.x.insert(tick, targetCenter.x);
            keyframes.y.insert(tick, targetCenter.y);
            keyframes.z.insert(tick, targetCenter.z);

            return;
        }

        Vector3d centroid = computeCentroid(startPositions);
        double dx = targetCenter.x - centroid.x;
        double dy = targetCenter.y - centroid.y;
        double dz = targetCenter.z - centroid.z;

        for (int i = 0; i < targets.size(); i++)
        {
            CharacterKeyframes keyframes = targets.get(i);
            Vector3d start = startPositions.get(i);
            float tick = ticks[i];

            keyframes.x.insert(tick, start.x + dx);
            keyframes.y.insert(tick, start.y + dy);
            keyframes.z.insert(tick, start.z + dz);
        }
    }


    /**
     * Collects live world positions for {@code selected}, preferring enabled replays and
     * falling back to disabled ones when no enabled replay has a live entity.
     */
    public static List<Vector3d> collectSelectionPositions(List<Character> selected, Map<String, IEntity> entities)
    {
        List<Vector3d> enabledPositions = new ArrayList<>();
        List<Vector3d> fallbackPositions = new ArrayList<>();

        if (selected == null || entities == null)
        {
            return enabledPositions;
        }

        for (Character item : selected)
        {
            IEntity entity = entities.get(item.getId());

            if (entity == null)
            {
                continue;
            }

            Vector3d pos = new Vector3d(entity.getX(), entity.getY(), entity.getZ());

            if (item.enabled.get())
            {
                enabledPositions.add(pos);
            }
            else
            {
                fallbackPositions.add(pos);
            }
        }

        return enabledPositions.isEmpty() ? fallbackPositions : enabledPositions;
    }


    /**
     * Pushes a world position straight onto a live entity (current and previous coordinates)
     * so viewport rendering stays locked to the cursor between 20 Hz ticks.
     */
    public static void applyEntityPosition(IEntity entity, double x, double y, double z)
    {
        if (entity == null)
        {
            return;
        }

        entity.setPosition(x, y, z);
        entity.setPrevX(x);
        entity.setPrevY(y);
        entity.setPrevZ(z);
    }


    /**
     * Shifts every x/y/z keyframe and action clip of each replay by {@code (dx, dy, dz)}.
     * When a position channel has no keyframes yet, inserts a keyframe at {@code fallbackTick}
     * so static replays without recorded tracks still move with the group.
     */
    public static void shiftAllKeyframes(List<Character> replays, double dx, double dy, double dz, float fallbackTick)
    {
        if (replays == null || replays.isEmpty())
        {
            return;
        }

        for (Character replay : replays)
        {
            shiftPositionKeyframes(replay.keyframes, dx, dy, dz, writeTick(replay, fallbackTick));
            replay.actions.shift(dx, dy, dz);
        }
    }


    /**
     * Shifts every x/y/z keyframe in {@code keyframes} by {@code (dx, dy, dz)}, inserting a
     * fallback keyframe at {@code fallbackTick} for any empty position channel.
     */
    public static void shiftPositionKeyframes(CharacterKeyframes keyframes, double dx, double dy, double dz, float fallbackTick)
    {
        if (keyframes == null)
        {
            return;
        }

        shiftChannel(keyframes.x, dx, fallbackTick);
        shiftChannel(keyframes.y, dy, fallbackTick);
        shiftChannel(keyframes.z, dz, fallbackTick);
    }


    private static void shiftChannel(KeyframeChannel<Double> channel, double delta, float fallbackTick)
    {
        List<Keyframe<Double>> list = channel.getKeyframes();

        if (list.isEmpty())
        {
            channel.insert(fallbackTick, delta);

            return;
        }

        for (Keyframe<Double> keyframe : list)
        {
            keyframe.setValue(keyframe.getValue() + delta);
        }
    }


    private CharacterMultiTransform()
    {}
}
