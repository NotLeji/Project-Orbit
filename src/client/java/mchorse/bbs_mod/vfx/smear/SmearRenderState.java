package mchorse.bbs_mod.vfx.smear;

import mchorse.bbs_mod.utils.pose.Pose;

import java.util.Set;

/**
 * Shared render state driving per-bone and whole-form smear echo passes.
 */
public final class SmearRenderState
{
    public static boolean active;
    public static boolean linesPending;
    public static float fraction;
    public static float stretch;
    public static float dissolve;
    public static Object target;

    public static boolean arc;
    public static Set<String> hide;
    public static float arcStretch;
    public static float arcTaper;
    public static Pose presentPose;


    public static void begin(Object renderer, float fractionVal, float stretchVal, float dissolveVal)
    {
        active = true;
        target = renderer;
        fraction = fractionVal;
        stretch = stretchVal;
        dissolve = dissolveVal;
    }


    public static void beginArc(Object renderer, float dissolveVal, Set<String> hideBones,
        float arcStretchVal, float arcTaperVal, Pose present)
    {
        active = true;
        arc = true;
        target = renderer;
        dissolve = dissolveVal;
        hide = hideBones;
        arcStretch = arcStretchVal;
        arcTaper = arcTaperVal;
        presentPose = present;
        fraction = 0F;
        stretch = 0F;
    }


    public static void end()
    {
        active = false;
        arc = false;
        target = null;
        hide = null;
        fraction = 0F;
        stretch = 0F;
        dissolve = 0F;
        arcStretch = 0F;
        arcTaper = 0F;
        presentPose = null;
    }


    private SmearRenderState()
    {}
}
