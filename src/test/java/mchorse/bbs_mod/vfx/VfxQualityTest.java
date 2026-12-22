package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.vfx.quality.VfxQuality;

/**
 * Standalone headless test verifying {@link VfxQuality} tier resolution,
 * Auto FPS hysteresis, and forced {@link VfxQuality#TIER_HIGH} during export.
 */
public final class VfxQualityTest
{
    public static void main(String[] args)
    {
        BBSSettings.vfxQuality = new ValueInt("vfx_quality", VfxQuality.MODE_AUTO, 0, 3);

        testQualityTiers();
        testDynamicQualityAuto();
        testAutoHysteresis();
        testExportOverridesQuality();
        testConfiguredBodiesPreserved();

        System.out.println("VfxQualityTest PASSED");
    }


    private static void reset()
    {
        VfxQuality.setExportOverrideForTest(false);
        VfxQuality.setDynamicTierForTest(VfxQuality.TIER_HIGH);
        BBSSettings.vfxQuality.set(VfxQuality.MODE_AUTO);
    }


    private static void testQualityTiers()
    {
        reset();

        BBSSettings.vfxQuality.set(VfxQuality.MODE_HIGH);
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getEffectiveTier(), "high tier");
        assertEq(36, VfxQuality.getExplosionSteps(), "high explosion steps");
        assertEq(4, VfxQuality.getExplosionOctaves(), "high explosion octaves");
        assertEq(28, VfxQuality.getWindSteps(true), "high wind vortex steps");
        assertEq(16, VfxQuality.getWindSteps(false), "high wind ambient steps");
        assertClose(0.75F, VfxQuality.getWindRenderScale(), "high wind preview scale");
        assertEq(48, VfxQuality.getBeamSteps(), "high beam steps");
        assertEq(20, VfxQuality.getSmokeSteps(), "high smoke steps");
        assertEq(24, VfxQuality.getCracksSteps(), "high cracks steps");
        assertEq(5, VfxQuality.getImpactBlurSamples(), "high impact blur");
        assertEq(24, VfxQuality.getImpactShapesMax(), "high impact shapes");
        assertClose(1F, VfxQuality.getSilhouetteScale(), "high silhouette scale");
        assertClose(1F, VfxQuality.getParticleThrottle(), "high particle throttle");
        assertEq(0, VfxQuality.getPhysMaxBodiesCap(0), "high phys cap");

        BBSSettings.vfxQuality.set(VfxQuality.MODE_MEDIUM);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getEffectiveTier(), "medium tier");
        assertEq(18, VfxQuality.getExplosionSteps(), "medium explosion steps");
        assertEq(3, VfxQuality.getExplosionOctaves(), "medium explosion octaves");
        assertEq(20, VfxQuality.getWindSteps(true), "medium wind vortex steps");
        assertEq(12, VfxQuality.getWindSteps(false), "medium wind ambient steps");
        assertClose(0.65F, VfxQuality.getWindRenderScale(), "medium wind preview scale");
        assertEq(24, VfxQuality.getBeamSteps(), "medium beam steps");
        assertEq(14, VfxQuality.getSmokeSteps(), "medium smoke steps");
        assertEq(16, VfxQuality.getCracksSteps(), "medium cracks steps");
        assertEq(3, VfxQuality.getImpactBlurSamples(), "medium impact blur");
        assertEq(16, VfxQuality.getImpactShapesMax(), "medium impact shapes");
        assertClose(0.5F, VfxQuality.getSilhouetteScale(), "medium silhouette scale");
        assertClose(0.65F, VfxQuality.getParticleThrottle(), "medium particle throttle");
        assertEq(5000, VfxQuality.getPhysMaxBodiesCap(0), "medium phys cap");

        BBSSettings.vfxQuality.set(VfxQuality.MODE_LOW);
        assertEq(VfxQuality.TIER_LOW, VfxQuality.getEffectiveTier(), "low tier");
        assertEq(10, VfxQuality.getExplosionSteps(), "low explosion steps");
        assertEq(2, VfxQuality.getExplosionOctaves(), "low explosion octaves");
        assertEq(14, VfxQuality.getWindSteps(true), "low wind vortex steps");
        assertEq(8, VfxQuality.getWindSteps(false), "low wind ambient steps");
        assertClose(0.5F, VfxQuality.getWindRenderScale(), "low wind preview scale");
        assertEq(16, VfxQuality.getBeamSteps(), "low beam steps");
        assertEq(8, VfxQuality.getSmokeSteps(), "low smoke steps");
        assertEq(10, VfxQuality.getCracksSteps(), "low cracks steps");
        assertEq(2, VfxQuality.getImpactBlurSamples(), "low impact blur");
        assertEq(8, VfxQuality.getImpactShapesMax(), "low impact shapes");
        assertClose(0.5F, VfxQuality.getSilhouetteScale(), "low silhouette scale");
        assertClose(0.35F, VfxQuality.getParticleThrottle(), "low particle throttle");
        assertEq(2000, VfxQuality.getPhysMaxBodiesCap(0), "low phys cap");
    }


    private static void testDynamicQualityAuto()
    {
        reset();

        BBSSettings.vfxQuality.set(VfxQuality.MODE_HIGH);
        VfxQuality.setDynamicTierForTest(VfxQuality.TIER_LOW);
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getEffectiveTier(), "high ignores dynamic");

        BBSSettings.vfxQuality.set(VfxQuality.MODE_MEDIUM);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getEffectiveTier(), "medium ignores dynamic");

        BBSSettings.vfxQuality.set(VfxQuality.MODE_LOW);
        assertEq(VfxQuality.TIER_LOW, VfxQuality.getEffectiveTier(), "low ignores dynamic");

        BBSSettings.vfxQuality.set(VfxQuality.MODE_AUTO);
        assertEq(VfxQuality.TIER_LOW, VfxQuality.getEffectiveTier(), "auto follows low");

        VfxQuality.setDynamicTierForTest(VfxQuality.TIER_MEDIUM);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getEffectiveTier(), "auto follows medium");

        VfxQuality.setDynamicTierForTest(VfxQuality.TIER_HIGH);
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getEffectiveTier(), "auto follows high");
    }


    private static void testAutoHysteresis()
    {
        reset();

        VfxQuality.evaluateFpsSample(25);
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getDynamicTier(), "1 low sample does not downgrade");

        VfxQuality.evaluateFpsSample(25);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getDynamicTier(), "2 low samples downgrade to medium");

        VfxQuality.evaluateFpsSample(40);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getDynamicTier(), "deadband holds tier");

        VfxQuality.evaluateFpsSample(60);
        VfxQuality.evaluateFpsSample(60);
        VfxQuality.evaluateFpsSample(60);
        assertEq(VfxQuality.TIER_MEDIUM, VfxQuality.getDynamicTier(), "3 high samples do not upgrade");

        VfxQuality.evaluateFpsSample(60);
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getDynamicTier(), "4 high samples upgrade to high");
    }


    private static void testExportOverridesQuality()
    {
        reset();

        BBSSettings.vfxQuality.set(VfxQuality.MODE_LOW);
        assertEq(VfxQuality.TIER_LOW, VfxQuality.getEffectiveTier(), "preview low before export");

        VfxQuality.setExportOverrideForTest(true);
        assertTrue(VfxQuality.isExporting(), "export active");
        assertEq(VfxQuality.TIER_HIGH, VfxQuality.getEffectiveTier(), "export forces high");
        assertEq(56, VfxQuality.getExplosionSteps(), "export explosion steps");
        assertEq(4, VfxQuality.getExplosionOctaves(), "export explosion octaves");
        assertEq(48, VfxQuality.getBeamSteps(), "export beam steps");
        assertEq(20, VfxQuality.getSmokeSteps(), "export smoke steps");
        assertEq(24, VfxQuality.getCracksSteps(), "export cracks steps");
        assertEq(5, VfxQuality.getImpactBlurSamples(), "export impact blur");
        assertEq(24, VfxQuality.getImpactShapesMax(), "export impact shapes");
        assertClose(1F, VfxQuality.getSilhouetteScale(), "export silhouette scale");
        assertClose(1F, VfxQuality.getWindRenderScale(), "export wind render scale");
        assertEq(0, VfxQuality.getPhysMaxBodiesCap(0), "export phys cap unlimited");

        VfxQuality.setExportOverrideForTest(false);
        assertEq(VfxQuality.TIER_LOW, VfxQuality.getEffectiveTier(), "returns to low after export");
    }


    private static void testConfiguredBodiesPreserved()
    {
        reset();

        assertEq(1234, VfxQuality.getPhysMaxBodiesCap(1234), "explicit cap preserved");
    }


    private static void assertEq(int expected, int actual, String label)
    {
        if (expected != actual)
        {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }


    private static void assertClose(float expected, float actual, String label)
    {
        if (Math.abs(expected - actual) > 0.001F)
        {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }


    private static void assertTrue(boolean value, String label)
    {
        if (!value)
        {
            throw new AssertionError(label + ": expected true");
        }
    }
}
