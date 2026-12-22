package mchorse.bbs_mod.vfx.quality;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.VideoExportSession;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Global VFX quality resolver. Supports Auto / High / Medium / Low preview presets
 * with real-time FPS hysteresis in Auto mode.
 *
 * <p>Video export and recording ALWAYS force {@link #TIER_HIGH} regardless of the
 * configured preview preset.</p>
 */
public final class VfxQuality
{
    public static final int MODE_AUTO = 0;
    public static final int MODE_HIGH = 1;
    public static final int MODE_MEDIUM = 2;
    public static final int MODE_LOW = 3;

    public static final int TIER_HIGH = 0;
    public static final int TIER_MEDIUM = 1;
    public static final int TIER_LOW = 2;

    private static final Logger LOG = LoggerFactory.getLogger("bbs");
    private static final long FPS_CHECK_INTERVAL_MS = 500L;

    private static int dynamicTier = TIER_HIGH;
    private static long lastFpsCheck = 0L;
    private static int lowFpsTicks = 0;
    private static int goodFpsTicks = 0;
    private static boolean exportOverrideForTest = false;
    private static boolean lastExporting = false;


    /**
     * True when video recording or video export is currently active.
     */
    public static boolean isExporting()
    {
        if (exportOverrideForTest)
        {
            return true;
        }

        try
        {
            if (VideoExportSession.isAnyExportActive())
            {
                return true;
            }

            if (BBSModClient.isCapturingFrames())
            {
                return true;
            }

            if (BBSModClient.getVideoRecorder() != null && BBSModClient.getVideoRecorder().isRecording())
            {
                return true;
            }
        }
        catch (Throwable ignored)
        {
            /* Headless unit tests run without client/LWJGL classes initialized. */
        }

        return false;
    }


    public static void setExportOverrideForTest(boolean exporting)
    {
        exportOverrideForTest = exporting;
    }


    public static void setDynamicTierForTest(int tier)
    {
        dynamicTier = Math.max(TIER_HIGH, Math.min(TIER_LOW, tier));
        lowFpsTicks = 0;
        goodFpsTicks = 0;
    }


    public static int getDynamicTier()
    {
        return dynamicTier;
    }


    /**
     * Resolves the current effective quality tier (0 = High, 1 = Medium, 2 = Low).
     */
    public static int getEffectiveTier()
    {
        boolean exporting = isExporting();

        if (exporting != lastExporting)
        {
            lastExporting = exporting;

            if (exporting)
            {
                int setting = BBSSettings.vfxQuality != null ? BBSSettings.vfxQuality.get() : MODE_AUTO;

                LOG.info("[bbsvfx] export active: forcing VFX quality to TIER_HIGH (preview mode={})", setting);
            }
        }

        if (exporting)
        {
            return TIER_HIGH;
        }

        int setting = BBSSettings.vfxQuality != null ? BBSSettings.vfxQuality.get() : MODE_AUTO;

        return switch (setting)
        {
            case MODE_HIGH -> TIER_HIGH;
            case MODE_MEDIUM -> TIER_MEDIUM;
            case MODE_LOW -> TIER_LOW;
            default -> dynamicTier;
        };
    }


    /**
     * Evaluates real-time client FPS and dynamically shifts quality tier when Auto is enabled.
     */
    public static void tick(MinecraftClient client)
    {
        if (client == null)
        {
            return;
        }

        boolean isAuto = BBSSettings.vfxQuality == null || BBSSettings.vfxQuality.get() == MODE_AUTO;

        if (!isAuto || isExporting())
        {
            dynamicTier = TIER_HIGH;
            lowFpsTicks = 0;
            goodFpsTicks = 0;

            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastFpsCheck < FPS_CHECK_INTERVAL_MS)
        {
            return;
        }

        lastFpsCheck = now;
        evaluateFpsSample(client.getCurrentFps());
    }


    /**
     * Applies one FPS sample to the Auto hysteresis state machine (downgrade below 32 FPS
     * after 2 samples, upgrade above 48 FPS after 4 samples).
     */
    public static void evaluateFpsSample(int fps)
    {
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
        if (isExporting())
        {
            return 56;
        }

        return switch (getEffectiveTier())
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


    public static float getWindRenderScale()
    {
        if (isExporting())
        {
            return 1F;
        }

        return switch (getEffectiveTier())
        {
            case TIER_LOW -> 0.5F;
            case TIER_MEDIUM -> 0.65F;
            default -> 0.75F;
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
