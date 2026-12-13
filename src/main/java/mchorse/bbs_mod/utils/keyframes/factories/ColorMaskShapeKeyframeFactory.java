package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.camera.clips.screen.ColorMaskShapeData;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;

/**
 * Keyframe factory for {@link ColorMaskShapeData}.
 */
public class ColorMaskShapeKeyframeFactory implements IKeyframeFactory<ColorMaskShapeData>
{
    public static final ColorMaskShapeKeyframeFactory INSTANCE = new ColorMaskShapeKeyframeFactory();

    private final ColorMaskShapeData i = new ColorMaskShapeData();


    @Override
    public ColorMaskShapeData fromData(BaseType data)
    {
        ColorMaskShapeData value = new ColorMaskShapeData();

        value.fromData(data);

        return value;
    }


    @Override
    public BaseType toData(ColorMaskShapeData value)
    {
        return value == null ? new ListType() : value.toData();
    }


    @Override
    public ColorMaskShapeData createEmpty()
    {
        return new ColorMaskShapeData();
    }


    @Override
    public ColorMaskShapeData copy(ColorMaskShapeData value)
    {
        return value == null ? null : value.copy();
    }


    @Override
    public ColorMaskShapeData interpolate(Keyframe<ColorMaskShapeData> preA, Keyframe<ColorMaskShapeData> a, Keyframe<ColorMaskShapeData> b, Keyframe<ColorMaskShapeData> postB, IInterp interpolation, float x)
    {
        return this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);
    }


    @Override
    public ColorMaskShapeData interpolate(ColorMaskShapeData preA, ColorMaskShapeData a, ColorMaskShapeData b, ColorMaskShapeData postB, IInterp interpolation, float x)
    {
        ColorMaskShapeData preAVal = this.valueOrDefault(preA);
        ColorMaskShapeData aVal = this.valueOrDefault(a);
        ColorMaskShapeData bVal = this.valueOrDefault(b);
        ColorMaskShapeData postBVal = this.valueOrDefault(postB);

        List<ColorMaskShapeData.Point> ptsA = aVal.getPoints();
        List<ColorMaskShapeData.Point> ptsB = bVal.getPoints();
        int count = Math.max(ptsA.size(), ptsB.size());

        List<ColorMaskShapeData.Point> listA = ptsA.size() == count ? ptsA : aVal.resample(count);
        List<ColorMaskShapeData.Point> listB = ptsB.size() == count ? ptsB : bVal.resample(count);
        List<ColorMaskShapeData.Point> listPreA = preAVal.getPoints().size() == count ? preAVal.getPoints() : listA;
        List<ColorMaskShapeData.Point> listPostB = postBVal.getPoints().size() == count ? postBVal.getPoints() : listB;
        List<ColorMaskShapeData.Point> out = new ArrayList<>(count);

        for (int k = 0; k < count; k++)
        {
            ColorMaskShapeData.Point pPreA = listPreA.get(k);
            ColorMaskShapeData.Point pA = listA.get(k);
            ColorMaskShapeData.Point pB = listB.get(k);
            ColorMaskShapeData.Point pPostB = listPostB.get(k);

            float px = (float) interpolation.interpolate(IInterp.context.set(pPreA.x, pA.x, pB.x, pPostB.x, x));
            float py = (float) interpolation.interpolate(IInterp.context.set(pPreA.y, pA.y, pB.y, pPostB.y, x));

            out.add(new ColorMaskShapeData.Point(px, py));
        }

        this.i.setPoints(out);

        return this.i;
    }


    @Override
    public double getY(ColorMaskShapeData value)
    {
        return value == null ? 0D : value.getPoints().size();
    }


    private ColorMaskShapeData valueOrDefault(ColorMaskShapeData value)
    {
        return value == null ? new ColorMaskShapeData() : value;
    }
}
