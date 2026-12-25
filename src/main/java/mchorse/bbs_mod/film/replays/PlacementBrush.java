package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Pure spatial brush layouts and replay keyframe placement helpers shared by the client
 * placement editor and server/MCP actor placement tools.
 */
public class PlacementBrush
{
    public static final int MAX_BRUSH_POINTS = 64;
    private static final double GOLDEN_ANGLE = Math.PI * (3D - Math.sqrt(5D));


    public static List<Vector3d> generatePoints(Shape shape, Vector3d center, float yawDegrees, float radius, int count, float spacing, long seed)
    {
        List<Vector3d> points = new ArrayList<>();
        Shape activeShape = shape == null ? Shape.SINGLE : shape;

        if (activeShape == Shape.SINGLE)
        {
            points.add(new Vector3d(center));

            return points;
        }

        double yawRad = Math.toRadians(yawDegrees);
        int clampedCount = MathUtils.clamp(count, 1, MAX_BRUSH_POINTS);
        double clampedRadius = Math.max(0.5D, radius);
        double clampedSpacing = Math.max(0.5D, spacing);

        switch (activeShape)
        {
            case CIRCLE -> appendCircle(points, center, yawRad, clampedRadius, clampedCount);
            case RING -> appendRing(points, center, yawRad, clampedRadius, clampedCount);
            case ARC -> appendArc(points, center, yawRad, clampedRadius, clampedCount);
            case SQUARE -> appendSquare(points, center, yawRad, clampedRadius, clampedCount);
            case SPIRAL -> appendSpiral(points, center, yawRad, clampedRadius, clampedCount);
            case GRID -> appendGrid(points, center, yawRad, clampedRadius, clampedSpacing);
            case LINE -> appendLine(points, center, yawRad, clampedCount, clampedSpacing);
            case SCATTER -> appendScatter(points, center, clampedRadius, clampedCount, seed);
            default -> points.add(new Vector3d(center));
        }

        return points;
    }


    private static void appendCircle(List<Vector3d> points, Vector3d center, double yawRad, double radius, int count)
    {
        for (int i = 0; i < count; i++)
        {
            double r = count == 1 ? 0D : radius * Math.sqrt((double) i / (count - 1));
            double angle = yawRad + i * GOLDEN_ANGLE;

            points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
        }
    }


    private static void appendRing(List<Vector3d> points, Vector3d center, double yawRad, double radius, int count)
    {
        for (int i = 0; i < count; i++)
        {
            double angle = yawRad + (Math.PI * 2D * i) / count;

            points.add(new Vector3d(center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius));
        }
    }


    private static void appendArc(List<Vector3d> points, Vector3d center, double yawRad, double radius, int count)
    {
        for (int i = 0; i < count; i++)
        {
            double t = count == 1 ? 0.5D : (double) i / (count - 1);
            double angle = yawRad + (t - 0.5D) * Math.PI;

            points.add(new Vector3d(center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius));
        }
    }


    private static void appendSquare(List<Vector3d> points, Vector3d center, double yawRad, double radius, int count)
    {
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);

        for (int i = 0; i < count; i++)
        {
            double perimeter = (4D * i) / count;
            int edge = (int) Math.floor(perimeter) & 3;
            double u = ((perimeter - Math.floor(perimeter)) * 2D - 1D) * radius;
            double lx;
            double lz;

            if (edge == 0)
            {
                lx = u;
                lz = -radius;
            }
            else if (edge == 1)
            {
                lx = radius;
                lz = u;
            }
            else if (edge == 2)
            {
                lx = -u;
                lz = radius;
            }
            else
            {
                lx = -radius;
                lz = -u;
            }

            points.add(rotateOffset(center, lx, lz, cos, sin));
        }
    }


    private static void appendSpiral(List<Vector3d> points, Vector3d center, double yawRad, double radius, int count)
    {
        for (int i = 0; i < count; i++)
        {
            double t = count == 1 ? 0D : (double) i / (count - 1);
            double r = t * radius;
            double angle = yawRad + t * Math.PI * 4D;

            points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
        }
    }


    private static void appendGrid(List<Vector3d> points, Vector3d center, double yawRad, double radius, double spacing)
    {
        /* Every 64 closest lattice cells have gx^2 + gz^2 <= 20 (69 cells in [-4..4]^2, ring 5 starts at 25). */
        int steps = Math.min((int) Math.floor(radius / spacing), 4);
        List<int[]> cells = new ArrayList<>();

        for (int gx = -steps; gx <= steps; gx++)
        {
            for (int gz = -steps; gz <= steps; gz++)
            {
                cells.add(new int[] {gx, gz});
            }
        }

        cells.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));

        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        int limit = Math.min(cells.size(), MAX_BRUSH_POINTS);

        for (int i = 0; i < limit; i++)
        {
            int[] cell = cells.get(i);

            points.add(rotateOffset(center, cell[0] * spacing, cell[1] * spacing, cos, sin));
        }

        if (points.isEmpty())
        {
            points.add(new Vector3d(center));
        }
    }


    private static void appendLine(List<Vector3d> points, Vector3d center, double yawRad, int count, double spacing)
    {
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double halfSpan = (count - 1) * spacing * 0.5D;

        for (int i = 0; i < count; i++)
        {
            double offset = i * spacing - halfSpan;

            points.add(new Vector3d(center.x + cos * offset, center.y, center.z + sin * offset));
        }
    }


    private static void appendScatter(List<Vector3d> points, Vector3d center, double radius, int count, long seed)
    {
        Random random = new Random(seed);

        for (int i = 0; i < count; i++)
        {
            double r = radius * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.PI * 2D;

            points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
        }
    }


    private static Vector3d rotateOffset(Vector3d center, double lx, double lz, double cos, double sin)
    {
        return new Vector3d(center.x + lx * cos - lz * sin, center.y, center.z + lx * sin + lz * cos);
    }


    /** Inserts initial position and facing keyframes into a replay keyframe group at a tick. */
    public static void applyPlacement(CharacterKeyframes keyframes, Vector3d position, float pitch, float yaw, int tick)
    {
        keyframes.x.insert(tick, position.x);
        keyframes.y.insert(tick, position.y);
        keyframes.z.insert(tick, position.z);

        keyframes.pitch.insert(tick, (double) pitch);
        keyframes.yaw.insert(tick, (double) yaw);
        keyframes.headYaw.insert(tick, (double) yaw);
        keyframes.bodyYaw.insert(tick, (double) yaw);
    }


    /** Moves cloned position/rotation keyframes to a stamped spot while preserving multi-keyframe curves. */
    public static void repositionTemplate(CharacterKeyframes keyframes, Vector3d position, float pitch, float yaw, int tick)
    {
        double yawDelta = keyframes.yaw.getKeyframes().isEmpty()
            ? yaw
            : yaw - keyframes.yaw.getKeyframes().get(0).getValue();

        repositionChannel(keyframes.x, position.x, tick);
        repositionChannel(keyframes.y, position.y, tick);
        repositionChannel(keyframes.z, position.z, tick);

        repositionChannel(keyframes.pitch, pitch, tick);
        shiftAngleChannel(keyframes.yaw, yawDelta, yaw, tick);
        shiftAngleChannel(keyframes.headYaw, yawDelta, yaw, tick);
        shiftAngleChannel(keyframes.bodyYaw, yawDelta, yaw, tick);
    }


    private static void repositionChannel(KeyframeChannel<Double> channel, double target, int tick)
    {
        if (channel.getKeyframes().size() <= 1)
        {
            channel.removeAll();
            channel.insert(tick, target);

            return;
        }

        double delta = target - channel.getKeyframes().get(0).getValue();

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            keyframe.setValue(keyframe.getValue() + delta);
        }
    }


    private static void shiftAngleChannel(KeyframeChannel<Double> channel, double delta, double fallbackTarget, int tick)
    {
        if (channel.getKeyframes().isEmpty())
        {
            channel.insert(tick, fallbackTarget);

            return;
        }

        if (channel.getKeyframes().size() == 1)
        {
            double value = channel.getKeyframes().get(0).getValue() + delta;

            channel.removeAll();
            channel.insert(tick, value);

            return;
        }

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            keyframe.setValue(keyframe.getValue() + delta);
        }
    }


    public enum Shape
    {
        SINGLE,
        CIRCLE,
        RING,
        ARC,
        SQUARE,
        GRID,
        LINE,
        SPIRAL,
        SCATTER;


        public static Shape fromName(String name)
        {
            if (name == null || name.isBlank())
            {
                return SINGLE;
            }

            try
            {
                return Shape.valueOf(name.trim().toUpperCase(Locale.ROOT));
            }
            catch (IllegalArgumentException e)
            {
                throw new IllegalArgumentException("Unknown brush shape: " + name + " (expected single, circle, ring, arc, square, grid, line, spiral, scatter)");
            }
        }
    }
}
