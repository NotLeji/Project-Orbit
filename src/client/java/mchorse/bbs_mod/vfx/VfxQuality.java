package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import net.minecraft.client.MinecraftClient;

/**
 * Global VFX quality resolver. Determines whether preview effects should render at
 * maximum fidelity or at optimized tiers (High / Medium / Low) based on user settings
 * and real-time FPS detection.
 *
 * <p>Export and recording always run at maximum fidelity (High) regardless of settings.</p>
 */
public final class VfxQuality
{
    public static final int TIER_HIGH = 0;
    public static final int TIER_MEDIUM = 1;
    public static final int TIER_LOW = 2;

    private static int dynamicTier = TIER_HIGH;
    private static long lastFpsCheck = 0L;
    private static int lowFpsTicks = 0;
    private static int goodFpsTicks = 0;


    /**
     * True when video recording or video export warmup/capture is currently active.
     */
    public static boolean isExporting()
    {
        try
        {
            if (BBSModClient.getVideoRecorder() != null && BBSModClient.getVideoRecorder().isRecording())
            {
                return true;
            }

            if (BBSModClient.isCapturingFrames())
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {}

        return false;
    }


    public static void setDynamicTierForTest(int tier)
    {
        dynamicTier = Math.max(TIER_HIGH, Math.min(TIER_LOW, tier));
    }


    public static void resetForTest()
    {
        dynamicTier = TIER_HIGH;
        lastFpsCheck = 0L;
        lowFpsTicks = 0;
        goodFpsTicks = 0;
    }


    public static int getDynamicTier()
    {
        return dynamicTier;
    }


    public static int resolveTier(int setting, int currentDynamicTier, boolean exporting)
    {
        if (exporting)
        {
            return TIER_HIGH;
        }

        return switch (setting)
        {
            case 1 -> TIER_HIGH;
            case 2 -> TIER_MEDIUM;
            case 3 -> TIER_LOW;
            default -> currentDynamicTier;
        };
    }


    public static int getEffectiveTier()
    {
        int setting = BBSSettings.vfxQuality != null ? BBSSettings.vfxQuality.get() : 0;

        return resolveTier(setting, dynamicTier, isExporting());
    }


    /**
     * Evaluates real-time client FPS and dynamically shifts quality tier when auto is enabled.
     */
    public static void tick(MinecraftClient client)
    {
        if (client == null)
        {
            return;
        }

        tickFps(client.getCurrentFps(), System.currentTimeMillis());
    }


    /**
     * Updates dynamic FPS hysteresis using the supplied FPS reading and millisecond timestamp.
     */
    public static void tickFps(int fps, long now)
    {
        boolean isAuto = BBSSettings.vfxQuality == null || BBSSettings.vfxQuality.get() == 0;

        if (!isAuto || isExporting())
        {
            dynamicTier = TIER_HIGH;
            lowFpsTicks = 0;
            goodFpsTicks = 0;

            return;
        }

        if (now - lastFpsCheck < 500L)
        {
            return;
        }

        lastFpsCheck = now;

        if (fps < 32 && fps > 0)
        {
            lowFpsTicks++;
            goodFpsTicks = 0;

            if (lowFpsTicks >= 2 && dynamicTier < TIER_LOW)
            {
                dynamicTier++;
                lowFpsTicks = 0;
            }
        }
        else if (fps > 48)
        {
            goodFpsTicks++;
            lowFpsTicks = 0;

            if (goodFpsTicks >= 4 && dynamicTier > TIER_HIGH)
            {
                dynamicTier--;
                goodFpsTicks = 0;
            }
        }
        else
        {
            lowFpsTicks = 0;
            goodFpsTicks = 0;
        }
    }


    public static int getExplosionSteps()
    {
        return getExplosionSteps(getEffectiveTier(), isExporting());
    }


    public static int getExplosionSteps(int tier, boolean exporting)
    {
        if (exporting)
        {
            return 56;
        }

        return switch (tier)
        {
            case TIER_LOW -> 10;
            case TIER_MEDIUM -> 18;
            default -> 36;
        };
    }


    public static int getExplosionOctaves()
    {
        if (isExporting())
        {
            return 4;
        }

        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 2;
            case TIER_MEDIUM -> 3;
            default -> 4;
        };
    }


    public static int getWindSteps(boolean vortex)
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> vortex ? 14 : 8;
            case TIER_MEDIUM -> vortex ? 20 : 12;
            default -> vortex ? 28 : 16;
        };
    }


    public static int getBeamSteps()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 16;
            case TIER_MEDIUM -> 24;
            default -> 48;
        };
    }


    public static int getSmokeSteps()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 8;
            case TIER_MEDIUM -> 14;
            default -> 20;
        };
    }


    public static int getCracksSteps()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 10;
            case TIER_MEDIUM -> 16;
            default -> 24;
        };
    }


    public static int getImpactBlurSamples()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 2;
            case TIER_MEDIUM -> 3;
            default -> 5;
        };
    }


    public static int getImpactShapesMax()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 8;
            case TIER_MEDIUM -> 16;
            default -> 24;
        };
    }


    public static float getSilhouetteScale()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 0.5F;
            case TIER_MEDIUM -> 0.5F;
            default -> 1F;
        };
    }


    public static float getParticleThrottle()
    {
        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 0.35F;
            case TIER_MEDIUM -> 0.65F;
            default -> 1F;
        };
    }


    public static int getPhysMaxBodiesCap(int configured)
    {
        if (configured > 0)
        {
            return configured;
        }

        if (isExporting())
        {
            return 0;
        }

        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 2000;
            case TIER_MEDIUM -> 5000;
            default -> 0;
        };
    }


    private VfxQuality()
    {}
}
