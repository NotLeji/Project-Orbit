package mchorse.bbs_mod.vfx.wind;

/**
 * Shared flow-field sampler for directional, storm, and Rankine vortex wind zones.
 */
public final class WindField
{
    public static final class Sample
    {
        public float x;
        public float z;
        public float up;
        public float mag;
    }


    private WindField()
    {}


    public static void sample(float lx, float lz, boolean vortex,
        float dirX, float dirZ, float coreR, float swirl, float suction, float updraft, Sample out)
    {
        if (!vortex)
        {
            out.x = dirX;
            out.z = dirZ;
            out.up = 0F;
            out.mag = 1F;

            return;
        }

        float r = (float) Math.sqrt(lx * lx + lz * lz);

        if (r < 1.0E-4F)
        {
            out.x = 0F;
            out.z = 0F;
            out.up = updraft;
            out.mag = 1F;

            return;
        }

        float core = Math.max(coreR, 0.5F);
        float tan = WindMath.tangential(r, core);
        float near = core / Math.max(r, core);
        float ux = -lz / r;
        float uz = lx / r;
        float rx = -lx / r;
        float rz = -lz / r;
        float vx = ux * swirl * tan + rx * suction * near;
        float vz = uz * swirl * tan + rz * suction * near;
        float len = (float) Math.sqrt(vx * vx + vz * vz);

        if (len > 1.0E-4F)
        {
            out.x = vx / len;
            out.z = vz / len;
        }
        else
        {
            out.x = 0F;
            out.z = 0F;
        }

        out.up = updraft * near;
        out.mag = swirl > 1.0E-4F ? Math.min(1.5F, len / swirl) : 0F;
    }
}
