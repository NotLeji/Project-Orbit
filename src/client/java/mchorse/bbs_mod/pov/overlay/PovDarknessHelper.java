package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.util.math.MathHelper;

/**
 * Coordinates POV {@code night_vision}, {@code blindness}, and {@code darkness}
 * lightmap, fog, and sky-cancel overrides.
 */
public class PovDarknessHelper
{
    private static float nightVisionStrength;
    private static float blindnessIntensity;
    private static float darknessIntensity;
    private static float darknessPulse;


    public static void update(float nightVision, float blindness, float darkness, float pulse)
    {
        nightVisionStrength = MathUtils.clamp(nightVision, 0F, 1F);
        blindnessIntensity = MathUtils.clamp(blindness, 0F, 1F);
        darknessIntensity = MathUtils.clamp(darkness, 0F, 1F);
        darknessPulse = MathUtils.clamp(pulse, 0F, 1F);
    }


    public static void reset()
    {
        nightVisionStrength = 0F;
        blindnessIntensity = 0F;
        darknessIntensity = 0F;
        darknessPulse = 0F;
    }


    public static float getNightVisionStrength()
    {
        return nightVisionStrength;
    }


    public static float getBlindnessIntensity()
    {
        return blindnessIntensity;
    }


    public static float getDarknessIntensity()
    {
        return darknessIntensity;
    }


    public static float getDarknessPulse()
    {
        return darknessPulse;
    }


    public static float computeEffectiveDarkness(float ageTicks)
    {
        if (darknessIntensity <= 0.001F)
        {
            return 0F;
        }

        float pulseFactor = darknessPulse > 0F ? darknessPulse : Math.max(0F, MathHelper.cos(ageTicks * MathUtils.PI * 0.025F));

        return MathUtils.clamp(darknessIntensity * 0.45F * pulseFactor, 0F, 1F);
    }


    public static boolean shouldCancelSky()
    {
        return blindnessIntensity > 0.05F;
    }


    /**
     * Applies blindness and darkness fog start/end clamps and fog color darkening.
     */
    public static void applyFog(BackgroundRenderer.FogType fogType, float viewDistance)
    {
        if (blindnessIntensity > 0.001F)
        {
            float dist = MathHelper.lerp(blindnessIntensity, viewDistance, 5F);
            float start = fogType == BackgroundRenderer.FogType.FOG_SKY ? 0F : dist * 0.25F;
            float end = fogType == BackgroundRenderer.FogType.FOG_SKY ? dist * 0.8F : dist;

            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);

            float darken = 1F - blindnessIntensity;
            float fogColor = 0.02F * (1F - darken);

            RenderSystem.setShaderFogColor(fogColor, fogColor, fogColor);
            RenderSystem.clearColor(fogColor, fogColor, fogColor, 0F);
        }

        if (darknessIntensity > 0.001F)
        {
            float dist = MathHelper.lerp(darknessIntensity, viewDistance, 15F);
            float start = fogType == BackgroundRenderer.FogType.FOG_SKY ? 0F : dist * 0.75F;
            float darkColor = 0.03F * (1F - darknessIntensity);

            RenderSystem.setShaderFogStart(Math.min(RenderSystem.getShaderFogStart(), start));
            RenderSystem.setShaderFogEnd(Math.min(RenderSystem.getShaderFogEnd(), dist));
            RenderSystem.setShaderFogColor(darkColor, darkColor, darkColor);
            RenderSystem.clearColor(darkColor, darkColor, darkColor, 0F);
        }
    }
}
