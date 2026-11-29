package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pure placement geometry and brush layout helpers for cursor-to-world replay placement.
 */
public class ReplayPlacementMath
{
    public static final int MAX_BRUSH_POINTS = 64;
    private static final double GOLDEN_ANGLE = Math.PI * (3D - Math.sqrt(5D));


    public static Vector3d snapPosition(Vector3d hit, boolean snapToBlockCenter)
    {
        if (!snapToBlockCenter)
        {
            return new Vector3d(hit);
        }

        return new Vector3d(Math.floor(hit.x) + 0.5D, Math.round(hit.y), Math.floor(hit.z) + 0.5D);
    }


    public static Vector3d fallbackAirPosition(Vector3d rayOrigin, Vector3f rayDirection, double distance)
    {
        Vector3f dir = new Vector3f(rayDirection);

        if (dir.lengthSquared() > 1e-8F)
        {
            dir.normalize();
        }
        else
        {
            dir.set(0F, 0F, 1F);
        }

        return new Vector3d(rayOrigin).add(dir.x * distance, dir.y * distance, dir.z * distance);
    }


    public static float facingCameraYaw(float cameraYawRadians)
    {
        return MathUtils.toDeg(cameraYawRadians);
    }


    public static float wrapDegrees(float degrees)
    {
        return MathHelper.wrapDegrees(degrees);
    }


    public static float clampPitch(float pitch)
    {
        return MathUtils.clamp(pitch, -90F, 90F);
    }


    public static float stepYaw(float currentYaw, float stepDegrees)
    {
        return wrapDegrees(currentYaw + stepDegrees);
    }


    public static List<Vector3d> generateBrushPoints(BrushMode mode, Vector3d center, float yawDegrees, float radius, int count, float spacing, long seed)
    {
        List<Vector3d> points = new ArrayList<>();
        BrushMode activeMode = mode == null ? BrushMode.SINGLE : mode;

        if (activeMode == BrushMode.SINGLE)
        {
            points.add(new Vector3d(center));

            return points;
        }

        double yawRad = Math.toRadians(yawDegrees);
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        int clampedCount = MathUtils.clamp(count, 1, MAX_BRUSH_POINTS);
        double clampedRadius = Math.max(0.5D, radius);
        double clampedSpacing = Math.max(0.5D, spacing);

        if (activeMode == BrushMode.CIRCLE)
        {
            for (int i = 0; i < clampedCount; i++)
            {
                double r = clampedCount == 1 ? 0D : clampedRadius * Math.sqrt((double) i / (clampedCount - 1));
                double angle = yawRad + i * GOLDEN_ANGLE;

                points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
            }
        }
        else if (activeMode == BrushMode.RING)
        {
            for (int i = 0; i < clampedCount; i++)
            {
                double angle = yawRad + (Math.PI * 2D * i) / clampedCount;

                points.add(new Vector3d(center.x + Math.cos(angle) * clampedRadius, center.y, center.z + Math.sin(angle) * clampedRadius));
            }
        }
        else if (activeMode == BrushMode.ARC)
        {
            for (int i = 0; i < clampedCount; i++)
            {
                double t = clampedCount == 1 ? 0.5D : (double) i / (clampedCount - 1);
                double angle = yawRad + (t - 0.5D) * Math.PI;

                points.add(new Vector3d(center.x + Math.cos(angle) * clampedRadius, center.y, center.z + Math.sin(angle) * clampedRadius));
            }
        }
        else if (activeMode == BrushMode.SQUARE)
        {
            for (int i = 0; i < clampedCount; i++)
            {
                double perimeter = (4D * i) / clampedCount;
                int edge = (int) Math.floor(perimeter) & 3;
                double u = ((perimeter - Math.floor(perimeter)) * 2D - 1D) * clampedRadius;
                double lx = 0D;
                double lz = 0D;

                if (edge == 0)
                {
                    lx = u;
                    lz = -clampedRadius;
                }
                else if (edge == 1)
                {
                    lx = clampedRadius;
                    lz = u;
                }
                else if (edge == 2)
                {
                    lx = -u;
                    lz = clampedRadius;
                }
                else
                {
                    lx = -clampedRadius;
                    lz = -u;
                }

                double rx = lx * cos - lz * sin;
                double rz = lx * sin + lz * cos;

                points.add(new Vector3d(center.x + rx, center.y, center.z + rz));
            }
        }
        else if (activeMode == BrushMode.SPIRAL)
        {
            for (int i = 0; i < clampedCount; i++)
            {
                double t = clampedCount == 1 ? 0D : (double) i / (clampedCount - 1);
                double r = t * clampedRadius;
                double angle = yawRad + t * Math.PI * 4D;

                points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
            }
        }
        else if (activeMode == BrushMode.GRID)
        {
            int steps = (int) Math.floor(clampedRadius / clampedSpacing);
            List<int[]> cells = new ArrayList<>();

            for (int gx = -steps; gx <= steps; gx++)
            {
                for (int gz = -steps; gz <= steps; gz++)
                {
                    cells.add(new int[] {gx, gz});
                }
            }

            cells.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));

            int limit = Math.min(cells.size(), MAX_BRUSH_POINTS);

            for (int i = 0; i < limit; i++)
            {
                int[] cell = cells.get(i);
                double lx = cell[0] * clampedSpacing;
                double lz = cell[1] * clampedSpacing;
                double rx = lx * cos - lz * sin;
                double rz = lx * sin + lz * cos;

                points.add(new Vector3d(center.x + rx, center.y, center.z + rz));
            }

            if (points.isEmpty())
            {
                points.add(new Vector3d(center));
            }
        }
        else if (activeMode == BrushMode.LINE)
        {
            double halfSpan = (clampedCount - 1) * clampedSpacing * 0.5D;

            for (int i = 0; i < clampedCount; i++)
            {
                double offset = i * clampedSpacing - halfSpan;

                points.add(new Vector3d(center.x + cos * offset, center.y, center.z + sin * offset));
            }
        }
        else
        {
            Random random = new Random(seed);

            for (int i = 0; i < clampedCount; i++)
            {
                double r = clampedRadius * Math.sqrt(random.nextDouble());
                double angle = random.nextDouble() * Math.PI * 2D;

                points.add(new Vector3d(center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r));
            }
        }

        return points;
    }


    public enum BrushMode
    {
        SINGLE,
        CIRCLE,
        RING,
        ARC,
        SQUARE,
        GRID,
        LINE,
        SPIRAL,
        SCATTER
    }
}
