package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.camera.clips.screen.ColorCurveData;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;

/**
 * Keyframe factory for {@link ColorCurveData}.
 */
public class ColorCurveKeyframeFactory implements IKeyframeFactory<ColorCurveData>
{
    public static final ColorCurveKeyframeFactory INSTANCE = new ColorCurveKeyframeFactory();
    private static final int SAMPLE_KNOTS = 9;

    private final ColorCurveData i = new ColorCurveData();


    @Override
    public ColorCurveData fromData(BaseType data)
    {
        ColorCurveData value = new ColorCurveData();

        value.fromData(data);

        return value;
    }


    @Override
    public BaseType toData(ColorCurveData value)
    {
        return value == null ? new MapType() : value.toData();
    }


    @Override
    public ColorCurveData createEmpty()
    {
        return new ColorCurveData();
    }


    @Override
    public ColorCurveData copy(ColorCurveData value)
    {
        return value == null ? null : value.copy();
    }


    @Override
    public ColorCurveData interpolate(Keyframe<ColorCurveData> preA, Keyframe<ColorCurveData> a, Keyframe<ColorCurveData> b, Keyframe<ColorCurveData> postB, IInterp interpolation, float x)
    {
        return this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);
    }


    @Override
    public ColorCurveData interpolate(ColorCurveData preA, ColorCurveData a, ColorCurveData b, ColorCurveData postB, IInterp interpolation, float x)
    {
        ColorCurveData preAVal = this.valueOrDefault(preA);
        ColorCurveData aVal = this.valueOrDefault(a);
        ColorCurveData bVal = this.valueOrDefault(b);
        ColorCurveData postBVal = this.valueOrDefault(postB);

        for (int c = 0; c < ColorCurveData.CHANNEL_COUNT; c++)
        {
            this.interpolateChannel(c, preAVal, aVal, bVal, postBVal, interpolation, x);
        }

        return this.i;
    }


    @Override
    public double getY(ColorCurveData value)
    {
        return value == null ? 0.5D : value.evaluate(ColorCurveData.LUMA, 0.5F);
    }


    private ColorCurveData valueOrDefault(ColorCurveData value)
    {
        return value == null ? new ColorCurveData() : value;
    }


    private void interpolateChannel(int channel, ColorCurveData preA, ColorCurveData a, ColorCurveData b, ColorCurveData postB, IInterp interpolation, float x)
    {
        List<ColorCurveData.Point> ptsA = a.getPoints(channel);
        List<ColorCurveData.Point> ptsB = b.getPoints(channel);

        if (ptsA.size() == ptsB.size())
        {
            List<ColorCurveData.Point> ptsPreA = preA.getPoints(channel).size() == ptsA.size() ? preA.getPoints(channel) : ptsA;
            List<ColorCurveData.Point> ptsPostB = postB.getPoints(channel).size() == ptsB.size() ? postB.getPoints(channel) : ptsB;
            List<ColorCurveData.Point> out = new ArrayList<>(ptsA.size());

            for (int k = 0; k < ptsA.size(); k++)
            {
                ColorCurveData.Point pPreA = ptsPreA.get(k);
                ColorCurveData.Point pA = ptsA.get(k);
                ColorCurveData.Point pB = ptsB.get(k);
                ColorCurveData.Point pPostB = ptsPostB.get(k);

                float px = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(pPreA.x, pA.x, pB.x, pPostB.x, x)), 0F, 1F);
                float py = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(pPreA.y, pA.y, pB.y, pPostB.y, x)), 0F, 1F);

                out.add(new ColorCurveData.Point(px, py));
            }

            this.i.setPoints(channel, out);

            return;
        }

        List<ColorCurveData.Point> sampled = new ArrayList<>(SAMPLE_KNOTS);

        for (int k = 0; k < SAMPLE_KNOTS; k++)
        {
            float u = k / (float) (SAMPLE_KNOTS - 1);
            float yPreA = preA.evaluate(channel, u);
            float yA = a.evaluate(channel, u);
            float yB = b.evaluate(channel, u);
            float yPostB = postB.evaluate(channel, u);
            float py = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(yPreA, yA, yB, yPostB, x)), 0F, 1F);

            sampled.add(new ColorCurveData.Point(u, py));
        }

        this.i.setPoints(channel, sampled);
    }
}
