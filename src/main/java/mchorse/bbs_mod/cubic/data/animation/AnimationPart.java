package mchorse.bbs_mod.cubic.data.animation;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.TreeSet;

public class AnimationPart implements IMapSerializable
{
    public final KeyframeChannel<MolangExpression> x = new KeyframeChannel<>("x", null);
    public final KeyframeChannel<MolangExpression> y = new KeyframeChannel<>("y", null);
    public final KeyframeChannel<MolangExpression> z = new KeyframeChannel<>("z", null);

    public final KeyframeChannel<MolangExpression> sx = new KeyframeChannel<>("sx", null);
    public final KeyframeChannel<MolangExpression> sy = new KeyframeChannel<>("sy", null);
    public final KeyframeChannel<MolangExpression> sz = new KeyframeChannel<>("sz", null);

    public final KeyframeChannel<MolangExpression> rx = new KeyframeChannel<>("rx", null);
    public final KeyframeChannel<MolangExpression> ry = new KeyframeChannel<>("ry", null);
    public final KeyframeChannel<MolangExpression> rz = new KeyframeChannel<>("rz", null);

    public final List<KeyframeChannel<MolangExpression>> channels = List.of(this.x, this.y, this.z, this.sx, this.sy, this.sz, this.rx, this.ry, this.rz);

    private MolangParser parser;

    public AnimationPart(MolangParser parser)
    {
        this.parser = parser;
    }

    @Override
    public void fromData(MapType data)
    {
        if (data.has("translate")) parseChannel(this.x, this.y, this.z, data.get("translate"), MolangParser.ZERO);
        if (data.has("scale")) parseChannel(this.sx, this.sy, this.sz, data.get("scale"), MolangParser.ONE);
        if (data.has("rotate")) parseChannel(this.rx, this.ry, this.rz, data.get("rotate"), MolangParser.ZERO);
    }

    private void parseChannel(KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z, BaseType data, MolangExpression defaultValue)
    {
        if (BaseType.isList(data))
        {
            for (BaseType keyframe : (ListType) data)
            {
                this.parseAnimationVector(x, y, z, keyframe, defaultValue);
            }
        }

        x.sort();
        y.sort();
        z.sort();
    }

    private void parseAnimationVector(KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z, BaseType data, MolangExpression defaultValue)
    {
        ListType values = (ListType) data;

        if (values.size() >= 5)
        {
            double time = values.getDouble(0) * 20F;
            IInterp interp = AnimationInterpolation.byName(values.getString(1));

            int xIndex = x.insert((float) time, this.parseValue(this.parser, values.get(2), defaultValue));
            int yIndex = y.insert((float) time, this.parseValue(this.parser, values.get(3), defaultValue));
            int zIndex = z.insert((float) time, this.parseValue(this.parser, values.get(4), defaultValue));

            x.get(xIndex).getInterpolation().setInterp(interp);
            y.get(yIndex).getInterpolation().setInterp(interp);
            z.get(zIndex).getInterpolation().setInterp(interp);
        }
    }

    private MolangExpression parseValue(MolangParser parser, BaseType element, MolangExpression defaultValue)
    {
        if (element.isNumeric())
        {
            return new MolangValue(parser, new Constant(element.asNumeric().doubleValue()));
        }

        try
        {
            return parser.parseExpression(((StringType) element).value);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return defaultValue;
    }

    @Override
    public void toData(MapType data)
    {
        ListType translate = this.serializeChannel(this.x, this.y, this.z, MolangParser.ZERO);
        ListType scale = this.serializeChannel(this.sx, this.sy, this.sz, MolangParser.ONE);
        ListType rotate = this.serializeChannel(this.rx, this.ry, this.rz, MolangParser.ZERO);

        if (!translate.isEmpty())
        {
            data.put("translate", translate);
        }

        if (!scale.isEmpty())
        {
            data.put("scale", scale);
        }

        if (!rotate.isEmpty())
        {
            data.put("rotate", rotate);
        }
    }

    private ListType serializeChannel(
        KeyframeChannel<MolangExpression> x,
        KeyframeChannel<MolangExpression> y,
        KeyframeChannel<MolangExpression> z,
        MolangExpression defaultValue
    )
    {
        ListType list = new ListType();
        TreeSet<Float> ticks = new TreeSet<>();

        for (Keyframe<MolangExpression> kf : x.getKeyframes())
        {
            ticks.add(kf.getTick());
        }

        for (Keyframe<MolangExpression> kf : y.getKeyframes())
        {
            ticks.add(kf.getTick());
        }

        for (Keyframe<MolangExpression> kf : z.getKeyframes())
        {
            ticks.add(kf.getTick());
        }

        for (float tick : ticks)
        {
            Keyframe<MolangExpression> kx = this.findKeyframeAt(x, tick);
            Keyframe<MolangExpression> ky = this.findKeyframeAt(y, tick);
            Keyframe<MolangExpression> kz = this.findKeyframeAt(z, tick);
            Keyframe<MolangExpression> primary = kx != null ? kx : (ky != null ? ky : kz);
            IInterp interp = primary != null ? primary.getInterpolation().getInterp() : null;
            String interpName = interp != null ? AnimationInterpolation.toName(interp) : null;

            ListType tuple = new ListType();
            tuple.addDouble(tick / 20D);
            tuple.addString(interpName == null || interpName.isEmpty() ? "linear" : interpName);
            tuple.add(this.serializeExpression(kx != null ? kx.getValue() : defaultValue));
            tuple.add(this.serializeExpression(ky != null ? ky.getValue() : defaultValue));
            tuple.add(this.serializeExpression(kz != null ? kz.getValue() : defaultValue));

            list.add(tuple);
        }

        return list;
    }

    private Keyframe<MolangExpression> findKeyframeAt(KeyframeChannel<MolangExpression> channel, float tick)
    {
        for (Keyframe<MolangExpression> kf : channel.getKeyframes())
        {
            if (Math.abs(kf.getTick() - tick) < 0.0001F)
            {
                return kf;
            }
        }

        return null;
    }

    private BaseType serializeExpression(MolangExpression expr)
    {
        return expr == null ? new DoubleType(0D) : expr.toData();
    }
}
