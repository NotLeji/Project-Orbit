package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Editable spline curve set for Luma and R/G/B color grading channels.
 * Each channel stores sorted normalized control points in {@code [0, 1]^2}
 * and evaluates via monotone cubic Hermite interpolation (Fritsch-Carlson).
 */
public class ColorCurveData
{
    public static final int LUMA = 0;
    public static final int RED = 1;
    public static final int GREEN = 2;
    public static final int BLUE = 3;
    public static final int CHANNEL_COUNT = 4;

    private static final String[] CHANNEL_KEYS = {"luma", "r", "g", "b"};
    private static final float EPS = 1.0e-4F;

    @SuppressWarnings("unchecked")
    private final List<Point>[] channels = new List[CHANNEL_COUNT];


    public ColorCurveData()
    {
        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            this.channels[i] = new ArrayList<>();
            this.resetChannel(i);
        }
    }


    public List<Point> getPoints(int channel)
    {
        return this.channels[clampChannel(channel)];
    }


    public void setPoints(int channel, List<Point> points)
    {
        int ch = clampChannel(channel);
        List<Point> copy = new ArrayList<>();

        if (points != null)
        {
            for (Point point : points)
            {
                if (point != null)
                {
                    copy.add(new Point(MathUtils.clamp(point.x, 0F, 1F), MathUtils.clamp(point.y, 0F, 1F)));
                }
            }
        }

        if (copy.size() < 2)
        {
            this.resetChannel(ch);

            return;
        }

        copy.sort((a, b) -> Float.compare(a.x, b.x));
        copy.get(0).x = 0F;
        copy.get(copy.size() - 1).x = 1F;

        this.channels[ch].clear();
        this.channels[ch].addAll(copy);
    }


    public void resetChannel(int channel)
    {
        int ch = clampChannel(channel);
        List<Point> pts = this.channels[ch];

        pts.clear();
        pts.add(new Point(0F, 0F));
        pts.add(new Point(1F, 1F));
    }


    public void reset()
    {
        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            this.resetChannel(i);
        }
    }


    public boolean isChannelIdentity(int channel)
    {
        List<Point> pts = this.channels[clampChannel(channel)];

        if (pts.size() != 2)
        {
            return false;
        }

        Point first = pts.get(0);
        Point second = pts.get(1);

        return Math.abs(first.x) <= EPS
            && Math.abs(first.y) <= EPS
            && Math.abs(second.x - 1F) <= EPS
            && Math.abs(second.y - 1F) <= EPS;
    }


    public boolean isIdentity()
    {
        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            if (!this.isChannelIdentity(i))
            {
                return false;
            }
        }

        return true;
    }


    public float evaluate(int channel, float x)
    {
        float u = MathUtils.clamp(x, 0F, 1F);
        int ch = clampChannel(channel);

        if (this.isChannelIdentity(ch))
        {
            return u;
        }

        List<Point> pts = this.channels[ch];
        int n = pts.size();

        if (n == 2)
        {
            Point p0 = pts.get(0);
            Point p1 = pts.get(1);
            float dx = p1.x - p0.x;
            float t = dx <= 1.0e-5F ? 0F : (u - p0.x) / dx;

            return MathUtils.clamp(Lerps.lerp(p0.y, p1.y, t), 0F, 1F);
        }

        if (u <= pts.get(0).x)
        {
            return MathUtils.clamp(pts.get(0).y, 0F, 1F);
        }

        if (u >= pts.get(n - 1).x)
        {
            return MathUtils.clamp(pts.get(n - 1).y, 0F, 1F);
        }

        float[] tangents = computeTangents(pts, n);
        int seg = 0;

        for (int i = 0; i < n - 1; i++)
        {
            if (u <= pts.get(i + 1).x)
            {
                seg = i;

                break;
            }
        }

        Point a = pts.get(seg);
        Point b = pts.get(seg + 1);
        float h = b.x - a.x;

        if (h <= 1.0e-5F)
        {
            return MathUtils.clamp(a.y, 0F, 1F);
        }

        float t = (u - a.x) / h;
        float t2 = t * t;
        float t3 = t2 * t;
        float h00 = 2F * t3 - 3F * t2 + 1F;
        float h10 = t3 - 2F * t2 + t;
        float h01 = -2F * t3 + 3F * t2;
        float h11 = t3 - t2;
        float y = h00 * a.y + h10 * h * tangents[seg] + h01 * b.y + h11 * h * tangents[seg + 1];

        return MathUtils.clamp(y, 0F, 1F);
    }


    public void fillLut(float[] out256x4, float factor)
    {
        for (int i = 0; i < 256; i++)
        {
            float u = i / 255F;
            int base = i * 4;

            out256x4[base] = MathUtils.clamp(Lerps.lerp(u, this.evaluate(RED, u), factor), 0F, 1F);
            out256x4[base + 1] = MathUtils.clamp(Lerps.lerp(u, this.evaluate(GREEN, u), factor), 0F, 1F);
            out256x4[base + 2] = MathUtils.clamp(Lerps.lerp(u, this.evaluate(BLUE, u), factor), 0F, 1F);
            out256x4[base + 3] = MathUtils.clamp(Lerps.lerp(u, this.evaluate(LUMA, u), factor), 0F, 1F);
        }
    }


    public ColorCurveData copy()
    {
        ColorCurveData copy = new ColorCurveData();

        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            copy.setPoints(i, this.channels[i]);
        }

        return copy;
    }


    public void fromData(BaseType data)
    {
        this.reset();

        if (!(data instanceof MapType map))
        {
            return;
        }

        for (int c = 0; c < CHANNEL_COUNT; c++)
        {
            String key = CHANNEL_KEYS[c];

            if (!map.has(key) || !(map.get(key) instanceof ListType list))
            {
                continue;
            }

            List<Point> loaded = new ArrayList<>();

            for (BaseType entry : list)
            {
                if (entry instanceof MapType pointMap && pointMap.has("x") && pointMap.has("y"))
                {
                    loaded.add(new Point(pointMap.getFloat("x"), pointMap.getFloat("y")));
                }
            }

            this.setPoints(c, loaded);
        }
    }


    public BaseType toData()
    {
        MapType map = new MapType();

        for (int c = 0; c < CHANNEL_COUNT; c++)
        {
            ListType list = new ListType();

            for (Point point : this.channels[c])
            {
                MapType pointMap = new MapType();

                pointMap.putFloat("x", point.x);
                pointMap.putFloat("y", point.y);
                list.add(pointMap);
            }

            map.put(CHANNEL_KEYS[c], list);
        }

        return map;
    }


    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof ColorCurveData other))
        {
            return false;
        }

        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            if (!this.channels[i].equals(other.channels[i]))
            {
                return false;
            }
        }

        return true;
    }


    @Override
    public int hashCode()
    {
        int hash = 1;

        for (int i = 0; i < CHANNEL_COUNT; i++)
        {
            hash = 31 * hash + this.channels[i].hashCode();
        }

        return hash;
    }


    private static int clampChannel(int channel)
    {
        return MathUtils.clamp(channel, 0, CHANNEL_COUNT - 1);
    }


    private static float[] computeTangents(List<Point> pts, int n)
    {
        float[] h = new float[n - 1];
        float[] d = new float[n - 1];
        float[] m = new float[n];

        for (int i = 0; i < n - 1; i++)
        {
            h[i] = pts.get(i + 1).x - pts.get(i).x;
            d[i] = h[i] <= 1.0e-5F ? 0F : (pts.get(i + 1).y - pts.get(i).y) / h[i];
        }

        m[0] = d[0];
        m[n - 1] = d[n - 2];

        for (int i = 1; i < n - 1; i++)
        {
            if (d[i - 1] * d[i] <= 0F)
            {
                m[i] = 0F;
            }
            else if (h[i - 1] <= 1.0e-5F || h[i] <= 1.0e-5F)
            {
                m[i] = 0.5F * (d[i - 1] + d[i]);
            }
            else
            {
                float w1 = 2F * h[i] + h[i - 1];
                float w2 = h[i] + 2F * h[i - 1];

                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i]);
            }
        }

        for (int i = 0; i < n - 1; i++)
        {
            if (Math.abs(d[i]) <= 1.0e-6F)
            {
                m[i] = 0F;
                m[i + 1] = 0F;

                continue;
            }

            float alpha = m[i] / d[i];
            float beta = m[i + 1] / d[i];
            float sumSq = alpha * alpha + beta * beta;

            if (sumSq > 9F)
            {
                float tau = 3F / (float) Math.sqrt(sumSq);

                m[i] = tau * alpha * d[i];
                m[i + 1] = tau * beta * d[i];
            }
        }

        return m;
    }


    /**
     * Normalized 2D curve control point in {@code [0, 1]^2}.
     */
    public static class Point
    {
        public float x;
        public float y;


        public Point()
        {
        }


        public Point(float x, float y)
        {
            this.x = x;
            this.y = y;
        }


        public Point copy()
        {
            return new Point(this.x, this.y);
        }


        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof Point other))
            {
                return false;
            }

            return Math.abs(this.x - other.x) <= EPS && Math.abs(this.y - other.y) <= EPS;
        }


        @Override
        public int hashCode()
        {
            return Objects.hash(Math.round(this.x * 10000F), Math.round(this.y * 10000F));
        }
    }
}
