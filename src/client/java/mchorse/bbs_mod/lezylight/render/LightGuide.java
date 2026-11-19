package mchorse.bbs_mod.lezylight.render;

import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;

/**
 * Triangle-based gizmo wire and grab-handle geometry builders for MC 1.21.1 {@link BufferBuilder}.
 */
public final class LightGuide
{
    public static final int SEGMENTS = 48;
    public static final int CIRCLE_SEGMENTS = 32;
    public static final float[][] SPHERE_AXES =
    {
        {1F, 0F, 0F, 0F, 1F, 0F},
        {1F, 0F, 0F, 0F, 0F, 1F},
        {0F, 1F, 0F, 0F, 0F, 1F}
    };


    /**
     * Returns wire thickness scaled to {@code radius}.
     */
    public static float wireThickness(float radius)
    {
        return clamp(radius * 0.0035F, 0.003F, 0.013F);
    }


    /**
     * Returns grab-handle thickness scaled to {@code radius}.
     */
    public static float grabThickness(float radius)
    {
        return Math.max(clamp(radius * 0.0025F, 0.002F, 0.009F) * 6F, radius * 0.015F);
    }


    /**
     * Clamps {@code value} between {@code min} and {@code max}.
     */
    public static float clamp(float value, float min, float max)
    {
        return Math.max(min, Math.min(max, value));
    }


    /**
     * Emits a flat triangle ribbon ring centred at {@code (cx, cy, cz)} on the plane spanned by {@code a} and {@code b}.
     */
    public static void ring(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius, float thickness,
        float ax, float ay, float az, float bx, float by, float bz, float r, float g, float bl, float a)
    {
        if (radius <= 1.0E-4F)
        {
            return;
        }

        float half = thickness * 0.5F;
        float rIn = Math.max(radius - half, 0F);
        float rOut = radius + half;

        for (int i = 0; i < SEGMENTS; i++)
        {
            double a0 = i / (double) SEGMENTS * Math.PI * 2D;
            double a1 = (i + 1) / (double) SEGMENTS * Math.PI * 2D;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float ix0 = cx + (ax * c0 + bx * s0) * rIn;
            float iy0 = cy + (ay * c0 + by * s0) * rIn;
            float iz0 = cz + (az * c0 + bz * s0) * rIn;
            float ox0 = cx + (ax * c0 + bx * s0) * rOut;
            float oy0 = cy + (ay * c0 + by * s0) * rOut;
            float oz0 = cz + (az * c0 + bz * s0) * rOut;
            float ix1 = cx + (ax * c1 + bx * s1) * rIn;
            float iy1 = cy + (ay * c1 + by * s1) * rIn;
            float iz1 = cz + (az * c1 + bz * s1) * rIn;
            float ox1 = cx + (ax * c1 + bx * s1) * rOut;
            float oy1 = cy + (ay * c1 + by * s1) * rOut;
            float oz1 = cz + (az * c1 + bz * s1) * rOut;

            vertex(b, m, ix0, iy0, iz0, r, g, bl, a);
            vertex(b, m, ox0, oy0, oz0, r, g, bl, a);
            vertex(b, m, ox1, oy1, oz1, r, g, bl, a);
            vertex(b, m, ix0, iy0, iz0, r, g, bl, a);
            vertex(b, m, ox1, oy1, oz1, r, g, bl, a);
            vertex(b, m, ix1, iy1, iz1, r, g, bl, a);
        }
    }


    /**
     * Emits a ring on the XY plane facing +Z.
     */
    public static void ringZ(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius, float thickness,
        float r, float g, float bl, float a)
    {
        ring(b, m, cx, cy, cz, radius, thickness, 1F, 0F, 0F, 0F, 1F, 0F, r, g, bl, a);
    }


    /**
     * Emits a filled disc on the XY plane facing +Z.
     */
    public static void discZ(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float r, float g, float bl, float a)
    {
        ringZ(b, m, cx, cy, cz, radius * 0.5F, radius, r, g, bl, a);
    }


    /**
     * Emits a thin box line segment as triangles.
     */
    public static void line(BufferBuilder b, Matrix4f m, float x1, float y1, float z1,
        float x2, float y2, float z2, float thickness, float r, float g, float bl, float a)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (length < 1.0E-6F)
        {
            return;
        }

        dx /= length;
        dy /= length;
        dz /= length;

        float ux;
        float uy;
        float uz;

        if (Math.abs(dy) < 0.99F)
        {
            ux = dz;
            uy = 0F;
            uz = -dx;
        }
        else
        {
            ux = 0F;
            uy = -dz;
            uz = dy;
        }

        float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        float half = thickness * 0.5F / uLen;

        ux *= half;
        uy *= half;
        uz *= half;

        float vx = dy * uz - dz * uy;
        float vy = dz * ux - dx * uz;
        float vz = dx * uy - dy * ux;

        quad(b, m, x1 + ux, y1 + uy, z1 + uz, x2 + ux, y2 + uy, z2 + uz, x2 - ux, y2 - uy, z2 - uz, x1 - ux, y1 - uy, z1 - uz, r, g, bl, a);
        quad(b, m, x1 + vx, y1 + vy, z1 + vz, x2 + vx, y2 + vy, z2 + vz, x2 - vx, y2 - vy, z2 - vz, x1 - vx, y1 - vy, z1 - vz, r, g, bl, a);
        quad(b, m, x1 + ux, y1 + uy, z1 + uz, x1 + vx, y1 + vy, z1 + vz, x1 - ux, y1 - uy, z1 - uz, x1 - vx, y1 - vy, z1 - vz, r, g, bl, a);
        quad(b, m, x2 + ux, y2 + uy, z2 + uz, x2 + vx, y2 + vy, z2 + vz, x2 - ux, y2 - uy, z2 - uz, x2 - vx, y2 - vy, z2 - vz, r, g, bl, a);
    }


    /**
     * Emits a wire line with thickness scaled by segment length.
     */
    public static void wireLine(BufferBuilder b, Matrix4f m, float x1, float y1, float z1,
        float x2, float y2, float z2, float r, float g, float bl, float a)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        line(b, m, x1, y1, z1, x2, y2, z2, wireThickness(length), r, g, bl, a);
    }


    /**
     * Emits a wireframe ring with automatic wire thickness.
     */
    public static void circle(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float ax, float ay, float az, float bx, float by, float bz, float r, float g, float bl, float a)
    {
        ring(b, m, cx, cy, cz, radius, wireThickness(radius), ax, ay, az, bx, by, bz, r, g, bl, a);
    }


    /**
     * Emits a 3-ring wireframe sphere.
     */
    public static void sphere(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float r, float g, float bl, float a)
    {
        for (float[] axes : SPHERE_AXES)
        {
            circle(b, m, cx, cy, cz, radius, axes[0], axes[1], axes[2], axes[3], axes[4], axes[5], r, g, bl, a);
        }
    }


    /**
     * Emits a wireframe axis-aligned box with half-extents {@code (hx, hy, hz)}.
     */
    public static void box(BufferBuilder b, Matrix4f m, float hx, float hy, float hz,
        float r, float g, float bl, float a)
    {
        for (int i = 0; i < 4; i++)
        {
            float s0 = (i & 1) == 0 ? -1F : 1F;
            float s1 = (i & 2) == 0 ? -1F : 1F;

            wireLine(b, m, -hx, hy * s0, hz * s1, hx, hy * s0, hz * s1, r, g, bl, a);
            wireLine(b, m, hx * s0, -hy, hz * s1, hx * s0, hy, hz * s1, r, g, bl, a);
            wireLine(b, m, hx * s0, hy * s1, -hz, hx * s0, hy * s1, hz, r, g, bl, a);
        }
    }


    /**
     * Emits a radial quad fan from {@code (cx, cy, cz)} fading from alpha {@code a} at center to {@code 0} at edge.
     */
    public static void fan(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float ax, float ay, float az, float bx, float by, float bz, float r, float g, float bl, float a)
    {
        radialFan(b, m, cx, cy, cz, cx, cy, cz, radius, ax, ay, az, bx, by, bz, r, g, bl, a);
    }


    /**
     * Emits three orthogonal radial fans centered at origin.
     */
    public static void threePlaneFan(BufferBuilder b, Matrix4f m, float radius,
        float r, float g, float bl, float a)
    {
        for (float[] axes : SPHERE_AXES)
        {
            fan(b, m, 0F, 0F, 0F, radius, axes[0], axes[1], axes[2], axes[3], axes[4], axes[5], r, g, bl, a);
        }
    }


    /**
     * Emits a conical quad fan from origin to a disc at {@code z = length} of radius {@code mouth}.
     */
    public static void coneFan(BufferBuilder b, Matrix4f m, float length, float mouth,
        float r, float g, float bl, float a)
    {
        radialFan(b, m, 0F, 0F, 0F, 0F, 0F, length, mouth, 1F, 0F, 0F, 0F, 1F, 0F, r, g, bl, a);
    }


    private static void radialFan(BufferBuilder b, Matrix4f m, float apexX, float apexY, float apexZ,
        float cx, float cy, float cz, float radius, float ax, float ay, float az,
        float bx, float by, float bz, float r, float g, float bl, float a)
    {
        for (int i = 0; i < CIRCLE_SEGMENTS; i++)
        {
            double a0 = i / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            double a1 = (i + 1) / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            float x0 = cx + ax * (float) Math.cos(a0) * radius + bx * (float) Math.sin(a0) * radius;
            float y0 = cy + ay * (float) Math.cos(a0) * radius + by * (float) Math.sin(a0) * radius;
            float z0 = cz + az * (float) Math.cos(a0) * radius + bz * (float) Math.sin(a0) * radius;
            float x1 = cx + ax * (float) Math.cos(a1) * radius + bx * (float) Math.sin(a1) * radius;
            float y1 = cy + ay * (float) Math.cos(a1) * radius + by * (float) Math.sin(a1) * radius;
            float z1 = cz + az * (float) Math.cos(a1) * radius + bz * (float) Math.sin(a1) * radius;

            vertex(b, m, apexX, apexY, apexZ, r, g, bl, a);
            vertex(b, m, x0, y0, z0, r, g, bl, 0F);
            vertex(b, m, x1, y1, z1, r, g, bl, 0F);
            vertex(b, m, x1, y1, z1, r, g, bl, 0F);
        }
    }


    private static void quad(BufferBuilder b, Matrix4f m,
        float ax, float ay, float az, float bx, float by, float bz,
        float cx, float cy, float cz, float dx, float dy, float dz,
        float r, float g, float bl, float a)
    {
        vertex(b, m, ax, ay, az, r, g, bl, a);
        vertex(b, m, bx, by, bz, r, g, bl, a);
        vertex(b, m, cx, cy, cz, r, g, bl, a);
        vertex(b, m, ax, ay, az, r, g, bl, a);
        vertex(b, m, cx, cy, cz, r, g, bl, a);
        vertex(b, m, dx, dy, dz, r, g, bl, a);
    }


    private static void vertex(BufferBuilder b, Matrix4f m, float x, float y, float z, float r, float g, float bl, float a)
    {
        b.vertex(m, x, y, z).color(r, g, bl, a);
    }


    private LightGuide()
    {}
}
