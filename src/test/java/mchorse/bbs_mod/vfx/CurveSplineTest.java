package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.forms.CurveSpline;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Standalone verification for {@link CurveSpline}.
 */
public class CurveSplineTest
{
    public static void main(String[] args)
    {
        sampleIsEndpointValid();
        analyticPointAndTangent();
        trimRestrictsParameterRange();
        followOffsetAllowsNegativeChaining();
        System.out.println("CurveSplineTest passed");
    }


    private static void followOffsetAllowsNegativeChaining()
    {
        mchorse.bbs_mod.forms.forms.AnchorForm form = new mchorse.bbs_mod.forms.forms.AnchorForm();
        mchorse.bbs_mod.settings.values.numeric.ValueFloat offset =
            (mchorse.bbs_mod.settings.values.numeric.ValueFloat) form.get("follow_offset");

        check(offset != null, "Form must expose follow_offset");
        offset.set(-0.25F);
        checkNear(-0.25F, offset.get(), 0.001F, "Negative follow_offset must be preserved");
        offset.setRuntimeValue(-0.15F);
        checkNear(-0.15F, offset.get(), 0.001F, "Runtime negative follow_offset must be preserved");
        offset.setRuntimeValue(-2.5F);
        checkNear(-1F, offset.get(), 0.001F, "Runtime follow_offset must clamp lower bound at -1");
        offset.setRuntimeValue(2.5F);
        checkNear(1F, offset.get(), 0.001F, "Runtime follow_offset must clamp upper bound at 1");
    }


    private static void sampleIsEndpointValid()
    {
        List<Vector3f> positions = Arrays.asList(
            new Vector3f(0F, 0F, 0F),
            new Vector3f(10F, 0F, 0F),
            new Vector3f(20F, 0F, 0F),
            new Vector3f(30F, 0F, 0F)
        );
        float[] widths = new float[]{1F, 1F, 1F, 1F};
        List<CurveSpline.Sample> samples = CurveSpline.build(positions, widths, 10, false);

        check(!samples.isEmpty(), "Samples must not be empty");
        checkNear(0F, samples.get(0).pos.x, 0.001F, "First sample X");
        checkNear(30F, samples.get(samples.size() - 1).pos.x, 0.001F, "Last sample X");
    }


    private static void analyticPointAndTangent()
    {
        List<Vector3f> positions = Arrays.asList(
            new Vector3f(0F, 0F, 0F),
            new Vector3f(10F, 0F, 0F),
            new Vector3f(20F, 0F, 0F),
            new Vector3f(30F, 0F, 0F)
        );
        Vector3f pt = CurveSpline.point(positions, 1, 0F, false);

        checkNear(10F, pt.x, 0.001F, "Span 1 u=0 X");

        Vector3f tan = CurveSpline.tangent(positions, 1, 0F, false);

        check(tan.x > 0F, "Tangent X must be positive");
        checkNear(0F, tan.y, 0.001F, "Tangent Y");
        checkNear(0F, tan.z, 0.001F, "Tangent Z");
    }


    private static void trimRestrictsParameterRange()
    {
        List<Vector3f> positions = Arrays.asList(
            new Vector3f(0F, 0F, 0F),
            new Vector3f(10F, 0F, 0F),
            new Vector3f(20F, 0F, 0F),
            new Vector3f(30F, 0F, 0F)
        );
        float[] widths = new float[]{1F, 1F, 1F, 1F};
        List<CurveSpline.Sample> samples = CurveSpline.build(positions, widths, 10, false);
        List<CurveSpline.Sample> trimmed = CurveSpline.trim(samples, 0.25F, 0.75F);

        check(!trimmed.isEmpty(), "Trimmed samples must not be empty");

        float firstX = trimmed.get(0).pos.x;
        float lastX = trimmed.get(trimmed.size() - 1).pos.x;

        check(firstX >= 7F && firstX <= 8F, "Trimmed first X out of range: " + firstX);
        check(lastX >= 22F && lastX <= 23F, "Trimmed last X out of range: " + lastX);
    }


    private static void check(boolean cond, String msg)
    {
        if (!cond)
        {
            throw new AssertionError(msg);
        }
    }


    private static void checkNear(float expected, float actual, float eps, String msg)
    {
        if (Math.abs(expected - actual) > eps)
        {
            throw new AssertionError(msg + ": expected=" + expected + " actual=" + actual);
        }
    }
}
