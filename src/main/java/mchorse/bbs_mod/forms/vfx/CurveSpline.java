package mchorse.bbs_mod.forms.vfx;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Catmull-Rom spline sampling for {@link mchorse.bbs_mod.forms.forms.CurveForm}.
 * The spline passes through every control point; each segment is subdivided into
 * {@code resolution} steps.
 */
public final class CurveSpline
{
    /**
     * Builds the densified polyline (positions + widths) through the control points.
     */
    public static List<Sample> build(List<Vector3f> positions, float[] widths, int resolution, boolean closed)
    {
        List<Sample> out = new ArrayList<>();
        int n = positions.size();

        if (n < 2)
        {
            if (n == 1)
            {
                out.add(new Sample(new Vector3f(positions.get(0)), widths[0]));
            }

            return out;
        }

        int res = Math.max(1, resolution);
        int segments = closed ? n : n - 1;

        for (int s = 0; s < segments; s++)
        {
            int i0 = wrap(s - 1, n, closed);
            int i1 = wrap(s, n, closed);
            int i2 = wrap(s + 1, n, closed);
            int i3 = wrap(s + 2, n, closed);

            Vector3f p0 = positions.get(i0);
            Vector3f p1 = positions.get(i1);
            Vector3f p2 = positions.get(i2);
            Vector3f p3 = positions.get(i3);
            float w1 = widths[i1];
            float w2 = widths[i2];

            for (int i = 0; i < res; i++)
            {
                float t = i / (float) res;

                out.add(new Sample(catmullRom(p0, p1, p2, p3, t), w1 + (w2 - w1) * t));
            }
        }

        int last = closed ? 0 : n - 1;

        out.add(new Sample(new Vector3f(positions.get(last)), widths[last]));

        return out;
    }


    /**
     * Analytic curve position at span {@code s} and local parameter {@code u} in [0,1].
     */
    public static Vector3f point(List<Vector3f> positions, int s, float u, boolean closed)
    {
        int n = positions.size();
        Vector3f p0 = positions.get(wrap(s - 1, n, closed));
        Vector3f p1 = positions.get(wrap(s, n, closed));
        Vector3f p2 = positions.get(wrap(s + 1, n, closed));
        Vector3f p3 = positions.get(wrap(s + 2, n, closed));

        return catmullRom(p0, p1, p2, p3, u);
    }


    /**
     * Analytic (un-normalised) curve tangent — the Catmull-Rom derivative — at span {@code s} and {@code u}.
     */
    public static Vector3f tangent(List<Vector3f> positions, int s, float u, boolean closed)
    {
        int n = positions.size();
        Vector3f p0 = positions.get(wrap(s - 1, n, closed));
        Vector3f p1 = positions.get(wrap(s, n, closed));
        Vector3f p2 = positions.get(wrap(s + 1, n, closed));
        Vector3f p3 = positions.get(wrap(s + 2, n, closed));

        return catmullRomTangent(p0, p1, p2, p3, u);
    }


    private static int wrap(int i, int n, boolean closed)
    {
        if (closed)
        {
            return ((i % n) + n) % n;
        }

        return Math.max(0, Math.min(n - 1, i));
    }


    /**
     * Cuts a sample polyline to [ts, te] (0..1), interpolating new samples at the boundaries.
     */
    public static List<Sample> trim(List<Sample> full, float ts, float te)
    {
        ts = Math.max(0F, Math.min(1F, ts));
        te = Math.max(ts, Math.min(1F, te));

        int total = full.size() - 1;

        if (total < 1 || (ts <= 0F && te >= 1F))
        {
            return full;
        }

        float startF = ts * total;
        float endF = te * total;

        List<Sample> out = new ArrayList<>();

        out.add(sampleAt(full, startF));

        for (int i = (int) Math.ceil(startF); i <= (int) Math.floor(endF); i++)
        {
            if (i > startF && i < endF)
            {
                out.add(full.get(i));
            }
        }

        out.add(sampleAt(full, endF));

        return out;
    }


    private static Sample sampleAt(List<Sample> full, float f)
    {
        int i = Math.max(0, Math.min(full.size() - 2, (int) Math.floor(f)));
        float t = f - i;
        Sample a = full.get(i);
        Sample b = full.get(i + 1);

        return new Sample(new Vector3f(a.pos).lerp(b.pos, t), a.width + (b.width - a.width) * t);
    }


    public static Vector3f catmullRom(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float t)
    {
        float t2 = t * t;
        float t3 = t2 * t;

        return new Vector3f(
            0.5F * ((2F * p1.x) + (-p0.x + p2.x) * t + (2F * p0.x - 5F * p1.x + 4F * p2.x - p3.x) * t2 + (-p0.x + 3F * p1.x - 3F * p2.x + p3.x) * t3),
            0.5F * ((2F * p1.y) + (-p0.y + p2.y) * t + (2F * p0.y - 5F * p1.y + 4F * p2.y - p3.y) * t2 + (-p0.y + 3F * p1.y - 3F * p2.y + p3.y) * t3),
            0.5F * ((2F * p1.z) + (-p0.z + p2.z) * t + (2F * p0.z - 5F * p1.z + 4F * p2.z - p3.z) * t2 + (-p0.z + 3F * p1.z - 3F * p2.z + p3.z) * t3)
        );
    }


    /**
     * Derivative of {@link #catmullRom} with respect to {@code t} (the un-normalised tangent).
     */
    public static Vector3f catmullRomTangent(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float t)
    {
        float t2 = t * t;

        return new Vector3f(
            0.5F * ((-p0.x + p2.x) + 2F * (2F * p0.x - 5F * p1.x + 4F * p2.x - p3.x) * t + 3F * (-p0.x + 3F * p1.x - 3F * p2.x + p3.x) * t2),
            0.5F * ((-p0.y + p2.y) + 2F * (2F * p0.y - 5F * p1.y + 4F * p2.y - p3.y) * t + 3F * (-p0.y + 3F * p1.y - 3F * p2.y + p3.y) * t2),
            0.5F * ((-p0.z + p2.z) + 2F * (2F * p0.z - 5F * p1.z + 4F * p2.z - p3.z) * t + 3F * (-p0.z + 3F * p1.z - 3F * p2.z + p3.z) * t2)
        );
    }


    private CurveSpline()
    {}


    /**
     * Samples form-local position and normalised tangent at fraction {@code f} in [0,1] of total arc length.
     */
    public static void arcPoint(List<Vector3f> cp, int resolution, boolean closed, float f, Vector3f outPos, Vector3f outTangent)
    {
        int n = cp.size();

        if (n == 0)
        {
            outPos.set(0F, 0F, 0F);
            outTangent.set(0F, 0F, 1F);

            return;
        }

        if (n == 1)
        {
            outPos.set(cp.get(0));
            outTangent.set(0F, 0F, 1F);

            return;
        }

        int segments = closed ? n : n - 1;
        int sub = Math.max(8, resolution);
        int count = segments * sub + 1;
        Vector3f[] pts = new Vector3f[count];
        float[] g = new float[count];
        float[] cum = new float[count];
        int k = 0;

        for (int seg = 0; seg < segments; seg++)
        {
            for (int i = 0; i < sub; i++)
            {
                float u = i / (float) sub;

                pts[k] = point(cp, seg, u, closed);
                g[k] = seg + u;
                k++;
            }
        }

        pts[k] = point(cp, segments - 1, 1F, closed);
        g[k] = segments;

        for (int i = 1; i < count; i++)
        {
            cum[i] = cum[i - 1] + pts[i].distance(pts[i - 1]);
        }

        float total = cum[count - 1];

        if (total < 1e-6F)
        {
            outPos.set(pts[0]);
            outTangent.set(0F, 0F, 1F);

            return;
        }

        float target = Math.max(0F, Math.min(1F, f)) * total;
        int i = 1;

        while (i < count - 1 && cum[i] < target)
        {
            i++;
        }

        float segLen = cum[i] - cum[i - 1];
        float t = segLen > 1e-6F ? (target - cum[i - 1]) / segLen : 0F;
        float gTarget = g[i - 1] + (g[i] - g[i - 1]) * t;
        int span = Math.min(segments - 1, (int) Math.floor(gTarget));
        float u = gTarget - span;

        outPos.set(point(cp, span, u, closed));

        Vector3f tangent = tangent(cp, span, u, closed);

        if (tangent.lengthSquared() < 1e-9F)
        {
            outTangent.set(0F, 0F, 1F);
        }
        else
        {
            outTangent.set(tangent.normalize());
        }
    }


    /**
     * One densified spline sample: form-local position plus the per-point width there.
     */
    public static final class Sample

    {
        public final Vector3f pos;
        public float width;


        public Sample(Vector3f pos, float width)
        {
            this.pos = pos;
            this.width = width;
        }
    }
}
