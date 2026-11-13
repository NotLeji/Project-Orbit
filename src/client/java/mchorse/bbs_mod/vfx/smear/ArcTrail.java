package mchorse.bbs_mod.vfx.smear;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Accumulates the world positions a smeared bone passes through during arc echo copies.
 */
public final class ArcTrail
{
    public static boolean active;
    public static final Map<String, List<Vector3f>> points = new LinkedHashMap<>();
    public static final Map<String, Vector3f> pivots = new LinkedHashMap<>();


    private ArcTrail()
    {}


    public static void begin()
    {
        active = true;
        points.clear();
        pivots.clear();
    }


    public static void add(String bone, Vector3f pos)
    {
        points.computeIfAbsent(bone, (k) -> new ArrayList<>()).add(pos);
    }


    public static void setPivot(String bone, Vector3f pivot)
    {
        pivots.put(bone, pivot);
    }


    public static void end()
    {
        active = false;
        points.clear();
        pivots.clear();
    }
}
