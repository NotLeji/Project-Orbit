package mchorse.bbs_mod.vfx.destruction;

import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java deterministic 3D mesh fracturer (no GL or Minecraft client dependencies).
 * Supports Voronoi solid-capped shards, voxelized grid chunks, polygon slivers,
 * dust/pebble micro-chunks, and bone/limb separation.
 */
public final class MeshFractureEngine
{
    public static final int MAX_CLIP_TRIANGLES = 12_000;
    private static final int MAX_VORONOI_NEIGHBORS = 12;
    private static final float PLANE_EPS = 1e-5F;
    private static final float MIN_EXTENT = 0.015F;
    private static final float POLYGON_THICKNESS = 0.008F;
    private static final float CAP_INSET = 0.0025F;
    private static final float LIMB_CAP_OFFSET = 0.004F;


    /**
     * Fractures {@code mesh} using the requested style, piece count, seed, and jitter.
     */
    public static List<FractureShard> fracture(RawMesh mesh, int style, int pieceCount, int seed, float jitter)
    {
        if (mesh == null || mesh.triangles.isEmpty())
        {
            return new ArrayList<>();
        }

        int clampedStyle = Math.max(FormDestructionProperties.STYLE_VORONOI, Math.min(FormDestructionProperties.STYLE_LIMB, style));
        int maxPieces = clampedStyle == FormDestructionProperties.STYLE_PARTICLES
            ? FormDestructionProperties.MAX_PARTICLE_PIECES
            : FormDestructionProperties.MAX_SHARD_PIECES;
        int target = Math.max(FormDestructionProperties.MIN_PIECES, Math.min(maxPieces, pieceCount));
        float clampedJitter = Math.max(0F, Math.min(1F, jitter));

        if (clampedStyle == FormDestructionProperties.STYLE_LIMB)
        {
            List<FractureShard> limbs = fractureLimbs(mesh, seed);

            if (limbs.size() > 1)
            {
                return limbs;
            }

            clampedStyle = FormDestructionProperties.STYLE_VORONOI;
        }

        if (clampedStyle == FormDestructionProperties.STYLE_VOXEL)
        {
            return fractureVoxel(mesh, target, seed);
        }

        if (clampedStyle == FormDestructionProperties.STYLE_POLYGON)
        {
            return fracturePolygon(mesh, target, seed, clampedJitter);
        }

        if (clampedStyle == FormDestructionProperties.STYLE_PARTICLES)
        {
            return fractureParticles(mesh, target, seed, clampedJitter);
        }

        return fractureVoronoi(mesh, target, seed, clampedJitter);
    }


    private static List<FractureShard> fractureVoronoi(RawMesh mesh, int target, int seed, float jitter)
    {
        List<RawTriangle> source = ensureTriangleDensity(mesh.triangles, Math.min(target, 64));
        float[][] sites = pickSeedSites(source, target, seed, jitter, mesh);
        int siteCount = sites.length;

        if (siteCount == 0)
        {
            return new ArrayList<>();
        }

        if (source.size() > MAX_CLIP_TRIANGLES)
        {
            return fractureVoronoiFast(source, sites, mesh);
        }

        int[][] neighbors = buildNearestNeighbors(sites, MAX_VORONOI_NEIGHBORS);
        List<List<RawTriangle>> buckets = new ArrayList<>(siteCount);
        float[] distSq = new float[siteCount];

        for (int i = 0; i < siteCount; i++)
        {
            buckets.add(new ArrayList<>());
        }

        for (RawTriangle tri : source)
        {
            float cx = (tri.x0 + tri.x1 + tri.x2) / 3F;
            float cy = (tri.y0 + tri.y1 + tri.y2) / 3F;
            float cz = (tri.z0 + tri.z1 + tri.z2) / 3F;
            float radSq = maxVertexDistSq(tri, cx, cy, cz);
            float minDist = Float.POSITIVE_INFINITY;

            for (int i = 0; i < siteCount; i++)
            {
                float d = distSquared(cx, cy, cz, sites[i][0], sites[i][1], sites[i][2]);
                distSq[i] = d;

                if (d < minDist)
                {
                    minDist = d;
                }
            }

            float radius = (float) Math.sqrt(radSq);
            float cutoff = (float) Math.sqrt(minDist) + radius * 2.1F;
            float cutoffSq = cutoff * cutoff;

            for (int i = 0; i < siteCount; i++)
            {
                if (distSq[i] <= cutoffSq)
                {
                    buckets.get(i).add(tri);
                }
            }
        }

        List<FractureShard> shards = new ArrayList<>();

        for (int i = 0; i < siteCount; i++)
        {
            List<RawTriangle> nearby = buckets.get(i);

            if (nearby.isEmpty())
            {
                continue;
            }

            int[] nbrs = neighbors[i];
            float[][] planes = new float[nbrs.length][4];

            for (int p = 0; p < nbrs.length; p++)
            {
                int j = nbrs[p];
                float nx = sites[j][0] - sites[i][0];
                float ny = sites[j][1] - sites[i][1];
                float nz = sites[j][2] - sites[i][2];
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                if (len < 1e-6F)
                {
                    planes[p][0] = 0F;
                    planes[p][1] = 1F;
                    planes[p][2] = 0F;
                    planes[p][3] = Float.POSITIVE_INFINITY;
                }
                else
                {
                    nx /= len;
                    ny /= len;
                    nz /= len;
                    float mx = (sites[i][0] + sites[j][0]) * 0.5F;
                    float my = (sites[i][1] + sites[j][1]) * 0.5F;
                    float mz = (sites[i][2] + sites[j][2]) * 0.5F;

                    planes[p][0] = nx;
                    planes[p][1] = ny;
                    planes[p][2] = nz;
                    planes[p][3] = nx * mx + ny * my + nz * mz;
                }
            }

            FractureShard shard = clipBucketToPlanes(shards.size(), nearby, planes, true);

            if (shard != null)
            {
                shards.add(shard);
            }
        }

        if (shards.isEmpty())
        {
            return fractureVoronoiFast(source, sites, mesh);
        }

        return shards;
    }


    private static List<FractureShard> fractureVoronoiFast(List<RawTriangle> source, float[][] sites, RawMesh mesh)
    {
        int siteCount = sites.length;
        List<List<RawTriangle>> buckets = new ArrayList<>(siteCount);

        for (int i = 0; i < siteCount; i++)
        {
            buckets.add(new ArrayList<>());
        }

        for (RawTriangle tri : source)
        {
            float cx = (tri.x0 + tri.x1 + tri.x2) / 3F;
            float cy = (tri.y0 + tri.y1 + tri.y2) / 3F;
            float cz = (tri.z0 + tri.z1 + tri.z2) / 3F;
            int best = 0;
            float bestDist = Float.POSITIVE_INFINITY;

            for (int i = 0; i < siteCount; i++)
            {
                float d = distSquared(cx, cy, cz, sites[i][0], sites[i][1], sites[i][2]);

                if (d < bestDist)
                {
                    bestDist = d;
                    best = i;
                }
            }

            buckets.get(best).add(tri);
        }

        List<FractureShard> shards = new ArrayList<>();

        for (int i = 0; i < siteCount; i++)
        {
            List<RawTriangle> ext = buckets.get(i);

            if (ext.isEmpty())
            {
                continue;
            }

            shards.add(buildShard(shards.size(), ext, buildShellBackCaps(ext)));
        }

        return shards;
    }


    private static List<FractureShard> fractureVoxel(RawMesh mesh, int target, int seed)
    {
        float sx = Math.max(MIN_EXTENT, mesh.maxX - mesh.minX);
        float sy = Math.max(MIN_EXTENT, mesh.maxY - mesh.minY);
        float sz = Math.max(MIN_EXTENT, mesh.maxZ - mesh.minZ);
        float volume = Math.max(1e-6F, sx * sy * sz);
        float cellSize = (float) Math.cbrt(volume / Math.max(4, target));
        int nx = Math.max(1, Math.min(16, Math.round(sx / cellSize)));
        int ny = Math.max(1, Math.min(16, Math.round(sy / cellSize)));
        int nz = Math.max(1, Math.min(16, Math.round(sz / cellSize)));

        float dx = sx / nx;
        float dy = sy / ny;
        float dz = sz / nz;

        List<RawTriangle> source = ensureTriangleDensity(mesh.triangles, Math.min(target, 48));
        Map<Long, List<RawTriangle>> occupied = new HashMap<>();

        for (RawTriangle tri : source)
        {
            float tMinX = Math.min(tri.x0, Math.min(tri.x1, tri.x2));
            float tMaxX = Math.max(tri.x0, Math.max(tri.x1, tri.x2));
            float tMinY = Math.min(tri.y0, Math.min(tri.y1, tri.y2));
            float tMaxY = Math.max(tri.y0, Math.max(tri.y1, tri.y2));
            float tMinZ = Math.min(tri.z0, Math.min(tri.z1, tri.z2));
            float tMaxZ = Math.max(tri.z0, Math.max(tri.z1, tri.z2));

            int ix0 = clampInt((int) Math.floor((tMinX - mesh.minX) / dx), 0, nx - 1);
            int ix1 = clampInt((int) Math.floor((tMaxX - mesh.minX) / dx), 0, nx - 1);
            int iy0 = clampInt((int) Math.floor((tMinY - mesh.minY) / dy), 0, ny - 1);
            int iy1 = clampInt((int) Math.floor((tMaxY - mesh.minY) / dy), 0, ny - 1);
            int iz0 = clampInt((int) Math.floor((tMinZ - mesh.minZ) / dz), 0, nz - 1);
            int iz1 = clampInt((int) Math.floor((tMaxZ - mesh.minZ) / dz), 0, nz - 1);

            for (int ix = ix0; ix <= ix1; ix++)
            {
                for (int iy = iy0; iy <= iy1; iy++)
                {
                    for (int iz = iz0; iz <= iz1; iz++)
                    {
                        long key = packCell(ix, iy, iz);
                        List<RawTriangle> list = occupied.computeIfAbsent(key, (k) -> new ArrayList<>());

                        list.add(tri);
                    }
                }
            }
        }

        List<FractureShard> shards = new ArrayList<>();
        boolean fastMode = source.size() > MAX_CLIP_TRIANGLES;

        for (Map.Entry<Long, List<RawTriangle>> entry : occupied.entrySet())
        {
            if (shards.size() >= FormDestructionProperties.MAX_SHARD_PIECES)
            {
                break;
            }

            long key = entry.getKey();
            int ix = (int) ((key >> 40) & 0xFFFF);
            int iy = (int) ((key >> 20) & 0xFFFF);
            int iz = (int) (key & 0xFFFF);
            float minX = mesh.minX + ix * dx;
            float maxX = minX + dx;
            float minY = mesh.minY + iy * dy;
            float maxY = minY + dy;
            float minZ = mesh.minZ + iz * dz;
            float maxZ = minZ + dz;

            if (fastMode)
            {
                List<RawTriangle> cellTris = new ArrayList<>();

                for (RawTriangle tri : entry.getValue())
                {
                    float cx = (tri.x0 + tri.x1 + tri.x2) / 3F;
                    float cy = (tri.y0 + tri.y1 + tri.y2) / 3F;
                    float cz = (tri.z0 + tri.z1 + tri.z2) / 3F;

                    if (cx >= minX && cx <= maxX && cy >= minY && cy <= maxY && cz >= minZ && cz <= maxZ)
                    {
                        cellTris.add(tri);
                    }
                }

                if (!cellTris.isEmpty())
                {
                    shards.add(buildShard(shards.size(), cellTris, buildBoxCap(minX, minY, minZ, maxX, maxY, maxZ, dominantRgb(cellTris))));
                }
            }
            else
            {
                float[][] planes = new float[][]
                {
                    {1F, 0F, 0F, maxX},
                    {-1F, 0F, 0F, -minX},
                    {0F, 1F, 0F, maxY},
                    {0F, -1F, 0F, -minY},
                    {0F, 0F, 1F, maxZ},
                    {0F, 0F, -1F, -minZ}
                };
                FractureShard shard = clipBucketToPlanes(shards.size(), entry.getValue(), planes, true);

                if (shard != null)
                {
                    shards.add(shard);
                }
            }
        }

        if (shards.isEmpty())
        {
            return fractureVoronoi(mesh, target, seed, 0F);
        }

        return shards;
    }


    private static List<FractureShard> fracturePolygon(RawMesh mesh, int target, int seed, float jitter)
    {
        List<RawTriangle> source = ensureTriangleDensity(mesh.triangles, target * 2);
        float[][] sites = pickSeedSites(source, target, seed, jitter, mesh);
        int siteCount = sites.length;
        List<List<RawTriangle>> buckets = new ArrayList<>(siteCount);

        for (int i = 0; i < siteCount; i++)
        {
            buckets.add(new ArrayList<>());
        }

        for (RawTriangle tri : source)
        {
            float cx = (tri.x0 + tri.x1 + tri.x2) / 3F;
            float cy = (tri.y0 + tri.y1 + tri.y2) / 3F;
            float cz = (tri.z0 + tri.z1 + tri.z2) / 3F;
            int best = 0;
            float bestDist = Float.POSITIVE_INFINITY;

            for (int i = 0; i < siteCount; i++)
            {
                float d = distSquared(cx, cy, cz, sites[i][0], sites[i][1], sites[i][2]);

                if (d < bestDist)
                {
                    bestDist = d;
                    best = i;
                }
            }

            buckets.get(best).add(tri);
        }

        List<FractureShard> shards = new ArrayList<>();

        for (int i = 0; i < siteCount; i++)
        {
            List<RawTriangle> ext = buckets.get(i);

            if (ext.isEmpty())
            {
                continue;
            }

            shards.add(buildShard(shards.size(), ext, buildShellBackCaps(ext)));
        }

        return shards;
    }


    private static List<FractureShard> fractureParticles(RawMesh mesh, int target, int seed, float jitter)
    {
        List<RawTriangle> source = mesh.triangles;
        float[] cumArea = new float[source.size()];
        float totalArea = 0F;

        for (int i = 0; i < source.size(); i++)
        {
            totalArea += Math.max(1e-5F, source.get(i).area());
            cumArea[i] = totalArea;
        }

        float sx = Math.max(MIN_EXTENT, mesh.maxX - mesh.minX);
        float sy = Math.max(MIN_EXTENT, mesh.maxY - mesh.minY);
        float sz = Math.max(MIN_EXTENT, mesh.maxZ - mesh.minZ);
        float baseSize = (float) Math.cbrt(Math.max(1e-4F, sx * sy * sz) / Math.max(8, target)) * 0.42F;

        baseSize = Math.max(0.025F, Math.min(0.18F, baseSize));

        List<FractureShard> shards = new ArrayList<>(target);

        for (int i = 0; i < target; i++)
        {
            int h = hashInt(seed, i);
            float pick = hash01(h, 1) * totalArea;
            int triIdx = Arrays.binarySearch(cumArea, pick);

            if (triIdx < 0)
            {
                triIdx = Math.min(source.size() - 1, -triIdx - 1);
            }

            RawTriangle tri = source.get(triIdx);
            float r1 = (float) Math.sqrt(hash01(h, 2));
            float r2 = hash01(h, 3);
            float w0 = 1F - r1;
            float w1 = r1 * (1F - r2);
            float w2 = r1 * r2;
            float px = tri.x0 * w0 + tri.x1 * w1 + tri.x2 * w2;
            float py = tri.y0 * w0 + tri.y1 * w1 + tri.y2 * w2;
            float pz = tri.z0 * w0 + tri.z1 * w1 + tri.z2 * w2;
            float scaleMul = 1F + (hash01(h, 4) - 0.5F) * 0.9F * (0.3F + jitter * 0.7F);
            float hx = baseSize * scaleMul * (0.75F + hash01(h, 5) * 0.5F);
            float hy = baseSize * scaleMul * (0.75F + hash01(h, 6) * 0.5F);
            float hz = baseSize * scaleMul * (0.75F + hash01(h, 7) * 0.5F);
            float u = tri.u0 * w0 + tri.u1 * w1 + tri.u2 * w2;
            float v = tri.v0 * w0 + tri.v1 * w1 + tri.v2 * w2;

            List<RawTriangle> cube = buildTexturedBox(px, py, pz, hx, hy, hz, u, v, tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb);

            shards.add(buildShard(shards.size(), cube, new ArrayList<>()));
        }

        return shards;
    }


    private static List<FractureShard> fractureLimbs(RawMesh mesh, int seed)
    {
        Map<Integer, List<RawTriangle>> byBone = new HashMap<>();

        for (RawTriangle tri : mesh.triangles)
        {
            int key = tri.boneId >= 0 ? tri.boneId : 0;

            byBone.computeIfAbsent(key, (k) -> new ArrayList<>()).add(tri);
        }

        List<FractureShard> shards = new ArrayList<>();
        List<Integer> keys = new ArrayList<>(byBone.keySet());

        keys.sort(Comparator.naturalOrder());

        for (int boneId : keys)
        {
            List<RawTriangle> tris = byBone.get(boneId);

            if (tris.isEmpty())
            {
                continue;
            }

            String boneName = boneId >= 0 && boneId < mesh.boneNames.size() ? mesh.boneNames.get(boneId) : "";
            List<RawTriangle> caps = buildLimbSeamCaps(tris, dominantRgb(tris), boneId, boneName);

            shards.add(buildShard(shards.size(), tris, caps, boneId));
        }

        return shards;
    }


    private static List<RawTriangle> buildLimbSeamCaps(List<RawTriangle> tris, int rgb, int boneId, String boneName)
    {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (RawTriangle tri : tris)
        {
            minX = Math.min(minX, Math.min(tri.x0, Math.min(tri.x1, tri.x2)));
            minY = Math.min(minY, Math.min(tri.y0, Math.min(tri.y1, tri.y2)));
            minZ = Math.min(minZ, Math.min(tri.z0, Math.min(tri.z1, tri.z2)));
            maxX = Math.max(maxX, Math.max(tri.x0, Math.max(tri.x1, tri.x2)));
            maxY = Math.max(maxY, Math.max(tri.y0, Math.max(tri.y1, tri.y2)));
            maxZ = Math.max(maxZ, Math.max(tri.z0, Math.max(tri.z1, tri.z2)));
        }

        float cx = (minX + maxX) * 0.5F;
        float cz = (minZ + maxZ) * 0.5F;
        float hx = Math.max(0.01F, (maxX - minX) * 0.45F);
        float hz = Math.max(0.01F, (maxZ - minZ) * 0.45F);
        String lower = boneName == null ? "" : boneName.toLowerCase(Locale.ROOT);
        boolean isHead = lower.contains("head") || lower.contains("hat");
        float ySeam = isHead ? minY - LIMB_CAP_OFFSET : maxY + LIMB_CAP_OFFSET;
        float ny = isHead ? -1F : 1F;
        int color = 0xFF000000 | rgb;
        List<RawTriangle> caps = new ArrayList<>(2);

        if (isHead)
        {
            caps.add(new RawTriangle(
                cx - hx, ySeam, cz - hz,
                cx + hx, ySeam, cz + hz,
                cx + hx, ySeam, cz - hz,
                0F, ny, 0F, 0F, ny, 0F, 0F, ny, 0F,
                0F, 0F, 1F, 1F, 1F, 0F,
                color, -1, boneId, rgb
            ));
            caps.add(new RawTriangle(
                cx - hx, ySeam, cz - hz,
                cx - hx, ySeam, cz + hz,
                cx + hx, ySeam, cz + hz,
                0F, ny, 0F, 0F, ny, 0F, 0F, ny, 0F,
                0F, 0F, 0F, 1F, 1F, 1F,
                color, -1, boneId, rgb
            ));
        }
        else
        {
            caps.add(new RawTriangle(
                cx - hx, ySeam, cz - hz,
                cx + hx, ySeam, cz - hz,
                cx + hx, ySeam, cz + hz,
                0F, ny, 0F, 0F, ny, 0F, 0F, ny, 0F,
                0F, 0F, 1F, 0F, 1F, 1F,
                color, -1, boneId, rgb
            ));
            caps.add(new RawTriangle(
                cx - hx, ySeam, cz - hz,
                cx + hx, ySeam, cz + hz,
                cx - hx, ySeam, cz + hz,
                0F, ny, 0F, 0F, ny, 0F, 0F, ny, 0F,
                0F, 0F, 1F, 1F, 0F, 1F,
                color, -1, boneId, rgb
            ));
        }

        return caps;
    }


    private static FractureShard clipBucketToPlanes(int shardId, List<RawTriangle> nearby, float[][] planes, boolean generateCaps)
    {
        List<RawTriangle> exterior = new ArrayList<>();
        List<List<float[]>> planePoints = new ArrayList<>(planes.length);

        for (int p = 0; p < planes.length; p++)
        {
            planePoints.add(generateCaps ? new ArrayList<>() : null);
        }

        for (RawTriangle tri : nearby)
        {
            List<ClipVertex> poly = new ArrayList<>(6);

            poly.add(new ClipVertex(tri.x0, tri.y0, tri.z0, tri.nx0, tri.ny0, tri.nz0, tri.u0, tri.v0));
            poly.add(new ClipVertex(tri.x1, tri.y1, tri.z1, tri.nx1, tri.ny1, tri.nz1, tri.u1, tri.v1));
            poly.add(new ClipVertex(tri.x2, tri.y2, tri.z2, tri.nx2, tri.ny2, tri.nz2, tri.u2, tri.v2));

            for (int p = 0; p < planes.length && poly.size() >= 3; p++)
            {
                float[] plane = planes[p];

                if (!Float.isFinite(plane[3]))
                {
                    continue;
                }

                poly = clipPolygon(poly, plane[0], plane[1], plane[2], plane[3]);
            }

            if (poly.size() < 3)
            {
                continue;
            }

            ClipVertex a = poly.get(0);
            boolean emittedAny = false;

            for (int k = 1; k < poly.size() - 1; k++)
            {
                ClipVertex b = poly.get(k);
                ClipVertex c = poly.get(k + 1);
                RawTriangle emitted = new RawTriangle(
                    a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z,
                    a.nx, a.ny, a.nz, b.nx, b.ny, b.nz, c.nx, c.ny, c.nz,
                    a.u, a.v, b.u, b.v, c.u, c.v,
                    tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb
                );

                if (emitted.area() > 1e-6F)
                {
                    exterior.add(emitted);
                    emittedAny = true;
                }
            }

            if (generateCaps && emittedAny)
            {
                /* Collect cap points solely from surviving shard vertices so later planes cannot leave protruding hull points. */
                for (int p = 0; p < planes.length; p++)
                {
                    float[] plane = planes[p];

                    if (!Float.isFinite(plane[3]))
                    {
                        continue;
                    }

                    List<float[]> pts = planePoints.get(p);

                    for (ClipVertex v : poly)
                    {
                        if (Math.abs(plane[0] * v.x + plane[1] * v.y + plane[2] * v.z - plane[3]) <= 1e-4F)
                        {
                            pts.add(new float[] {v.x, v.y, v.z});
                        }
                    }
                }
            }
        }

        if (exterior.isEmpty())
        {
            return null;
        }

        int rgb = dominantRgb(exterior);
        int boneId = dominantBoneId(exterior);
        List<RawTriangle> caps = new ArrayList<>();

        if (generateCaps)
        {
            for (int p = 0; p < planes.length; p++)
            {
                List<float[]> pts = planePoints.get(p);

                if (pts != null && pts.size() >= 3)
                {
                    triangulatePlaneCap(pts, planes[p][0], planes[p][1], planes[p][2], rgb, boneId, caps);
                }
            }
        }

        return buildShard(shardId, exterior, caps, boneId);
    }


    private static List<ClipVertex> clipPolygon(List<ClipVertex> input, float nx, float ny, float nz, float d)
    {
        List<ClipVertex> output = new ArrayList<>(input.size() + 1);
        int size = input.size();

        for (int i = 0; i < size; i++)
        {
            ClipVertex curr = input.get(i);
            ClipVertex prev = input.get((i + size - 1) % size);
            float dc = nx * curr.x + ny * curr.y + nz * curr.z - d;
            float dp = nx * prev.x + ny * prev.y + nz * prev.z - d;
            boolean currIn = dc <= PLANE_EPS;
            boolean prevIn = dp <= PLANE_EPS;

            if (currIn != prevIn)
            {
                float denom = dp - dc;
                float t = Math.abs(denom) < 1e-8F ? 0.5F : Math.max(0F, Math.min(1F, dp / denom));

                output.add(lerpVertex(prev, curr, t));
            }

            if (currIn)
            {
                output.add(curr);
            }
        }

        return output;
    }


    /**
     * Projects cut intersection points onto the plane basis, builds a 2D convex hull,
     * and emits outward-facing solid interior cap triangles.
     */
    private static void triangulatePlaneCap(List<float[]> pts, float nx, float ny, float nz, int rgb, int boneId, List<RawTriangle> out)
    {
        float refX = Math.abs(ny) < 0.9F ? 0F : 1F;
        float refY = Math.abs(ny) < 0.9F ? 1F : 0F;
        float refZ = 0F;

        float tx = refY * nz - refZ * ny;
        float ty = refZ * nx - refX * nz;
        float tz = refX * ny - refY * nx;
        float tLen = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);

        if (tLen < 1e-6F)
        {
            return;
        }

        tx /= tLen;
        ty /= tLen;
        tz /= tLen;

        float bx = ny * tz - nz * ty;
        float by = nz * tx - nx * tz;
        float bz = nx * ty - ny * tx;
        float[] origin = pts.get(0);
        float[][] p2d = new float[pts.size()][5];

        for (int i = 0; i < pts.size(); i++)
        {
            float[] p = pts.get(i);
            float dx = p[0] - origin[0];
            float dy = p[1] - origin[1];
            float dz = p[2] - origin[2];

            p2d[i][0] = dx * tx + dy * ty + dz * tz;
            p2d[i][1] = dx * bx + dy * by + dz * bz;
            p2d[i][2] = p[0];
            p2d[i][3] = p[1];
            p2d[i][4] = p[2];
        }

        List<float[]> hull = convexHull2D(p2d);

        if (hull.size() < 3)
        {
            return;
        }

        float cx = 0F;
        float cy = 0F;
        float cz = 0F;

        for (float[] v : hull)
        {
            cx += v[2];
            cy += v[3];
            cz += v[4];
        }

        float inv = 1F / hull.size();

        cx *= inv;
        cy *= inv;
        cz *= inv;

        float ox = -nx * CAP_INSET;
        float oy = -ny * CAP_INSET;
        float oz = -nz * CAP_INSET;
        int argb = 0xFF000000 | rgb;

        for (int i = 0; i < hull.size(); i++)
        {
            float[] a = hull.get(i);
            float[] b = hull.get((i + 1) % hull.size());

            RawTriangle cap = new RawTriangle(
                cx + ox, cy + oy, cz + oz,
                a[2] + ox, a[3] + oy, a[4] + oz,
                b[2] + ox, b[3] + oy, b[4] + oz,
                nx, ny, nz, nx, ny, nz, nx, ny, nz,
                0.5F, 0.5F, 0.5F + a[0], 0.5F + a[1], 0.5F + b[0], 0.5F + b[1],
                argb, -1, boneId, rgb
            );

            if (cap.area() > 1e-6F)
            {
                out.add(cap);
            }
        }
    }


    private static List<float[]> convexHull2D(float[][] points)
    {
        Arrays.sort(points, (a, b) ->
        {
            int cmp = Float.compare(a[0], b[0]);

            return cmp != 0 ? cmp : Float.compare(a[1], b[1]);
        });

        List<float[]> unique = new ArrayList<>(points.length);

        for (float[] p : points)
        {
            if (unique.isEmpty())
            {
                unique.add(p);
                continue;
            }

            float[] last = unique.get(unique.size() - 1);

            if (Math.abs(p[0] - last[0]) > 1e-4F || Math.abs(p[1] - last[1]) > 1e-4F)
            {
                unique.add(p);
            }
        }

        if (unique.size() < 3)
        {
            return unique;
        }

        List<float[]> lower = new ArrayList<>();

        for (float[] p : unique)
        {
            while (lower.size() >= 2 && cross2D(lower.get(lower.size() - 2), lower.get(lower.size() - 1), p) <= 0F)
            {
                lower.remove(lower.size() - 1);
            }

            lower.add(p);
        }

        List<float[]> upper = new ArrayList<>();

        for (int i = unique.size() - 1; i >= 0; i--)
        {
            float[] p = unique.get(i);

            while (upper.size() >= 2 && cross2D(upper.get(upper.size() - 2), upper.get(upper.size() - 1), p) <= 0F)
            {
                upper.remove(upper.size() - 1);
            }

            upper.add(p);
        }

        lower.remove(lower.size() - 1);
        upper.remove(upper.size() - 1);
        lower.addAll(upper);

        return lower;
    }


    private static float cross2D(float[] o, float[] a, float[] b)
    {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }


    private static List<RawTriangle> buildShellBackCaps(List<RawTriangle> ext)
    {
        List<RawTriangle> caps = new ArrayList<>(ext.size());
        int rgb = dominantRgb(ext);

        for (RawTriangle tri : ext)
        {
            float ox = -tri.nx0 * POLYGON_THICKNESS;
            float oy = -tri.ny0 * POLYGON_THICKNESS;
            float oz = -tri.nz0 * POLYGON_THICKNESS;

            caps.add(new RawTriangle(
                tri.x0 + ox, tri.y0 + oy, tri.z0 + oz,
                tri.x2 + ox, tri.y2 + oy, tri.z2 + oz,
                tri.x1 + ox, tri.y1 + oy, tri.z1 + oz,
                -tri.nx0, -tri.ny0, -tri.nz0,
                -tri.nx2, -tri.ny2, -tri.nz2,
                -tri.nx1, -tri.ny1, -tri.nz1,
                tri.u0, tri.v0, tri.u2, tri.v2, tri.u1, tri.v1,
                0xFF000000 | rgb, -1, tri.boneId, rgb
            ));
        }

        return caps;
    }


    private static List<RawTriangle> buildBoxCap(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, int rgb)
    {
        return buildBoxCap(minX, minY, minZ, maxX, maxY, maxZ, rgb, -1);
    }


    private static List<RawTriangle> buildBoxCap(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, int rgb, int boneId)
    {
        float cx = (minX + maxX) * 0.5F;
        float cy = (minY + maxY) * 0.5F;
        float cz = (minZ + maxZ) * 0.5F;
        float hx = Math.max(0.01F, (maxX - minX) * 0.5F);
        float hy = Math.max(0.01F, (maxY - minY) * 0.5F);
        float hz = Math.max(0.01F, (maxZ - minZ) * 0.5F);

        return buildTexturedBox(cx, cy, cz, hx, hy, hz, 0.5F, 0.5F, 0xFF000000 | rgb, -1, boneId, rgb);
    }


    private static List<RawTriangle> buildTexturedBox(float cx, float cy, float cz, float hx, float hy, float hz,
        float u, float v, int argb, int batchIndex, int boneId, int avgRgb)
    {
        float x0 = cx - hx;
        float x1 = cx + hx;
        float y0 = cy - hy;
        float y1 = cy + hy;
        float z0 = cz - hz;
        float z1 = cz + hz;
        List<RawTriangle> out = new ArrayList<>(12);

        addQuad(out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0F, 0F, 1F, u, v, argb, batchIndex, boneId, avgRgb);
        addQuad(out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0F, 0F, -1F, u, v, argb, batchIndex, boneId, avgRgb);
        addQuad(out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1F, 0F, 0F, u, v, argb, batchIndex, boneId, avgRgb);
        addQuad(out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1F, 0F, 0F, u, v, argb, batchIndex, boneId, avgRgb);
        addQuad(out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0F, 1F, 0F, u, v, argb, batchIndex, boneId, avgRgb);
        addQuad(out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0F, -1F, 0F, u, v, argb, batchIndex, boneId, avgRgb);

        return out;
    }


    private static void addQuad(List<RawTriangle> out,
        float x0, float y0, float z0, float x1, float y1, float z1,
        float x2, float y2, float z2, float x3, float y3, float z3,
        float nx, float ny, float nz, float u, float v, int argb, int batchIndex, int boneId, int avgRgb)
    {
        out.add(new RawTriangle(x0, y0, z0, x1, y1, z1, x2, y2, z2, nx, ny, nz, nx, ny, nz, nx, ny, nz, u, v, u, v, u, v, argb, batchIndex, boneId, avgRgb));
        out.add(new RawTriangle(x0, y0, z0, x2, y2, z2, x3, y3, z3, nx, ny, nz, nx, ny, nz, nx, ny, nz, u, v, u, v, u, v, argb, batchIndex, boneId, avgRgb));
    }


    private static List<RawTriangle> ensureTriangleDensity(List<RawTriangle> input, int minCount)
    {
        if (input.size() >= minCount || input.size() >= MAX_CLIP_TRIANGLES)
        {
            return input;
        }

        List<RawTriangle> work = new ArrayList<>(input);

        while (work.size() < minCount && work.size() < 4096)
        {
            int nextSize = work.size();
            List<RawTriangle> split = new ArrayList<>(nextSize * 2);

            for (RawTriangle tri : work)
            {
                if (split.size() + (nextSize - split.size() / 2) >= Math.max(minCount, 256))
                {
                    split.add(tri);
                    continue;
                }

                float mx01 = (tri.x0 + tri.x1) * 0.5F;
                float my01 = (tri.y0 + tri.y1) * 0.5F;
                float mz01 = (tri.z0 + tri.z1) * 0.5F;
                float nx01 = (tri.nx0 + tri.nx1) * 0.5F;
                float ny01 = (tri.ny0 + tri.ny1) * 0.5F;
                float nz01 = (tri.nz0 + tri.nz1) * 0.5F;
                float u01 = (tri.u0 + tri.u1) * 0.5F;
                float v01 = (tri.v0 + tri.v1) * 0.5F;

                float mx12 = (tri.x1 + tri.x2) * 0.5F;
                float my12 = (tri.y1 + tri.y2) * 0.5F;
                float mz12 = (tri.z1 + tri.z2) * 0.5F;
                float nx12 = (tri.nx1 + tri.nx2) * 0.5F;
                float ny12 = (tri.ny1 + tri.ny2) * 0.5F;
                float nz12 = (tri.nz1 + tri.nz2) * 0.5F;
                float u12 = (tri.u1 + tri.u2) * 0.5F;
                float v12 = (tri.v1 + tri.v2) * 0.5F;

                float mx20 = (tri.x2 + tri.x0) * 0.5F;
                float my20 = (tri.y2 + tri.y0) * 0.5F;
                float mz20 = (tri.z2 + tri.z0) * 0.5F;
                float nx20 = (tri.nx2 + tri.nx0) * 0.5F;
                float ny20 = (tri.ny2 + tri.ny0) * 0.5F;
                float nz20 = (tri.nz2 + tri.nz0) * 0.5F;
                float u20 = (tri.u2 + tri.u0) * 0.5F;
                float v20 = (tri.v2 + tri.v0) * 0.5F;

                split.add(new RawTriangle(tri.x0, tri.y0, tri.z0, mx01, my01, mz01, mx20, my20, mz20, tri.nx0, tri.ny0, tri.nz0, nx01, ny01, nz01, nx20, ny20, nz20, tri.u0, tri.v0, u01, v01, u20, v20, tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb));
                split.add(new RawTriangle(mx01, my01, mz01, tri.x1, tri.y1, tri.z1, mx12, my12, mz12, nx01, ny01, nz01, tri.nx1, tri.ny1, tri.nz1, nx12, ny12, nz12, u01, v01, tri.u1, tri.v1, u12, v12, tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb));
                split.add(new RawTriangle(mx20, my20, mz20, mx12, my12, mz12, tri.x2, tri.y2, tri.z2, nx20, ny20, nz20, nx12, ny12, nz12, tri.nx2, tri.ny2, tri.nz2, u20, v20, u12, v12, tri.u2, tri.v2, tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb));
                split.add(new RawTriangle(mx01, my01, mz01, mx12, my12, mz12, mx20, my20, mz20, nx01, ny01, nz01, nx12, ny12, nz12, nx20, ny20, nz20, u01, v01, u12, v12, u20, v20, tri.argb, tri.batchIndex, tri.boneId, tri.avgRgb));
            }

            if (split.size() == work.size())
            {
                break;
            }

            work = split;
        }

        return work;
    }


    private static float[][] pickSeedSites(List<RawTriangle> source, int target, int seed, float jitter, RawMesh mesh)
    {
        int count = Math.min(target, Math.max(1, source.size()));
        float[][] sites = new float[count][3];
        float[] minDist = new float[source.size()];
        float span = Math.max(MIN_EXTENT, Math.max(mesh.maxX - mesh.minX, Math.max(mesh.maxY - mesh.minY, mesh.maxZ - mesh.minZ)));
        float jAmp = span * 0.04F * jitter;

        Arrays.fill(minDist, Float.POSITIVE_INFINITY);

        int firstIdx = Math.floorMod(hashInt(seed, 0), source.size());
        RawTriangle first = source.get(firstIdx);

        sites[0][0] = (first.x0 + first.x1 + first.x2) / 3F;
        sites[0][1] = (first.y0 + first.y1 + first.y2) / 3F;
        sites[0][2] = (first.z0 + first.z1 + first.z2) / 3F;

        for (int s = 1; s < count; s++)
        {
            float px = sites[s - 1][0];
            float py = sites[s - 1][1];
            float pz = sites[s - 1][2];
            int bestIdx = 0;
            float bestDist = -1F;

            for (int i = 0; i < source.size(); i++)
            {
                RawTriangle tri = source.get(i);
                float cx = (tri.x0 + tri.x1 + tri.x2) / 3F;
                float cy = (tri.y0 + tri.y1 + tri.y2) / 3F;
                float cz = (tri.z0 + tri.z1 + tri.z2) / 3F;
                float d = distSquared(cx, cy, cz, px, py, pz);

                if (d < minDist[i])
                {
                    minDist[i] = d;
                }

                float score = minDist[i] * (0.85F + hash01(hashInt(seed, s * 31 + i), 9) * 0.3F * jitter);

                if (score > bestDist)
                {
                    bestDist = score;
                    bestIdx = i;
                }
            }

            RawTriangle chosen = source.get(bestIdx);
            int h = hashInt(seed, s);

            sites[s][0] = (chosen.x0 + chosen.x1 + chosen.x2) / 3F + (hash01(h, 1) - 0.5F) * jAmp;
            sites[s][1] = (chosen.y0 + chosen.y1 + chosen.y2) / 3F + (hash01(h, 2) - 0.5F) * jAmp;
            sites[s][2] = (chosen.z0 + chosen.z1 + chosen.z2) / 3F + (hash01(h, 3) - 0.5F) * jAmp;
        }

        return sites;
    }


    private static int[][] buildNearestNeighbors(float[][] sites, int maxNeighbors)
    {
        int n = sites.length;
        int k = Math.min(maxNeighbors, Math.max(0, n - 1));
        int[][] result = new int[n][k];
        Integer[] order = new Integer[n];

        for (int i = 0; i < n; i++)
        {
            order[i] = i;
        }

        for (int i = 0; i < n; i++)
        {
            float sx = sites[i][0];
            float sy = sites[i][1];
            float sz = sites[i][2];
            float[] dists = new float[n];

            for (int j = 0; j < n; j++)
            {
                dists[j] = j == i ? Float.POSITIVE_INFINITY : distSquared(sx, sy, sz, sites[j][0], sites[j][1], sites[j][2]);
            }

            Arrays.sort(order, Comparator.comparingDouble((idx) -> dists[idx]));

            for (int m = 0; m < k; m++)
            {
                result[i][m] = order[m];
            }
        }

        return result;
    }


    private static FractureShard buildShard(int id, List<RawTriangle> exterior, List<RawTriangle> caps)
    {
        return buildShard(id, exterior, caps, dominantBoneId(exterior));
    }


    private static FractureShard buildShard(int id, List<RawTriangle> exterior, List<RawTriangle> caps, int boneId)
    {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (RawTriangle tri : exterior)
        {
            minX = Math.min(minX, Math.min(tri.x0, Math.min(tri.x1, tri.x2)));
            minY = Math.min(minY, Math.min(tri.y0, Math.min(tri.y1, tri.y2)));
            minZ = Math.min(minZ, Math.min(tri.z0, Math.min(tri.z1, tri.z2)));
            maxX = Math.max(maxX, Math.max(tri.x0, Math.max(tri.x1, tri.x2)));
            maxY = Math.max(maxY, Math.max(tri.y0, Math.max(tri.y1, tri.y2)));
            maxZ = Math.max(maxZ, Math.max(tri.z0, Math.max(tri.z1, tri.z2)));
        }

        float cx = (minX + maxX) * 0.5F;
        float cy = (minY + maxY) * 0.5F;
        float cz = (minZ + maxZ) * 0.5F;
        float hx = Math.max(MIN_EXTENT, (maxX - minX) * 0.5F);
        float hy = Math.max(MIN_EXTENT, (maxY - minY) * 0.5F);
        float hz = Math.max(MIN_EXTENT, (maxZ - minZ) * 0.5F);

        return new FractureShard(id, cx, cy, cz, hx, hy, hz, boneId, dominantRgb(exterior), exterior, caps);
    }


    private static ClipVertex lerpVertex(ClipVertex a, ClipVertex b, float t)
    {
        float nx = a.nx + (b.nx - a.nx) * t;
        float ny = a.ny + (b.ny - a.ny) * t;
        float nz = a.nz + (b.nz - a.nz) * t;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

        if (len > 1e-6F)
        {
            nx /= len;
            ny /= len;
            nz /= len;
        }

        return new ClipVertex(
            a.x + (b.x - a.x) * t,
            a.y + (b.y - a.y) * t,
            a.z + (b.z - a.z) * t,
            nx, ny, nz,
            a.u + (b.u - a.u) * t,
            a.v + (b.v - a.v) * t
        );
    }


    private static int dominantRgb(List<RawTriangle> tris)
    {
        long r = 0L;
        long g = 0L;
        long b = 0L;

        for (RawTriangle tri : tris)
        {
            int rgb = tri.avgRgb;

            r += (rgb >> 16) & 0xFF;
            g += (rgb >> 8) & 0xFF;
            b += rgb & 0xFF;
        }

        int n = Math.max(1, tris.size());

        return (((int) (r / n)) << 16) | (((int) (g / n)) << 8) | ((int) (b / n));
    }


    private static int dominantBoneId(List<RawTriangle> tris)
    {
        Map<Integer, Integer> counts = new HashMap<>();
        int best = -1;
        int bestCount = 0;

        for (RawTriangle tri : tris)
        {
            int next = counts.merge(tri.boneId, 1, Integer::sum);

            if (next > bestCount)
            {
                bestCount = next;
                best = tri.boneId;
            }
        }

        return best;
    }


    private static float maxVertexDistSq(RawTriangle t, float cx, float cy, float cz)
    {
        return Math.max(
            distSquared(t.x0, t.y0, t.z0, cx, cy, cz),
            Math.max(
                distSquared(t.x1, t.y1, t.z1, cx, cy, cz),
                distSquared(t.x2, t.y2, t.z2, cx, cy, cz)
            )
        );
    }


    private static float distSquared(float ax, float ay, float az, float bx, float by, float bz)
    {
        float dx = ax - bx;
        float dy = ay - by;
        float dz = az - bz;

        return dx * dx + dy * dy + dz * dz;
    }


    private static long packCell(int ix, int iy, int iz)
    {
        return ((long) ix << 40) | ((long) iy << 20) | (long) iz;
    }


    private static int clampInt(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }


    private static int hashInt(int seed, int idx)
    {
        int h = seed * 73856093 ^ idx * 19349663 ^ 0x45D9F3B;

        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;

        return h;
    }


    private static float hash01(int h, int salt)
    {
        int x = h * 0x27D4EB2D + salt * 0x165667B1;

        x ^= x >>> 15;
        x *= 0x85EBCA6B;
        x ^= x >>> 13;

        return (x & 0xFFFFFF) / (float) 0xFFFFFF;
    }


    private MeshFractureEngine()
    {}


    private record ClipVertex(float x, float y, float z, float nx, float ny, float nz, float u, float v)
    {}


    public record RawTriangle(
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float nx0, float ny0, float nz0,
        float nx1, float ny1, float nz1,
        float nx2, float ny2, float nz2,
        float u0, float v0, float u1, float v1, float u2, float v2,
        int argb, int batchIndex, int boneId, int avgRgb
    )
    {
        public float area()
        {
            float ax = this.x1 - this.x0;
            float ay = this.y1 - this.y0;
            float az = this.z1 - this.z0;
            float bx = this.x2 - this.x0;
            float by = this.y2 - this.y0;
            float bz = this.z2 - this.z0;
            float cx = ay * bz - az * by;
            float cy = az * bx - ax * bz;
            float cz = ax * by - ay * bx;

            return 0.5F * (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        }
    }


    public static final class RawMesh
    {
        public final List<RawTriangle> triangles;
        public final List<String> boneNames;
        public final float minX;
        public final float minY;
        public final float minZ;
        public final float maxX;
        public final float maxY;
        public final float maxZ;


        public RawMesh(List<RawTriangle> triangles, List<String> boneNames)
        {
            this.triangles = triangles;
            this.boneNames = boneNames;

            float x0 = Float.POSITIVE_INFINITY;
            float y0 = Float.POSITIVE_INFINITY;
            float z0 = Float.POSITIVE_INFINITY;
            float x1 = Float.NEGATIVE_INFINITY;
            float y1 = Float.NEGATIVE_INFINITY;
            float z1 = Float.NEGATIVE_INFINITY;

            for (RawTriangle tri : triangles)
            {
                x0 = Math.min(x0, Math.min(tri.x0, Math.min(tri.x1, tri.x2)));
                y0 = Math.min(y0, Math.min(tri.y0, Math.min(tri.y1, tri.y2)));
                z0 = Math.min(z0, Math.min(tri.z0, Math.min(tri.z1, tri.z2)));
                x1 = Math.max(x1, Math.max(tri.x0, Math.max(tri.x1, tri.x2)));
                y1 = Math.max(y1, Math.max(tri.y0, Math.max(tri.y1, tri.y2)));
                z1 = Math.max(z1, Math.max(tri.z0, Math.max(tri.z1, tri.z2)));
            }

            if (triangles.isEmpty())
            {
                x0 = y0 = z0 = 0F;
                x1 = y1 = z1 = 0F;
            }

            this.minX = x0;
            this.minY = y0;
            this.minZ = z0;
            this.maxX = x1;
            this.maxY = y1;
            this.maxZ = z1;
        }
    }


    public record FractureShard(
        int id,
        float cx,
        float cy,
        float cz,
        float hx,
        float hy,
        float hz,
        int boneId,
        int dominantRgb,
        List<RawTriangle> exterior,
        List<RawTriangle> caps
    )
    {}
}
