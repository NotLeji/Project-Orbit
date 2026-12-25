package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.replays.PlacementBrush;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;

/**
 * Client-facing placement geometry helpers delegating formation math to {@link PlacementBrush}.
 */
public class CharacterPlacementMath
{
    public static final int MAX_BRUSH_POINTS = PlacementBrush.MAX_BRUSH_POINTS;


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
        PlacementBrush.Shape shape = mode == null ? PlacementBrush.Shape.SINGLE : mode.shape;

        return PlacementBrush.generatePoints(shape, center, yawDegrees, radius, count, spacing, seed);
    }


    public enum BrushMode
    {
        SINGLE(PlacementBrush.Shape.SINGLE),
        CIRCLE(PlacementBrush.Shape.CIRCLE),
        RING(PlacementBrush.Shape.RING),
        ARC(PlacementBrush.Shape.ARC),
        SQUARE(PlacementBrush.Shape.SQUARE),
        GRID(PlacementBrush.Shape.GRID),
        LINE(PlacementBrush.Shape.LINE),
        SPIRAL(PlacementBrush.Shape.SPIRAL),
        SCATTER(PlacementBrush.Shape.SCATTER);

        public final PlacementBrush.Shape shape;


        BrushMode(PlacementBrush.Shape shape)
        {
            this.shape = shape;
        }
    }
}
