package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Procedural sub-block fracture geometry for DestructionBox physics mode:
 * Voronoi convex polyhedral stone shards, stepped 4x4x4 voxel rubble chunks,
 * and 27 tiny 3D textured pebble particles per block.
 */
public final class DestructionFractureMesh
{
    public static final int STYLE_OCTANT = 0;
    public static final int STYLE_VORONOI = 1;
    public static final int STYLE_VOXEL = 2;
    public static final int STYLE_PARTICLES = 3;

    public static final int VARIANT_COUNT = 4;
    public static final int VORONOI_SHARDS = 8;
    public static final int VOXEL_CHUNKS = 8;
    public static final int PARTICLE_COUNT = 27;

    private static final int VOXEL_RES = 4;
    private static final float VOXEL_STEP = 1F / VOXEL_RES;
    private static final float PLANE_EPS = 1e-5F;
    private static final float DEDUP_EPS_SQ = 1e-7F;

    private static final VoronoiShard[][] VORONOI_VARIANTS = new VoronoiShard[VARIANT_COUNT][VORONOI_SHARDS];
    private static final VoxelChunk[][] VOXEL_VARIANTS = new VoxelChunk[VARIANT_COUNT][VOXEL_CHUNKS];
    private static final ParticlePebble[][] PARTICLE_VARIANTS = new ParticlePebble[VARIANT_COUNT][PARTICLE_COUNT];

    static
    {
        for (int v = 0; v < VARIANT_COUNT; v++)
        {
            float[][] sites = buildSites(v);

            VORONOI_VARIANTS[v] = buildVoronoiVariant(sites);
            VOXEL_VARIANTS[v] = buildVoxelVariant(sites);
            PARTICLE_VARIANTS[v] = buildParticleVariant(v);
        }
    }

    private DestructionFractureMesh()
    {
    }


    public static int clampStyle(int style)
    {
        if (style < STYLE_OCTANT || style > STYLE_PARTICLES)
        {
            return STYLE_OCTANT;
        }

        return style;
    }


    public static String styleLabel(int style)
    {
        int clamped = clampStyle(style);

        if (clamped == STYLE_VORONOI)
        {
            return "Voronoi (Jagged)";
        }

        if (clamped == STYLE_VOXEL)
        {
            return "Voxel (Crumbled)";
        }

        if (clamped == STYLE_PARTICLES)
        {
            return "Particles (Pebbles)";
        }

        return "Octant (2x2x2)";
    }


    public static int piecesPerBlock(int style)
    {
        return clampStyle(style) == STYLE_PARTICLES ? PARTICLE_COUNT : VORONOI_SHARDS;
    }


    public static int variantFor(int blockIndex, int seed)
    {
        int h = blockIndex * 73856093 ^ seed * 83492791 ^ 0x45D9F3B;

        h ^= (h >>> 16);
        h *= 0x7FEB352D;
        h ^= (h >>> 15);

        return (h & 0x7FFFFFFF) % VARIANT_COUNT;
    }


    public static VoronoiShard voronoiShard(int variant, int index)
    {
        int v = Math.floorMod(variant, VARIANT_COUNT);
        int i = Math.floorMod(index, VORONOI_SHARDS);

        return VORONOI_VARIANTS[v][i];
    }


    public static VoxelChunk voxelChunk(int variant, int index)
    {
        int v = Math.floorMod(variant, VARIANT_COUNT);
        int i = Math.floorMod(index, VOXEL_CHUNKS);

        return VOXEL_VARIANTS[v][i];
    }


    public static ParticlePebble particlePebble(int variant, int index)
    {
        int v = Math.floorMod(variant, VARIANT_COUNT);
        int i = Math.floorMod(index, PARTICLE_COUNT);

        return PARTICLE_VARIANTS[v][i];
    }


    public static void unitCenter(int style, int variant, int unitIndex, float[] out3)
    {
        if (unitIndex < 0)
        {
            out3[0] = 0.5F;
            out3[1] = 0.5F;
            out3[2] = 0.5F;

            return;
        }

        int clamped = clampStyle(style);

        if (clamped == STYLE_VORONOI)
        {
            VoronoiShard shard = voronoiShard(variant, unitIndex);

            out3[0] = shard.cx;
            out3[1] = shard.cy;
            out3[2] = shard.cz;

            return;
        }

        if (clamped == STYLE_VOXEL)
        {
            VoxelChunk chunk = voxelChunk(variant, unitIndex);

            out3[0] = chunk.cx;
            out3[1] = chunk.cy;
            out3[2] = chunk.cz;

            return;
        }

        if (clamped == STYLE_PARTICLES)
        {
            ParticlePebble pebble = particlePebble(variant, unitIndex);

            out3[0] = pebble.cx;
            out3[1] = pebble.cy;
            out3[2] = pebble.cz;

            return;
        }

        out3[0] = (unitIndex & 1) == 0 ? 0.25F : 0.75F;
        out3[1] = (unitIndex & 2) == 0 ? 0.25F : 0.75F;
        out3[2] = (unitIndex & 4) == 0 ? 0.25F : 0.75F;
    }


    private static float[][] buildSites(int variant)
    {
        float[][] sites = new float[VORONOI_SHARDS][3];

        for (int i = 0; i < VORONOI_SHARDS; i++)
        {
            float bx = (i & 1) == 0 ? 0.25F : 0.75F;
            float by = (i & 2) == 0 ? 0.25F : 0.75F;
            float bz = (i & 4) == 0 ? 0.25F : 0.75F;

            float jx = (hash01(variant, i, 0) - 0.5F) * 0.36F;
            float jy = (hash01(variant, i, 1) - 0.5F) * 0.36F;
            float jz = (hash01(variant, i, 2) - 0.5F) * 0.36F;

            sites[i][0] = clamp(bx + jx, 0.07F, 0.93F);
            sites[i][1] = clamp(by + jy, 0.07F, 0.93F);
            sites[i][2] = clamp(bz + jz, 0.07F, 0.93F);
        }

        return sites;
    }


    private static VoronoiShard[] buildVoronoiVariant(float[][] sites)
    {
        VoronoiShard[] shards = new VoronoiShard[VORONOI_SHARDS];

        for (int i = 0; i < VORONOI_SHARDS; i++)
        {
            List<PolyFace> faces = initialCubeFaces();
            float[] si = sites[i];

            for (int j = 0; j < VORONOI_SHARDS; j++)
            {
                if (i == j)
                {
                    continue;
                }

                float[] sj = sites[j];
                float nx = sj[0] - si[0];
                float ny = sj[1] - si[1];
                float nz = sj[2] - si[2];
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                if (len < 1e-5F)
                {
                    continue;
                }

                nx /= len;
                ny /= len;
                nz /= len;

                float mx = (si[0] + sj[0]) * 0.5F;
                float my = (si[1] + sj[1]) * 0.5F;
                float mz = (si[2] + sj[2]) * 0.5F;
                float planeD = nx * mx + ny * my + nz * mz;

                faces = clipPolyhedron(faces, nx, ny, nz, planeD);
            }

            shards[i] = bakeVoronoiShard(faces, si);
        }

        return shards;
    }


    private static List<PolyFace> initialCubeFaces()
    {
        List<PolyFace> faces = new ArrayList<>(6);

        faces.add(new PolyFace(new float[][] {{0F, 0F, 0F}, {0F, 0F, 1F}, {0F, 1F, 1F}, {0F, 1F, 0F}}, -1F, 0F, 0F));
        faces.add(new PolyFace(new float[][] {{1F, 0F, 0F}, {1F, 1F, 0F}, {1F, 1F, 1F}, {1F, 0F, 1F}}, 1F, 0F, 0F));
        faces.add(new PolyFace(new float[][] {{0F, 0F, 0F}, {1F, 0F, 0F}, {1F, 0F, 1F}, {0F, 0F, 1F}}, 0F, -1F, 0F));
        faces.add(new PolyFace(new float[][] {{0F, 1F, 0F}, {0F, 1F, 1F}, {1F, 1F, 1F}, {1F, 1F, 0F}}, 0F, 1F, 0F));
        faces.add(new PolyFace(new float[][] {{0F, 0F, 0F}, {0F, 1F, 0F}, {1F, 1F, 0F}, {1F, 0F, 0F}}, 0F, 0F, -1F));
        faces.add(new PolyFace(new float[][] {{0F, 0F, 1F}, {1F, 0F, 1F}, {1F, 1F, 1F}, {0F, 1F, 1F}}, 0F, 0F, 1F));

        return faces;
    }


    private static List<PolyFace> clipPolyhedron(List<PolyFace> faces, float nx, float ny, float nz, float planeD)
    {
        List<PolyFace> next = new ArrayList<>(faces.size() + 1);
        List<float[]> capPoints = new ArrayList<>();

        for (PolyFace face : faces)
        {
            List<float[]> out = clipPolygon(face.verts, nx, ny, nz, planeD, capPoints);

            if (out.size() >= 3)
            {
                next.add(new PolyFace(out.toArray(new float[0][]), face.nx, face.ny, face.nz));
            }
        }

        List<float[]> cap = buildCapPolygon(capPoints, nx, ny, nz);

        if (cap.size() >= 3)
        {
            next.add(new PolyFace(cap.toArray(new float[0][]), nx, ny, nz));
        }

        return next;
    }


    private static List<float[]> clipPolygon(float[][] verts, float nx, float ny, float nz, float planeD, List<float[]> capPoints)
    {
        List<float[]> out = new ArrayList<>(verts.length + 1);
        int count = verts.length;

        for (int i = 0; i < count; i++)
        {
            float[] a = verts[i];
            float[] b = verts[(i + 1) % count];
            float da = a[0] * nx + a[1] * ny + a[2] * nz - planeD;
            float db = b[0] * nx + b[1] * ny + b[2] * nz - planeD;
            boolean aIn = da <= PLANE_EPS;
            boolean bIn = db <= PLANE_EPS;

            if (aIn)
            {
                addUnique(out, a);

                if (Math.abs(da) <= PLANE_EPS)
                {
                    addUnique(capPoints, a);
                }
            }

            if (aIn != bIn)
            {
                float denom = da - db;

                if (Math.abs(denom) > 1e-7F)
                {
                    float t = clamp(da / denom, 0F, 1F);
                    float[] hit = new float[]
                    {
                        a[0] + (b[0] - a[0]) * t,
                        a[1] + (b[1] - a[1]) * t,
                        a[2] + (b[2] - a[2]) * t
                    };

                    addUnique(out, hit);
                    addUnique(capPoints, hit);
                }
            }
        }

        return out;
    }


    private static List<float[]> buildCapPolygon(List<float[]> points, float nx, float ny, float nz)
    {
        if (points.size() < 3)
        {
            return new ArrayList<>();
        }

        float cx = 0F;
        float cy = 0F;
        float cz = 0F;

        for (float[] p : points)
        {
            cx += p[0];
            cy += p[1];
            cz += p[2];
        }

        float inv = 1F / points.size();

        cx *= inv;
        cy *= inv;
        cz *= inv;

        /* Build orthonormal tangent basis (ux,uy,uz) x (vx,vy,vz) = (nx,ny,nz). */
        float ax = Math.abs(nx) < 0.8F ? 1F : 0F;
        float ay = Math.abs(nx) < 0.8F ? 0F : 1F;
        float az = 0F;

        float ux = ny * az - nz * ay;
        float uy = nz * ax - nx * az;
        float uz = nx * ay - ny * ax;
        float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);

        if (uLen < 1e-5F)
        {
            return new ArrayList<>();
        }

        ux /= uLen;
        uy /= uLen;
        uz /= uLen;

        float vx = ny * uz - nz * uy;
        float vy = nz * ux - nx * uz;
        float vz = nx * uy - ny * ux;

        List<float[]> sorted = new ArrayList<>(points);
        float fcx = cx;
        float fcy = cy;
        float fcz = cz;
        float fux = ux;
        float fuy = uy;
        float fuz = uz;
        float fvx = vx;
        float fvy = vy;
        float fvz = vz;

        sorted.sort((p1, p2) ->
        {
            float a1 = (float) Math.atan2(
                (p1[0] - fcx) * fvx + (p1[1] - fcy) * fvy + (p1[2] - fcz) * fvz,
                (p1[0] - fcx) * fux + (p1[1] - fcy) * fuy + (p1[2] - fcz) * fuz);
            float a2 = (float) Math.atan2(
                (p2[0] - fcx) * fvx + (p2[1] - fcy) * fvy + (p2[2] - fcz) * fvz,
                (p2[0] - fcx) * fux + (p2[1] - fcy) * fuy + (p2[2] - fcz) * fuz);

            return Float.compare(a1, a2);
        });

        return sorted;
    }


    private static VoronoiShard bakeVoronoiShard(List<PolyFace> rawFaces, float[] fallbackSite)
    {
        List<VoronoiFace> bakedFaces = new ArrayList<>(rawFaces.size());
        float sumX = 0F;
        float sumY = 0F;
        float sumZ = 0F;
        int vertTotal = 0;

        for (PolyFace face : rawFaces)
        {
            if (face.verts.length < 3)
            {
                continue;
            }

            float[][] ordered = ensureOutwardWinding(face.verts, face.nx, face.ny, face.nz);
            int n = ordered.length;
            float[] xs = new float[n];
            float[] ys = new float[n];
            float[] zs = new float[n];

            for (int k = 0; k < n; k++)
            {
                xs[k] = ordered[k][0];
                ys[k] = ordered[k][1];
                zs[k] = ordered[k][2];
                sumX += xs[k];
                sumY += ys[k];
                sumZ += zs[k];
                vertTotal++;
            }

            Direction uvDir = dominantDirection(face.nx, face.ny, face.nz);

            bakedFaces.add(new VoronoiFace(xs, ys, zs, face.nx, face.ny, face.nz, uvDir));
        }

        float cx = vertTotal > 0 ? sumX / vertTotal : fallbackSite[0];
        float cy = vertTotal > 0 ? sumY / vertTotal : fallbackSite[1];
        float cz = vertTotal > 0 ? sumZ / vertTotal : fallbackSite[2];

        return new VoronoiShard(
            clamp(cx, 0.05F, 0.95F),
            clamp(cy, 0.05F, 0.95F),
            clamp(cz, 0.05F, 0.95F),
            bakedFaces.toArray(new VoronoiFace[0])
        );
    }


    private static float[][] ensureOutwardWinding(float[][] verts, float nx, float ny, float nz)
    {
        float[] v0 = verts[0];
        float[] v1 = verts[1];
        float[] v2 = verts[2];
        float e1x = v1[0] - v0[0];
        float e1y = v1[1] - v0[1];
        float e1z = v1[2] - v0[2];
        float e2x = v2[0] - v0[0];
        float e2y = v2[1] - v0[1];
        float e2z = v2[2] - v0[2];
        float crx = e1y * e2z - e1z * e2y;
        float cry = e1z * e2x - e1x * e2z;
        float crz = e1x * e2y - e1y * e2x;

        if (crx * nx + cry * ny + crz * nz >= 0F)
        {
            return verts;
        }

        float[][] rev = new float[verts.length][];

        for (int i = 0; i < verts.length; i++)
        {
            rev[i] = verts[verts.length - 1 - i];
        }

        return rev;
    }


    private static VoxelChunk[] buildVoxelVariant(float[][] sites)
    {
        int[][][] owner = new int[VOXEL_RES][VOXEL_RES][VOXEL_RES];

        for (int x = 0; x < VOXEL_RES; x++)
        {
            float px = (x + 0.5F) * VOXEL_STEP;

            for (int y = 0; y < VOXEL_RES; y++)
            {
                float py = (y + 0.5F) * VOXEL_STEP;

                for (int z = 0; z < VOXEL_RES; z++)
                {
                    float pz = (z + 0.5F) * VOXEL_STEP;
                    int best = 0;
                    float bestD2 = Float.POSITIVE_INFINITY;

                    for (int s = 0; s < VOXEL_CHUNKS; s++)
                    {
                        float dx = px - sites[s][0];
                        float dy = py - sites[s][1];
                        float dz = pz - sites[s][2];
                        float d2 = dx * dx + dy * dy + dz * dz;

                        if (d2 < bestD2)
                        {
                            bestD2 = d2;
                            best = s;
                        }
                    }

                    owner[x][y][z] = best;
                }
            }
        }

        VoxelChunk[] chunks = new VoxelChunk[VOXEL_CHUNKS];

        for (int c = 0; c < VOXEL_CHUNKS; c++)
        {
            chunks[c] = buildSingleVoxelChunk(owner, c, sites[c]);
        }

        return chunks;
    }


    private static VoxelChunk buildSingleVoxelChunk(int[][][] owner, int chunkIdx, float[] fallbackSite)
    {
        List<VoxelQuad> quads = new ArrayList<>();
        float sumX = 0F;
        float sumY = 0F;
        float sumZ = 0F;
        int count = 0;

        for (int x = 0; x < VOXEL_RES; x++)
        {
            for (int y = 0; y < VOXEL_RES; y++)
            {
                for (int z = 0; z < VOXEL_RES; z++)
                {
                    if (owner[x][y][z] != chunkIdx)
                    {
                        continue;
                    }

                    sumX += (x + 0.5F) * VOXEL_STEP;
                    sumY += (y + 0.5F) * VOXEL_STEP;
                    sumZ += (z + 0.5F) * VOXEL_STEP;
                    count++;

                    for (Direction dir : Direction.values())
                    {
                        int nx = x + dir.getOffsetX();
                        int ny = y + dir.getOffsetY();
                        int nz = z + dir.getOffsetZ();

                        if (nx >= 0 && nx < VOXEL_RES && ny >= 0 && ny < VOXEL_RES && nz >= 0 && nz < VOXEL_RES
                            && owner[nx][ny][nz] == chunkIdx)
                        {
                            continue;
                        }

                        boolean positive = dir.getDirection() == Direction.AxisDirection.POSITIVE;
                        int axis = dir.getAxis().ordinal();
                        int coord = axis == 0 ? x : (axis == 1 ? y : z);
                        float plane = (coord + (positive ? 1 : 0)) * VOXEL_STEP;

                        quads.add(new VoxelQuad(dir, plane, x * VOXEL_STEP, y * VOXEL_STEP, z * VOXEL_STEP, VOXEL_STEP));
                    }
                }
            }
        }

        float cx = count > 0 ? sumX / count : fallbackSite[0];
        float cy = count > 0 ? sumY / count : fallbackSite[1];
        float cz = count > 0 ? sumZ / count : fallbackSite[2];

        return new VoxelChunk(cx, cy, cz, quads.toArray(new VoxelQuad[0]));
    }


    private static ParticlePebble[] buildParticleVariant(int variant)
    {
        ParticlePebble[] pebbles = new ParticlePebble[PARTICLE_COUNT];
        int idx = 0;

        for (int gx = 0; gx < 3; gx++)
        {
            for (int gy = 0; gy < 3; gy++)
            {
                for (int gz = 0; gz < 3; gz++)
                {
                    float size = 0.12F + hash01(variant + 17, idx, 0) * 0.08F;
                    float half = size * 0.5F;
                    float cx = clamp((gx + 0.5F) / 3F + (hash01(variant + 17, idx, 1) - 0.5F) * 0.16F, half + 0.02F, 1F - half - 0.02F);
                    float cy = clamp((gy + 0.5F) / 3F + (hash01(variant + 17, idx, 2) - 0.5F) * 0.16F, half + 0.02F, 1F - half - 0.02F);
                    float cz = clamp((gz + 0.5F) / 3F + (hash01(variant + 17, idx, 3) - 0.5F) * 0.16F, half + 0.02F, 1F - half - 0.02F);
                    float uvA0 = hash01(variant + 31, idx, 4) * (1F - size);
                    float uvB0 = hash01(variant + 31, idx, 5) * (1F - size);

                    pebbles[idx++] = new ParticlePebble(cx, cy, cz, size, uvA0, uvB0);
                }
            }
        }

        return pebbles;
    }


    private static Direction dominantDirection(float nx, float ny, float nz)
    {
        float ax = Math.abs(nx);
        float ay = Math.abs(ny);
        float az = Math.abs(nz);

        if (ax >= ay && ax >= az)
        {
            return nx >= 0F ? Direction.EAST : Direction.WEST;
        }

        if (ay >= ax && ay >= az)
        {
            return ny >= 0F ? Direction.UP : Direction.DOWN;
        }

        return nz >= 0F ? Direction.SOUTH : Direction.NORTH;
    }


    private static void addUnique(List<float[]> list, float[] point)
    {
        for (float[] existing : list)
        {
            float dx = existing[0] - point[0];
            float dy = existing[1] - point[1];
            float dz = existing[2] - point[2];

            if (dx * dx + dy * dy + dz * dz <= DEDUP_EPS_SQ)
            {
                return;
            }
        }

        list.add(point);
    }


    private static float hash01(int a, int b, int c)
    {
        int h = a * 374761393 + b * 668265263 + c * 1442695041 + 0x27D4EB2D;

        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);

        return (h & 0x7FFFFFFF) / 2147483648F;
    }


    private static float clamp(float value, float min, float max)
    {
        return Math.max(min, Math.min(max, value));
    }


    private static final class PolyFace
    {
        final float[][] verts;
        final float nx;
        final float ny;
        final float nz;

        PolyFace(float[][] verts, float nx, float ny, float nz)
        {
            this.verts = verts;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
        }
    }


    public static final class VoronoiFace
    {
        public final float[] x;
        public final float[] y;
        public final float[] z;
        public final float nx;
        public final float ny;
        public final float nz;
        public final Direction uvDir;

        public VoronoiFace(float[] x, float[] y, float[] z, float nx, float ny, float nz, Direction uvDir)
        {
            this.x = x;
            this.y = y;
            this.z = z;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.uvDir = uvDir;
        }
    }


    public static final class VoronoiShard
    {
        public final float cx;
        public final float cy;
        public final float cz;
        public final VoronoiFace[] faces;

        public VoronoiShard(float cx, float cy, float cz, VoronoiFace[] faces)
        {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.faces = faces;
        }
    }


    public static final class VoxelQuad
    {
        public final Direction dir;
        public final float plane;
        public final float x;
        public final float y;
        public final float z;
        public final float size;

        public VoxelQuad(Direction dir, float plane, float x, float y, float z, float size)
        {
            this.dir = dir;
            this.plane = plane;
            this.x = x;
            this.y = y;
            this.z = z;
            this.size = size;
        }
    }


    public static final class VoxelChunk
    {
        public final float cx;
        public final float cy;
        public final float cz;
        public final VoxelQuad[] quads;

        public VoxelChunk(float cx, float cy, float cz, VoxelQuad[] quads)
        {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.quads = quads;
        }
    }


    public static final class ParticlePebble
    {
        public final float cx;
        public final float cy;
        public final float cz;
        public final float size;
        public final float uvA0;
        public final float uvB0;

        public ParticlePebble(float cx, float cy, float cz, float size, float uvA0, float uvB0)
        {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.size = size;
            this.uvA0 = uvA0;
            this.uvB0 = uvB0;
        }
    }
}
