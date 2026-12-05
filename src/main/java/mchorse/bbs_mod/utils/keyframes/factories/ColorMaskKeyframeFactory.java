package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

/**
 * Keyframe factory for {@link ColorMaskData}, smoothly interpolating multi-mask transforms
 * and Bezier pen nodes across keyframes.
 */
public class ColorMaskKeyframeFactory implements IKeyframeFactory<ColorMaskData>
{
    public static final ColorMaskKeyframeFactory INSTANCE = new ColorMaskKeyframeFactory();

    private final ColorMaskData i = new ColorMaskData();


    @Override
    public ColorMaskData fromData(BaseType data)
    {
        ColorMaskData value = new ColorMaskData();

        value.fromData(data);

        return value;
    }


    @Override
    public BaseType toData(ColorMaskData value)
    {
        return value == null ? new ListType() : value.toData();
    }


    @Override
    public ColorMaskData createEmpty()
    {
        return new ColorMaskData();
    }


    @Override
    public ColorMaskData copy(ColorMaskData value)
    {
        return value == null ? null : value.copy();
    }


    @Override
    public ColorMaskData interpolate(Keyframe<ColorMaskData> preA, Keyframe<ColorMaskData> a, Keyframe<ColorMaskData> b, Keyframe<ColorMaskData> postB, IInterp interpolation, float x)
    {
        return this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);
    }


    @Override
    public ColorMaskData interpolate(ColorMaskData preA, ColorMaskData a, ColorMaskData b, ColorMaskData postB, IInterp interpolation, float x)
    {
        ColorMaskData preAVal = preA == null ? new ColorMaskData() : preA;
        ColorMaskData aVal = a == null ? new ColorMaskData() : a;
        ColorMaskData bVal = b == null ? new ColorMaskData() : b;
        ColorMaskData postBVal = postB == null ? new ColorMaskData() : postB;

        List<ColorMaskData.MaskEntry> listA = aVal.getMasks();
        List<ColorMaskData.MaskEntry> listB = bVal.getMasks();
        int common = Math.min(listA.size(), listB.size());

        this.i.getMasks().clear();

        for (int idx = 0; idx < common; idx++)
        {
            ColorMaskData.MaskEntry mA = listA.get(idx);
            ColorMaskData.MaskEntry mB = listB.get(idx);
            ColorMaskData.MaskEntry mPreA = idx < preAVal.getMasks().size() ? preAVal.getMasks().get(idx) : mA;
            ColorMaskData.MaskEntry mPostB = idx < postBVal.getMasks().size() ? postBVal.getMasks().get(idx) : mB;

            this.i.getMasks().add(this.interpolateEntry(mPreA, mA, mB, mPostB, interpolation, x));
        }

        if (listA.size() > common && x < 0.5F)
        {
            for (int idx = common; idx < listA.size(); idx++)
            {
                this.i.getMasks().add(listA.get(idx).copy());
            }
        }
        else if (listB.size() > common && x >= 0.5F)
        {
            for (int idx = common; idx < listB.size(); idx++)
            {
                this.i.getMasks().add(listB.get(idx).copy());
            }
        }

        return this.i;
    }


    @Override
    public double getY(ColorMaskData value)
    {
        return value == null ? 0D : value.getMasks().size();
    }


    private ColorMaskData.MaskEntry interpolateEntry(ColorMaskData.MaskEntry preA, ColorMaskData.MaskEntry a, ColorMaskData.MaskEntry b, ColorMaskData.MaskEntry postB, IInterp interp, float x)
    {
        ColorMaskData.MaskEntry out = (x < 0.5F ? a : b).copy();

        out.centerX = lerp(preA.centerX, a.centerX, b.centerX, postB.centerX, interp, x);
        out.centerY = lerp(preA.centerY, a.centerY, b.centerY, postB.centerY, interp, x);
        out.sizeX = Math.max(0F, lerp(preA.sizeX, a.sizeX, b.sizeX, postB.sizeX, interp, x));
        out.sizeY = Math.max(0F, lerp(preA.sizeY, a.sizeY, b.sizeY, postB.sizeY, interp, x));
        out.rotation = lerp(preA.rotation, a.rotation, b.rotation, postB.rotation, interp, x);
        out.feather = Math.max(0F, lerp(preA.feather, a.feather, b.feather, postB.feather, interp, x));
        out.opacity = MathUtils.clamp(lerp(preA.opacity, a.opacity, b.opacity, postB.opacity, interp, x), 0F, 1F);

        if (a.nodes.size() == b.nodes.size() && !a.nodes.isEmpty())
        {
            List<ColorMaskData.BezierNode> preNodes = preA.nodes.size() == a.nodes.size() ? preA.nodes : a.nodes;
            List<ColorMaskData.BezierNode> postNodes = postB.nodes.size() == b.nodes.size() ? postB.nodes : b.nodes;

            out.nodes.clear();

            for (int k = 0; k < a.nodes.size(); k++)
            {
                ColorMaskData.BezierNode nPre = preNodes.get(k);
                ColorMaskData.BezierNode nA = a.nodes.get(k);
                ColorMaskData.BezierNode nB = b.nodes.get(k);
                ColorMaskData.BezierNode nPost = postNodes.get(k);

                out.nodes.add(new ColorMaskData.BezierNode(
                    lerp(nPre.x, nA.x, nB.x, nPost.x, interp, x),
                    lerp(nPre.y, nA.y, nB.y, nPost.y, interp, x),
                    lerp(nPre.inX, nA.inX, nB.inX, nPost.inX, interp, x),
                    lerp(nPre.inY, nA.inY, nB.inY, nPost.inY, interp, x),
                    lerp(nPre.outX, nA.outX, nB.outX, nPost.outX, interp, x),
                    lerp(nPre.outY, nA.outY, nB.outY, nPost.outY, interp, x),
                    x < 0.5F ? nA.smooth : nB.smooth,
                    MathUtils.clamp(lerp(nPre.smoothness, nA.smoothness, nB.smoothness, nPost.smoothness, interp, x), 0F, 2F)
                ));
            }
        }

        return out;
    }


    private static float lerp(float preA, float a, float b, float postB, IInterp interp, float x)
    {
        return (float) interp.interpolate(IInterp.context.set(preA, a, b, postB, x));
    }
}
