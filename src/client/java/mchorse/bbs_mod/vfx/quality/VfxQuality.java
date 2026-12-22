package mchorse.bbs_mod.vfx.quality;

/**
 * VFX quality resolver. Locked to {@link #TIER_HIGH} during the 1:1 visual parity port;
 * Phase 8 wires dynamic Auto/High/Medium/Low preview presets with forced High on export.
 */
public final class VfxQuality
{
    public static final int TIER_HIGH = 0;
    public static final int TIER_MEDIUM = 1;
    public static final int TIER_LOW = 2;


    public static int getEffectiveTier()
    {
        return TIER_HIGH;
    }


    public static boolean isExporting()
    {
        return false;
    }


    public static int getExplosionSteps()
    {
        return 36;
    }


    public static int getExplosionOctaves()
    {
        return 4;
    }


    public static int getWindSteps(boolean vortex)
    {
        return vortex ? 28 : 16;
    }


    public static int getBeamSteps()
    {
        return 48;
    }


    public static int getSmokeSteps()
    {
        return 20;
    }


    public static int getCracksSteps()
    {
        return 24;
    }


    public static int getImpactBlurSamples()
    {
        return 5;
    }


    public static int getImpactShapesMax()
    {
        return 24;
    }


    public static float getSilhouetteScale()
    {
        return 1F;
    }


    public static float getParticleThrottle()
    {
        return 1F;
    }


    public static int getPhysMaxBodiesCap(int configured)
    {
        return Math.max(0, configured);
    }


    private VfxQuality()
    {}
}
