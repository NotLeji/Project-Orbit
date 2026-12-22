package mchorse.bbs_mod.forms.forms;

/**
 * Pure math helpers for procedural 3D Motion FX geometry parameters.
 * Ported from BBS FX Toolkit (MIT License, Copyright 2026 ZCode).
 */
public final class FxParams
{
    private FxParams()
    {}


    public static int count(int base, int userCount)
    {
        return Math.max(3, userCount + base - 24);
    }


    public static float thickness(float userThickness)
    {
        return userThickness / 0.12F;
    }


    public static float mix(float colorMix, float baseT)
    {
        return clamp01(baseT + (colorMix - 0.5F) * 2F);
    }


    public static float fade(float alpha, float fadeCurve)
    {
        return (float) Math.pow(Math.max(0F, alpha), fadeCurve);
    }


    public static float life(float progress, boolean loop, float fadeCurve)
    {
        if (loop || fadeCurve == 1F)
        {
            return 1F;
        }

        if (progress >= 1F)
        {
            return 0F;
        }

        return (float) Math.pow(Math.max(0F, 1F - progress), fadeCurve - 1F);
    }


    public static float flicker(float flickerRate, float time, float seed)
    {
        if (flickerRate <= 0F || flickerRate == 1F)
        {
            return 1F;
        }

        float amp = Math.min(0.45F, 0.1F + Math.abs(flickerRate - 1F) * 0.2F);

        return (1F - amp) + amp * (float) Math.sin(time * 0.12F * seed * flickerRate);
    }


    public static float layer(int layers, int index)
    {
        return layers <= 1 ? 0F : (float) index / (layers - 1);
    }


    public static float offset(int layers, int index, float size, float height)
    {
        return (index - (layers - 1) * 0.5F) * size * height * 0.2F;
    }


    private static float clamp01(float v)
    {
        return Math.max(0F, Math.min(1F, v));
    }
}
