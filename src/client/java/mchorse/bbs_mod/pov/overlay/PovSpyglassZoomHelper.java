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


    public static void update(float spyglass, float frost)
    {
        spyglassIntensity = MathUtils.clamp(spyglass, 0F, 1F);
        frostIntensity = MathUtils.clamp(frost, 0F, 1F);
    }


    public static void reset()
    {
        spyglassIntensity = 0F;
        frostIntensity = 0F;
    }


    public static float getSpyglassIntensity()
    {
        return spyglassIntensity;
    }


    public static float getFrostIntensity()
    {
        return frostIntensity;
    }


    /**
     * Applies spyglass ({@code 0.1x}) and frost ({@code 0.85x}) FOV scaling onto {@code baseFov}.
     */
    public static double applyFovZoom(double baseFov)
    {
        double fov = baseFov;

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
