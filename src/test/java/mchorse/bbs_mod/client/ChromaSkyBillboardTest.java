package mchorse.bbs_mod.client;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Headless verification for {@link ChromaSkyBillboard#computeQuadLayout(Matrix4f, float, float)}.
 */
public class ChromaSkyBillboardTest
{
    public static void main(String[] args)
    {
        testStandardPerspectiveCoverage();
        testUltrawideAndExtremeFovCoverage();
        testFarPlaneClamping();
        testNearPlaneClamping();
        testDegenerateFallback();

        System.out.println("ChromaSkyBillboardTest PASSED");
    }


    private static void testStandardPerspectiveCoverage()
    {
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 512F);
        ChromaSkyBillboard.QuadLayout layout = ChromaSkyBillboard.computeQuadLayout(projection, 32F, 70F);

        check(Math.abs(layout.distance - 32F) < 1e-4F, "Expected distance 32, got " + layout.distance);
        assertCoversViewport(projection, layout, "standard 16:9 @ 70 deg");
    }


    private static void testUltrawideAndExtremeFovCoverage()
    {
        Matrix4f ultrawideLowFov = new Matrix4f().perspective((float) Math.toRadians(30D), 21F / 9F, 0.05F, 512F);
        ChromaSkyBillboard.QuadLayout lowLayout = ChromaSkyBillboard.computeQuadLayout(ultrawideLowFov, 24F, 70F);

        assertCoversViewport(ultrawideLowFov, lowLayout, "ultrawide 21:9 @ 30 deg");

        Matrix4f wideHighFov = new Matrix4f().perspective((float) Math.toRadians(120D), 16F / 9F, 0.05F, 512F);
        ChromaSkyBillboard.QuadLayout highLayout = ChromaSkyBillboard.computeQuadLayout(wideHighFov, 16F, 70F);

        assertCoversViewport(wideHighFov, highLayout, "wide 16:9 @ 120 deg");

        Matrix4f portrait = new Matrix4f().perspective((float) Math.toRadians(80D), 9F / 16F, 0.05F, 512F);
        ChromaSkyBillboard.QuadLayout portraitLayout = ChromaSkyBillboard.computeQuadLayout(portrait, 20F, 70F);

        assertCoversViewport(portrait, portraitLayout, "portrait 9:16 @ 80 deg");
    }


    private static void testFarPlaneClamping()
    {
        Matrix4f shortFar = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 128F);
        ChromaSkyBillboard.QuadLayout layout = ChromaSkyBillboard.computeQuadLayout(shortFar, 256F, 70F);

        check(layout.distance < 128F && layout.distance > 120F, "Expected distance clamped just inside zFar=128, got " + layout.distance);
        assertCoversViewport(shortFar, layout, "far-clamped 256 -> 128");
    }


    private static void testNearPlaneClamping()
    {
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 512F);
        ChromaSkyBillboard.QuadLayout layout = ChromaSkyBillboard.computeQuadLayout(projection, 0.01F, 70F);

        check(layout.distance > 0.05F && layout.distance < 0.06F, "Expected distance clamped just beyond zNear=0.05, got " + layout.distance);
        assertCoversViewport(projection, layout, "near-clamped 0.01 -> 0.05+");
    }


    private static void testDegenerateFallback()
    {
        ChromaSkyBillboard.QuadLayout nullLayout = ChromaSkyBillboard.computeQuadLayout(null, 20F, 70F);

        check(Float.isFinite(nullLayout.distance) && nullLayout.distance > 0F, "Null projection distance must be finite and positive");
        check(Float.isFinite(nullLayout.halfWidth) && nullLayout.halfWidth > 0F, "Null projection halfWidth must be finite and positive");
        check(Float.isFinite(nullLayout.halfHeight) && nullLayout.halfHeight > 0F, "Null projection halfHeight must be finite and positive");

        Matrix4f ortho = new Matrix4f().setOrtho(-1F, 1F, -1F, 1F, 0.1F, 100F);
        ChromaSkyBillboard.QuadLayout orthoLayout = ChromaSkyBillboard.computeQuadLayout(ortho, 20F, 70F);

        check(Float.isFinite(orthoLayout.halfWidth) && orthoLayout.halfWidth > 0F, "Ortho fallback halfWidth must be finite and positive");
    }


    private static void assertCoversViewport(Matrix4f projection, ChromaSkyBillboard.QuadLayout layout, String label)
    {
        float[][] corners = new float[][] {
            { -layout.halfWidth, -layout.halfHeight },
            { layout.halfWidth, -layout.halfHeight },
            { layout.halfWidth, layout.halfHeight },
            { -layout.halfWidth, layout.halfHeight }
        };

        for (float[] corner : corners)
        {
            Vector4f clip = new Vector4f(corner[0], corner[1], -layout.distance, 1F).mul(projection);

            check(clip.w > 0F, label + ": clip.w must be positive, got " + clip.w);

            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            float ndcZ = clip.z / clip.w;

            check(Math.abs(ndcX) > 1.0F, label + ": expected |ndcX| > 1.0 to cover screen edge, got " + ndcX);
            check(Math.abs(ndcY) > 1.0F, label + ": expected |ndcY| > 1.0 to cover screen edge, got " + ndcY);
            check(ndcZ > -1.0F && ndcZ < 1.0F, label + ": expected ndcZ strictly inside (-1, 1), got " + ndcZ);
        }
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
