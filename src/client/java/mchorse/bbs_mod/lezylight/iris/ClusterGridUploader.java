package mchorse.bbs_mod.lezylight.iris;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

import java.nio.FloatBuffer;

/**
 * Uploads a conservative 32x18 screen-tile float-packed light bitmask SSBO for patched Iris packs.
 */
public final class ClusterGridUploader
{
    public static final int BINDING = 8;
    public static final int GRID_X = 32;
    public static final int GRID_Y = 18;

    private static final int TILES = GRID_X * GRID_Y;
    private static final int CHUNK_BITS = 24;
    private static final int CHUNKS = 3;
    private static final float NEAR_FLOOD_MARGIN = 1F;
    private static final int TILE_SLACK = 1;
    private static final int AUTO_LIGHT_THRESHOLD = 6;
    private static final boolean OFF = System.getProperty("lezylight.cluster.off") != null;

    private static final float[] POS_X = new float[PackLightUploader.MAX_LIGHTS];
    private static final float[] POS_Y = new float[PackLightUploader.MAX_LIGHTS];
    private static final float[] POS_Z = new float[PackLightUploader.MAX_LIGHTS];
    private static final float[] RANGE = new float[PackLightUploader.MAX_LIGHTS];
    private static final int[][] MASKS = new int[TILES][CHUNKS];
    private static final Vector4f CLIP = new Vector4f();

    private static int buffer = -1;
    private static FloatBuffer scratch;
    private static int count;


    /**
     * Resets recorded light count before packing frame lights.
     */
    public static void begin()
    {
        count = 0;
    }


    /**
     * Records a camera-relative light sphere at its matching SSBO index {@code index}.
     */
    public static void record(float rx, float ry, float rz, float lampRange, int index)
    {
        if (index < 0 || index >= PackLightUploader.MAX_LIGHTS)
        {
            return;
        }

        POS_X[index] = rx;
        POS_Y[index] = ry;
        POS_Z[index] = rz;
        RANGE[index] = lampRange;
        count = Math.max(count, index + 1);
    }


    /**
     * Rasterizes recorded light spheres into CPU tile masks for headless verification.
     */
    public static void rasterizeForTest(Matrix4f view, Matrix4f projection)
    {
        rasterizeAll(view, projection);
    }


    /**
     * Returns a single 24-bit mask chunk at tile {@code (tx, ty)} for headless verification.
     */
    public static int tileWordForTest(int tx, int ty, int chunk)
    {
        return MASKS[ty * GRID_X + tx][chunk];
    }


    /**
     * Returns whether cluster tile culling should activate for {@code lightCount} under {@code mode}.
     */
    public static boolean shouldActivate(int lightCount, int mode)
    {
        if (OFF || lightCount <= 0 || mode == LezyLightAPI.OPT_OFF)
        {
            return false;
        }

        if (mode == LezyLightAPI.OPT_AUTO)
        {
            return lightCount >= AUTO_LIGHT_THRESHOLD;
        }

        return true;
    }


    /**
     * Builds the screen-tile bitmasks and uploads header plus tiles to SSBO binding {@value #BINDING}.
     */
    public static void upload(Matrix4f view, Matrix4f projection, boolean hasGroup)
    {
        if (!PackLightUploader.isSupported())
        {
            return;
        }

        if (buffer == -1)
        {
            buffer = GL15.glGenBuffers();
            scratch = BufferUtils.createFloatBuffer(4 + TILES * 4);
        }

        boolean active = shouldActivate(count, LezyLightAPI.fastShadowsMode())
            && view != null && projection != null;

        if (active)
        {
            rasterizeAll(view, projection);
        }

        scratch.clear();
        scratch.put(GRID_X).put(GRID_Y).put(active ? 1F : 0F).put(hasGroup ? 1F : 0F);

        if (active)
        {
            for (int t = 0; t < TILES; t++)
            {
                scratch.put(MASKS[t][0]).put(MASKS[t][1]).put(MASKS[t][2]).put(0F);
            }
        }

        scratch.flip();

        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buffer);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, scratch, GL15.GL_STREAM_DRAW);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, BINDING, buffer);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
    }


    private static void rasterizeAll(Matrix4f view, Matrix4f projection)
    {
        for (int t = 0; t < TILES; t++)
        {
            MASKS[t][0] = 0;
            MASKS[t][1] = 0;
            MASKS[t][2] = 0;
        }

        for (int i = 0; i < count; i++)
        {
            rasterize(i, view, projection);
        }
    }


    private static void rasterize(int index, Matrix4f view, Matrix4f projection)
    {
        float vx = view.m00() * POS_X[index] + view.m10() * POS_Y[index] + view.m20() * POS_Z[index];
        float vy = view.m01() * POS_X[index] + view.m11() * POS_Y[index] + view.m21() * POS_Z[index];
        float vz = view.m02() * POS_X[index] + view.m12() * POS_Y[index] + view.m22() * POS_Z[index];
        float r = Math.max(RANGE[index], 0.05F);
        float distSq = vx * vx + vy * vy + vz * vz;
        float floodRadius = r * 1.05F + NEAR_FLOOD_MARGIN;

        if (distSq < floodRadius * floodRadius)
        {
            setBitsAllTiles(index);

            return;
        }

        if (vz - r > 0F)
        {
            return;
        }

        if (vz + r > -NEAR_FLOOD_MARGIN)
        {
            setBitsAllTiles(index);

            return;
        }

        float minU = 2F;
        float minV = 2F;
        float maxU = -2F;
        float maxV = -2F;

        for (int corner = 0; corner < 8; corner++)
        {
            float cx = vx + ((corner & 1) == 0 ? -r : r);
            float cy = vy + ((corner & 2) == 0 ? -r : r);
            float cz = vz + ((corner & 4) == 0 ? -r : r);

            CLIP.set(cx, cy, cz, 1F);
            projection.transform(CLIP);

            if (CLIP.w < 0.001F)
            {
                setBitsAllTiles(index);

                return;
            }

            float u = CLIP.x / CLIP.w * 0.5F + 0.5F;
            float v = CLIP.y / CLIP.w * 0.5F + 0.5F;

            minU = Math.min(minU, u);
            minV = Math.min(minV, v);
            maxU = Math.max(maxU, u);
            maxV = Math.max(maxV, v);
        }

        int x0 = Math.max(0, (int) Math.floor(minU * GRID_X) - TILE_SLACK);
        int y0 = Math.max(0, (int) Math.floor(minV * GRID_Y) - TILE_SLACK);
        int x1 = Math.min(GRID_X - 1, (int) Math.floor(maxU * GRID_X) + TILE_SLACK);
        int y1 = Math.min(GRID_Y - 1, (int) Math.floor(maxV * GRID_Y) + TILE_SLACK);

        if (x1 < x0 || y1 < y0)
        {
            return;
        }

        for (int ty = y0; ty <= y1; ty++)
        {
            for (int tx = x0; tx <= x1; tx++)
            {
                setBit(ty * GRID_X + tx, index);
            }
        }
    }


    private static void setBitsAllTiles(int index)
    {
        for (int t = 0; t < TILES; t++)
        {
            setBit(t, index);
        }
    }


    private static void setBit(int tile, int index)
    {
        MASKS[tile][index / CHUNK_BITS] |= 1 << (index % CHUNK_BITS);
    }


    private ClusterGridUploader()
    {}
}
