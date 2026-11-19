package mchorse.bbs_mod.lezylight.render;

import mchorse.bbs_mod.lezylight.Light;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Screen-space conservative scissor bounds for per-light fullscreen passes.
 */
public final class LightScreenRect
{
    public static final int OFFSCREEN = 0;
    public static final int PARTIAL = 1;
    public static final int FULLSCREEN = 2;

    public static final int[] RECT = new int[4];

    private static final int PAD = 4;
    private static final boolean DISABLED = System.getProperty("lezylight.noscissor") != null;
    private static final Vector4f CORNER = new Vector4f();


    private LightScreenRect()
    {}


    /**
     * Classifies {@code light}'s projected range sphere on a {@code width}x{@code height} target.
     */
    public static int compute(Light light, Matrix4f viewProj, Vec3d camera, int width, int height)
    {
        if (DISABLED || light.type == Light.Type.AMBIENT)
        {
            return FULLSCREEN;
        }

        float range = light.range;

        if (!(range > 0F))
        {
            return FULLSCREEN;
        }

        double cx = light.x - camera.x;
        double cy = light.y - camera.y;
        double cz = light.z - camera.z;
        double inside = range * 1.05D;

        if (cx * cx + cy * cy + cz * cz <= inside * inside)
        {
            return FULLSCREEN;
        }

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < 8; i++)
        {
            CORNER.set(
                (float) (cx + ((i & 1) == 0 ? -range : range)),
                (float) (cy + ((i & 2) == 0 ? -range : range)),
                (float) (cz + ((i & 4) == 0 ? -range : range)),
                1F);
            viewProj.transform(CORNER);

            if (CORNER.w <= 1e-4F)
            {
                return FULLSCREEN;
            }

            float px = (CORNER.x / CORNER.w * 0.5F + 0.5F) * width;
            float py = (CORNER.y / CORNER.w * 0.5F + 0.5F) * height;

            minX = Math.min(minX, px);
            minY = Math.min(minY, py);
            maxX = Math.max(maxX, px);
            maxY = Math.max(maxY, py);
        }

        int x0 = Math.max((int) Math.floor(minX) - PAD, 0);
        int y0 = Math.max((int) Math.floor(minY) - PAD, 0);
        int x1 = Math.min((int) Math.ceil(maxX) + PAD, width);
        int y1 = Math.min((int) Math.ceil(maxY) + PAD, height);

        if (x0 >= x1 || y0 >= y1)
        {
            return OFFSCREEN;
        }

        if (x0 == 0 && y0 == 0 && x1 == width && y1 == height)
        {
            return FULLSCREEN;
        }

        RECT[0] = x0;
        RECT[1] = y0;
        RECT[2] = x1 - x0;
        RECT[3] = y1 - y0;

        return PARTIAL;
    }
}
