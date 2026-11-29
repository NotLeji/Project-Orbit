package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.utils.MathUtils;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Pure placement geometry helpers for cursor-to-world replay placement.
 */
public class ReplayPlacementMath
{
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
}
