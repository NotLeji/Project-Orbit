package mchorse.bbs_mod.vfx.destruction;

import mchorse.bbs_mod.resources.Link;
import net.minecraft.util.Identifier;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable texture-batched 3D mesh snapshot captured in a form's local coordinate space.
 */
public final class FormMeshSnapshot
{
    public final List<Batch> batches;
    public final MeshFractureEngine.RawMesh mesh;
    public final long contentHash;
    public final Map<String, BoneBounds> boneBounds;


    public FormMeshSnapshot(List<Batch> batches, MeshFractureEngine.RawMesh mesh, long contentHash, Map<String, BoneBounds> boneBounds)
    {
        this.batches = List.copyOf(batches);
        this.mesh = mesh;
        this.contentHash = contentHash;
        this.boneBounds = Map.copyOf(boneBounds);
    }


    public boolean isEmpty()
    {
        return this.mesh == null || this.mesh.triangles.isEmpty();
    }


    public enum LayerKind
    {
        SOLID,
        CUTOUT,
        TRANSLUCENT
    }


    public record Batch(Identifier identifier, Link link, LayerKind layer, int tintArgb)
    {}


    public record BoneBounds(String name, Vector3f min, Vector3f max)
    {
        public Vector3f center()
        {
            return new Vector3f(
                (this.min.x + this.max.x) * 0.5F,
                (this.min.y + this.max.y) * 0.5F,
                (this.min.z + this.max.z) * 0.5F
            );
        }

        public Vector3f halfExtents()
        {
            return new Vector3f(
                Math.max(0.02F, (this.max.x - this.min.x) * 0.5F),
                Math.max(0.02F, (this.max.y - this.min.y) * 0.5F),
                Math.max(0.02F, (this.max.z - this.min.z) * 0.5F)
            );
        }
    }


    /**
     * Mutable collector passed into extractors and {@link IFormMeshSource} implementations.
     */
    public static final class Builder
    {
        private final List<Batch> batches = new ArrayList<>();
        private final Map<String, Integer> batchKeys = new HashMap<>();
        private final List<MeshFractureEngine.RawTriangle> triangles = new ArrayList<>();
        private final List<String> boneNames = new ArrayList<>();
        private final Map<String, Integer> boneIds = new HashMap<>();
        private final Map<String, float[]> boneMinMax = new HashMap<>();
        private long hash = 1125899906842597L;


        public int batch(Identifier identifier, Link link, LayerKind layer, int tintArgb)
        {
            String key = (identifier == null ? "" : identifier.toString()) + "|"
                + (link == null ? "" : link.toString()) + "|"
                + layer.ordinal() + "|" + tintArgb;
            Integer existing = this.batchKeys.get(key);

            if (existing != null)
            {
                return existing;
            }

            int idx = this.batches.size();

            this.batches.add(new Batch(identifier, link, layer, tintArgb));
            this.batchKeys.put(key, idx);
            this.hash = this.hash * 31L + key.hashCode();

            return idx;
        }


        public int bone(String name)
        {
            String normalized = name == null || name.isEmpty() ? "root" : name;
            Integer existing = this.boneIds.get(normalized);

            if (existing != null)
            {
                return existing;
            }

            int idx = this.boneNames.size();

            this.boneNames.add(normalized);
            this.boneIds.put(normalized, idx);

            return idx;
        }


        public void addTriangle(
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
            if (!Float.isFinite(x0) || !Float.isFinite(y0) || !Float.isFinite(z0)
                || !Float.isFinite(x1) || !Float.isFinite(y1) || !Float.isFinite(z1)
                || !Float.isFinite(x2) || !Float.isFinite(y2) || !Float.isFinite(z2))
            {
                return;
            }

            MeshFractureEngine.RawTriangle tri = new MeshFractureEngine.RawTriangle(
                x0, y0, z0, x1, y1, z1, x2, y2, z2,
                nx0, ny0, nz0, nx1, ny1, nz1, nx2, ny2, nz2,
                u0, v0, u1, v1, u2, v2,
                argb, batchIndex, boneId, avgRgb
            );

            if (tri.area() < 1e-7F)
            {
                return;
            }

            this.triangles.add(tri);
            this.hash = this.hash * 31L + Float.floatToRawIntBits(x0 + y1 + z2);

            if (boneId >= 0 && boneId < this.boneNames.size())
            {
                String boneName = this.boneNames.get(boneId);
                float[] mm = this.boneMinMax.computeIfAbsent(boneName, (k) -> new float[]
                {
                    Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                    Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
                });

                mm[0] = Math.min(mm[0], Math.min(x0, Math.min(x1, x2)));
                mm[1] = Math.min(mm[1], Math.min(y0, Math.min(y1, y2)));
                mm[2] = Math.min(mm[2], Math.min(z0, Math.min(z1, z2)));
                mm[3] = Math.max(mm[3], Math.max(x0, Math.max(x1, x2)));
                mm[4] = Math.max(mm[4], Math.max(y0, Math.max(y1, y2)));
                mm[5] = Math.max(mm[5], Math.max(z0, Math.max(z1, z2)));
            }
        }


        public void addQuad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1,
            float u2, float v2, float u3, float v3,
            int argb, int batchIndex, int boneId, int avgRgb
        )
        {
            this.addTriangle(x0, y0, z0, x1, y1, z1, x2, y2, z2, nx, ny, nz, nx, ny, nz, nx, ny, nz, u0, v0, u1, v1, u2, v2, argb, batchIndex, boneId, avgRgb);
            this.addTriangle(x0, y0, z0, x2, y2, z2, x3, y3, z3, nx, ny, nz, nx, ny, nz, nx, ny, nz, u0, v0, u2, v2, u3, v3, argb, batchIndex, boneId, avgRgb);
        }


        public FormMeshSnapshot build()
        {
            Map<String, BoneBounds> bounds = new HashMap<>();

            for (Map.Entry<String, float[]> entry : this.boneMinMax.entrySet())
            {
                float[] mm = entry.getValue();

                if (Float.isFinite(mm[0]) && Float.isFinite(mm[3]))
                {
                    bounds.put(entry.getKey(), new BoneBounds(
                        entry.getKey(),
                        new Vector3f(mm[0], mm[1], mm[2]),
                        new Vector3f(mm[3], mm[4], mm[5])
                    ));
                }
            }

            return new FormMeshSnapshot(this.batches, new MeshFractureEngine.RawMesh(this.triangles, this.boneNames), this.hash ^ this.triangles.size(), bounds);
        }
    }
}
