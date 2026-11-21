package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

/**
 * Tracks active POV spyglass and frost FOV zoom multipliers for {@code GameRendererMixin}.
 */
public class PovSpyglassZoomHelper
{
    private static float spyglassIntensity;
    private static float frostIntensity;
    private static float statusFovMultiplier = 1F;
    private static float targetStatusFovMultiplier = 1F;
    private static long lastStatusUpdateNanos;


    public static void update(float spyglass, float frost)
    {
        spyglassIntensity = MathUtils.clamp(spyglass, 0F, 1F);
        frostIntensity = MathUtils.clamp(frost, 0F, 1F);
    }


    public static void updateStatusFov(float multiplier)
    {
        targetStatusFovMultiplier = MathUtils.clamp(multiplier, 0.1F, 3F);

        long now = System.nanoTime();

        if (lastStatusUpdateNanos != 0L)
        {
            float dtSeconds = (now - lastStatusUpdateNanos) * 1.0E-9F;

            stepStatusFov(dtSeconds);
        }

        lastStatusUpdateNanos = now;
    }


    /**
     * Smoothly approaches {@link #targetStatusFovMultiplier} matching vanilla 20 Hz FOV multiplier decay.
     */
    public static void stepStatusFov(float dtSeconds)
    {
        if (dtSeconds <= 0F)
        {
            return;
        }

        double clampedDt = Math.min(dtSeconds, 0.25D);
        float alpha = 1F - (float) Math.pow(0.5D, clampedDt * 20D);

        statusFovMultiplier = Lerps.lerp(statusFovMultiplier, targetStatusFovMultiplier, alpha);
    }


    public static void reset()
    {
        spyglassIntensity = 0F;
        frostIntensity = 0F;
        statusFovMultiplier = 1F;
        targetStatusFovMultiplier = 1F;
        lastStatusUpdateNanos = 0L;
    }


    public static float getSpyglassIntensity()
    {
        return spyglassIntensity;
    }


    public static float getFrostIntensity()
    {
        return frostIntensity;
    }


    public static float getStatusFovMultiplier()
    {
        return statusFovMultiplier;
    }


    public static float getTargetStatusFovMultiplier()
    {
        return targetStatusFovMultiplier;
    }


    /**
     * Computes vanilla FOV scale factor for Speed and Slowness amplifiers ({@code -1} when absent).
     */
    public static float computeStatusFovMultiplier(int speedAmplifier, int slownessAmplifier)
    {
        float speedRatio = 1F;

        if (speedAmplifier >= 0)
        {
            speedRatio *= 1F + 0.2F * (speedAmplifier + 1);
        }

        if (slownessAmplifier >= 0)
        {
            speedRatio *= Math.max(0F, 1F - 0.15F * (slownessAmplifier + 1));
        }

        return (speedRatio + 1F) * 0.5F;
    }


    public static boolean hasActiveFovModifier()
    {
        return spyglassIntensity > 0.001F
            || frostIntensity > 0.001F
            || Math.abs(statusFovMultiplier - 1F) > 0.001F
            || Math.abs(targetStatusFovMultiplier - 1F) > 0.001F;
    }


    /**
     * Applies potion Speed/Slowness, spyglass ({@code 0.1x}), and frost ({@code 0.85x}) FOV scaling onto {@code baseFov}.
     */
    public static double applyFovZoom(double baseFov)
    {
        double fov = baseFov * statusFovMultiplier;

        if (spyglassIntensity > 0.001F)
        {
            fov = Lerps.lerp(fov, fov * 0.1D, spyglassIntensity);
        }

        if (frostIntensity > 0.001F)
        {
            fov = Lerps.lerp(fov, fov * 0.85D, frostIntensity);
        }

        return fov;
    }


    /**
     * Collects spyglass and frost intensities from a screen effect clip.
     */
    public static float resolveZoomFromEffect(ScreenEffectPovActionClip clip, float relativeTick, String targetType)
    {
        if (clip == null || !clip.enabled.get() || !targetType.equals(clip.effectType.get()))
        {
            return 0F;
        }

        return clip.resolveIntensity(relativeTick);
    }
}
