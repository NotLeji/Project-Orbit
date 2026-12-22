package mchorse.bbs_mod.vfx.smear;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Accumulates world positions a smeared bone passes through during arc echo copies.
 */
public final class ArcTrail
{
    public static final Map<String, List<Vector3f>> POINTS = new LinkedHashMap<>();
    public static final Map<String, Vector3f> PIVOTS = new LinkedHashMap<>();

    public static boolean active;


    public static void begin()
    {
        active = true;
        POINTS.clear();
        PIVOTS.clear();
    }


    public static void add(String bone, Vector3f pos)
    {
        POINTS.computeIfAbsent(bone, (k) -> new ArrayList<>()).add(pos);
    }


    public static void setPivot(String bone, Vector3f pivot)
    {
        PIVOTS.put(bone, pivot);
    }


    public static void end()
    {
        active = false;
        POINTS.clear();
        PIVOTS.clear();
    }


    private ArcTrail()
    {}
}
