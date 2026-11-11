package mchorse.bbs_mod.utils.math;

/**
 * Procedural 1D/2D value noise and fractal Brownian motion (fBm).
 * Self-written with independent hash constants, smoothstep interpolation,
 * and normalized amplitude scaling.
 */
public class ProceduralNoise
{
    public static double noise(double x, int seed)
    {
        int cell = (int) Math.floor(x);
        double t = x - cell;

        t = t * t * (3D - 2D * t); /* smoothstep */

        return lerp(hash(cell, seed), hash(cell + 1, seed), t);
    }


    public static double fbm(double x, int seed, int octaves, double gain)
    {
        double sum = 0D;
        double amp = 1D;
        double max = 0D;

        for (int i = 0; i < octaves; i++)
        {
            sum += amp * noise(x * Math.pow(2D, i), seed + i * 101);
            max += amp;
            amp *= gain;
        }

        return max > 0D ? sum / max : 0D; /* normalized to [-1, 1] */
    }


    public static double noise2D(double x, double y, int seed)
    {
        int cellX = (int) Math.floor(x);
        int cellY = (int) Math.floor(y);
        double tx = x - cellX;
        double ty = y - cellY;

        tx = tx * tx * (3D - 2D * tx);
        ty = ty * ty * (3D - 2D * ty);

        double v00 = hash2D(cellX, cellY, seed);
        double v10 = hash2D(cellX + 1, cellY, seed);
        double v01 = hash2D(cellX, cellY + 1, seed);
        double v11 = hash2D(cellX + 1, cellY + 1, seed);

        return lerp(lerp(v00, v10, tx), lerp(v01, v11, tx), ty);
    }


    public static double fbm2D(double x, double y, int seed, int octaves, double gain)
    {
        double sum = 0D;
        double amp = 1D;
        double max = 0D;

        for (int i = 0; i < octaves; i++)
        {
            double scale = Math.pow(2D, i);

            sum += amp * noise2D(x * scale, y * scale, seed + i * 101);
            max += amp;
            amp *= gain;
        }

        return max > 0D ? sum / max : 0D;
    }


    private static double hash(int cell, int seed)
    {
        long h = (cell * 0x9E3779B1L) ^ (seed * 0x85EBCA6BL);

        h = (h ^ (h >>> 13)) * 0x27D4EB2FL;
        h ^= h >>> 16;

        return ((h & 0xFFFFFFFFL) / (double) (1L << 32)) * 2D - 1D;
    }


    private static double hash2D(int x, int y, int seed)
    {
        long h = (x * 0x9E3779B1L) ^ (y * 0x85EBCA6BL) ^ (seed * 0xC2B2AE35L);

        h = (h ^ (h >>> 13)) * 0x27D4EB2FL;
        h ^= h >>> 16;

        return ((h & 0xFFFFFFFFL) / (double) (1L << 32)) * 2D - 1D;
    }


    private static double lerp(double a, double b, double t)
    {
        return a + (b - a) * t;
    }
}
