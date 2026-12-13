package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Editable closed 2D control-point shape for Polygon and B-Spline color grade masks.
 * Control points are stored in normalized screen space around {@code (0.5, 0.5)}.
 */
public class ColorMaskShapeData
{
    public static final int MAX_GPU_VERTS = 64;
    public static final int MAX_CONTROL_POINTS = 32;
    public static final int MIN_CONTROL_POINTS = 3;
    private static final float COORD_MIN = -1F;
    private static final float COORD_MAX = 2F;

    private final List<Point> points = new ArrayList<>();


    public static ColorMaskShapeData createDefault()
    {
        ColorMaskShapeData data = new ColorMaskShapeData();

        data.reset();

        return data;
    }


    public ColorMaskShapeData()
    {
        this.reset();
    }


    public void reset()
    {
        this.points.clear();
        this.points.add(new Point(0.3F, 0.3F));
        this.points.add(new Point(0.7F, 0.3F));
        this.points.add(new Point(0.7F, 0.7F));
        this.points.add(new Point(0.3F, 0.7F));
    }


    public List<Point> getPoints()
    {
        return this.points;
    }


    public void setPoints(List<Point> source)
    {
        List<Point> copy = new ArrayList<>();

        if (source != null)
        {
            for (Point point : source)
            {
                if (point != null && copy.size() < MAX_CONTROL_POINTS)
                {
                    copy.add(new Point(
                        MathUtils.clamp(point.x, COORD_MIN, COORD_MAX),
                        MathUtils.clamp(point.y, COORD_MIN, COORD_MAX)
                    ));
                }
            }
        }

        if (copy.size() < MIN_CONTROL_POINTS)
        {
            this.reset();

            return;
        }

        this.points.clear();
        this.points.addAll(copy);
    }


    public boolean isDefault()
    {
        if (this.points.size() != 4)
        {
            return false;
        }

        float eps = 1.0e-4F;

        return Math.abs(this.points.get(0).x - 0.3F) <= eps && Math.abs(this.points.get(0).y - 0.3F) <= eps
            && Math.abs(this.points.get(1).x - 0.7F) <= eps && Math.abs(this.points.get(1).y - 0.3F) <= eps
            && Math.abs(this.points.get(2).x - 0.7F) <= eps && Math.abs(this.points.get(2).y - 0.7F) <= eps
            && Math.abs(this.points.get(3).x - 0.3F) <= eps && Math.abs(this.points.get(3).y - 0.7F) <= eps;
    }


    /**
     * Evaluates closed polygon or uniform cubic B-Spline contour vertices, applies mask
     * center/scale/rotation transform, and writes {@code (x, y)} pairs into {@code outXY}.
     *
     * @return number of vertices written (at most {@link #MAX_GPU_VERTS})
     */
    public int evaluateVertices(boolean bspline, float centerX, float centerY, float scaleX, float scaleY, float rotationDeg, float[] outXY)
    {
        int n = this.points.size();

        if (n < MIN_CONTROL_POINTS || outXY == null || outXY.length < MIN_CONTROL_POINTS * 2)
        {
            return 0;
        }

        float rad = MathUtils.toRad(rotationDeg);
        float cosA = (float) Math.cos(rad);
        float sinA = (float) Math.sin(rad);
        float sx = scaleX * 2F;
        float sy = scaleY * 2F;
        int maxVerts = Math.min(MAX_GPU_VERTS, outXY.length / 2);

        if (!bspline)
        {
            int count = Math.min(n, maxVerts);

            for (int i = 0; i < count; i++)
            {
                Point p = this.points.get(i);

                this.writeTransformed(p.x, p.y, centerX, centerY, sx, sy, cosA, sinA, outXY, i);
            }

            return count;
        }

        int stepsPerSegment = Math.max(1, maxVerts / n);
        int count = 0;

        for (int i = 0; i < n && count < maxVerts; i++)
        {
            Point p0 = this.points.get((i - 1 + n) % n);
            Point p1 = this.points.get(i);
            Point p2 = this.points.get((i + 1) % n);
            Point p3 = this.points.get((i + 2) % n);

            for (int s = 0; s < stepsPerSegment && count < maxVerts; s++)
            {
                float u = s / (float) stepsPerSegment;
                float u2 = u * u;
                float u3 = u2 * u;
                float inv = 1F - u;
                float b0 = (inv * inv * inv) / 6F;
                float b1 = (3F * u3 - 6F * u2 + 4F) / 6F;
                float b2 = (-3F * u3 + 3F * u2 + 3F * u + 1F) / 6F;
                float b3 = u3 / 6F;
                float x = b0 * p0.x + b1 * p1.x + b2 * p2.x + b3 * p3.x;
                float y = b0 * p0.y + b1 * p1.y + b2 * p2.y + b3 * p3.y;

                this.writeTransformed(x, y, centerX, centerY, sx, sy, cosA, sinA, outXY, count);
                count++;
            }
        }

        return count;
    }


    private void writeTransformed(float px, float py, float centerX, float centerY, float sx, float sy, float cosA, float sinA, float[] outXY, int index)
    {
        float lx = (px - 0.5F) * sx;
        float ly = (py - 0.5F) * sy;
        float rx = lx * cosA - ly * sinA;
        float ry = lx * sinA + ly * cosA;

        outXY[index * 2] = centerX + rx;
        outXY[index * 2 + 1] = centerY + ry;
    }


    /**
     * Resamples this closed polygon to {@code count} evenly spaced perimeter vertices.
     */
    public List<Point> resample(int count)
    {
        int target = MathUtils.clamp(count, MIN_CONTROL_POINTS, MAX_CONTROL_POINTS);
        int n = this.points.size();
        List<Point> out = new ArrayList<>(target);

        if (n < MIN_CONTROL_POINTS)
        {
            return out;
        }

        float[] cumLen = new float[n + 1];
        float total = 0F;

        for (int i = 0; i < n; i++)
        {
            Point a = this.points.get(i);
            Point b = this.points.get((i + 1) % n);

            total += (float) Math.hypot(b.x - a.x, b.y - a.y);
            cumLen[i + 1] = total;
        }

        if (total < 1.0e-5F)
        {
            Point first = this.points.get(0);

            for (int i = 0; i < target; i++)
            {
                out.add(first.copy());
            }

            return out;
        }

        int seg = 0;

        for (int i = 0; i < target; i++)
        {
            float dist = (i / (float) target) * total;

            while (seg < n - 1 && cumLen[seg + 1] < dist)
            {
                seg++;
            }

            float segLen = cumLen[seg + 1] - cumLen[seg];
            float t = segLen > 1.0e-6F ? (dist - cumLen[seg]) / segLen : 0F;
            Point a = this.points.get(seg);
            Point b = this.points.get((seg + 1) % n);

            out.add(new Point(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t));
        }

        return out;
    }


    public ColorMaskShapeData copy()
    {
        ColorMaskShapeData copy = new ColorMaskShapeData();

        copy.setPoints(this.points);

        return copy;
    }


    public BaseType toData()
    {
        ListType list = new ListType();

        for (Point point : this.points)
        {
            MapType entry = new MapType();

            entry.putFloat("x", point.x);
            entry.putFloat("y", point.y);
            list.add(entry);
        }

        return list;
    }


    public void fromData(BaseType data)
    {
        if (data == null || !data.isList())
        {
            this.reset();

            return;
        }

        ListType list = (ListType) data;
        List<Point> loaded = new ArrayList<>(list.size());

        for (int i = 0; i < list.size() && loaded.size() < MAX_CONTROL_POINTS; i++)
        {
            BaseType item = list.get(i);

            if (item != null && item.isMap())
            {
                MapType map = (MapType) item;

                loaded.add(new Point(map.getFloat("x"), map.getFloat("y")));
            }
        }

        this.setPoints(loaded);
    }


    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof ColorMaskShapeData other))
        {
            return false;
        }

        return this.points.equals(other.points);
    }


    @Override
    public int hashCode()
    {
        return Objects.hash(this.points);
    }


    public static class Point
    {
        public float x;
        public float y;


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

            return Float.compare(this.x, other.x) == 0 && Float.compare(this.y, other.y) == 0;
        }


        @Override
        public int hashCode()
        {
            return Objects.hash(this.x, this.y);
        }
    }
}
