package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Caches camera-space bone and bodypart matrices captured during first-person hand rendering
 * for nested bodypart attachment, stencil picking, and 3D gizmo dragging.
 */
public class PovHandMatrices
{
    private static final Map<String, Matrix4f> FULL_MATRICES = new LinkedHashMap<>();
    private static final Map<String, Matrix4f> ORIGIN_MATRICES = new LinkedHashMap<>();
    private static final Matrix4f CAMERA_ROOT = new Matrix4f();


    /**
     * Clears all captured first-person hand matrices for the current frame.
     */
    public static void clear()
    {
        FULL_MATRICES.clear();
        ORIGIN_MATRICES.clear();
        CAMERA_ROOT.identity();
    }


    /**
     * Records the root camera-space hand transform.
     */
    public static void setCameraRoot(Matrix4f root)
    {
        if (root != null)
        {
            CAMERA_ROOT.set(root);
        }
        else
        {
            CAMERA_ROOT.identity();
        }
    }


    /**
     * Returns a copy of the root camera-space hand transform.
     */
    public static Matrix4f getCameraRoot()
    {
        return new Matrix4f(CAMERA_ROOT);
    }


    /**
     * Stores a full camera-space matrix under {@code key}.
     */
    public static void putFull(String key, Matrix4f matrix)
    {
        if (key != null && !key.isEmpty() && matrix != null)
        {
            FULL_MATRICES.put(key, new Matrix4f(matrix));
        }
    }


    /**
     * Returns a copy of the captured camera-space matrix for {@code key}, or {@code null}.
     */
    public static Matrix4f getFull(String key)
    {
        if (key == null || key.isEmpty())
        {
            return null;
        }

        Matrix4f matrix = FULL_MATRICES.get(key);

        return matrix == null ? null : new Matrix4f(matrix);
    }


    /**
     * Stores a parent/origin camera-space matrix under {@code key}.
     */
    public static void putOrigin(String key, Matrix4f matrix)
    {
        if (key != null && !key.isEmpty() && matrix != null)
        {
            ORIGIN_MATRICES.put(key, new Matrix4f(matrix));
        }
    }


    /**
     * Returns a copy of the captured parent/origin camera-space matrix for {@code key}, or {@code null}.
     */
    public static Matrix4f getOrigin(String key)
    {
        if (key == null || key.isEmpty())
        {
            return null;
        }

        Matrix4f matrix = ORIGIN_MATRICES.get(key);

        return matrix == null ? null : new Matrix4f(matrix);
    }


    /**
     * Returns all captured keys and matrices as a snapshot map.
     */
    public static Map<String, Matrix4f> getAll()
    {
        return FULL_MATRICES;
    }


    /**
     * Captures every visible bone matrix from {@code cache} combined with {@code baseStack}.
     */
    public static void capture(String prefix, ModelInstance model, MatrixStack baseStack, MatrixCache cache)
    {
        if (model == null || baseStack == null || cache == null)
        {
            return;
        }

        Matrix4f base = baseStack.peek().getPositionMatrix();
        Set<String> hidden = new HashSet<>();

        if (model.model != null)
        {
            for (ModelGroup group : model.model.getAllGroups())
            {
                if (!group.visible)
                {
                    hidden.add(group.id);
                }
            }
        }

        for (Map.Entry<String, MatrixCacheEntry> entry : cache.entrySet())
        {
            String boneName = entry.getKey();

            if (hidden.contains(boneName))
            {
                continue;
            }

            Matrix4f combined = new Matrix4f(base).mul(entry.getValue().matrix());
            Matrix4f originSource = entry.getValue().origin();
            Matrix4f combinedOrigin = originSource == null ? null : new Matrix4f(base).mul(originSource);
            String key = StringUtils.combinePaths(prefix, boneName);

            FULL_MATRICES.put(key, combined);

            if (combinedOrigin != null)
            {
                ORIGIN_MATRICES.put(key, combinedOrigin);
            }

            if (prefix != null && !prefix.isEmpty())
            {
                FULL_MATRICES.putIfAbsent(boneName, combined);

                if (combinedOrigin != null)
                {
                    ORIGIN_MATRICES.putIfAbsent(boneName, combinedOrigin);
                }
            }
        }
    }


    /**
     * Captures a snapshot of the current static hand matrices so an auxiliary world-space
     * pass can reuse {@link PovHandRenderer} without clobbering focused-pane 1P picking.
     */
    public static Snapshot save()
    {
        Map<String, Matrix4f> fullCopy = new LinkedHashMap<>();
        Map<String, Matrix4f> originCopy = new LinkedHashMap<>();

        for (Map.Entry<String, Matrix4f> entry : FULL_MATRICES.entrySet())
        {
            fullCopy.put(entry.getKey(), new Matrix4f(entry.getValue()));
        }

        for (Map.Entry<String, Matrix4f> entry : ORIGIN_MATRICES.entrySet())
        {
            originCopy.put(entry.getKey(), new Matrix4f(entry.getValue()));
        }

        return new Snapshot(fullCopy, originCopy, new Matrix4f(CAMERA_ROOT));
    }


    public static void restore(Snapshot snapshot)
    {
        FULL_MATRICES.clear();
        ORIGIN_MATRICES.clear();

        if (snapshot == null)
        {
            CAMERA_ROOT.identity();

            return;
        }

        FULL_MATRICES.putAll(snapshot.full());
        ORIGIN_MATRICES.putAll(snapshot.origin());
        CAMERA_ROOT.set(snapshot.cameraRoot());
    }


    /**
     * Converts live world-space matrices captured under {@code baseMatrix} back into eye-local
     * space ({@code baseMatrix^-1 * M}) so subsequent gizmo drag samplers resolve attachments accurately.
     */
    public static void convertToEyeLocal(Matrix4f baseMatrix)
    {
        if (baseMatrix == null || (FULL_MATRICES.isEmpty() && ORIGIN_MATRICES.isEmpty()))
        {
            clear();

            return;
        }

        Matrix4f invBase = new Matrix4f(baseMatrix).invert();

        CAMERA_ROOT.set(new Matrix4f(invBase).mul(CAMERA_ROOT));

        for (Map.Entry<String, Matrix4f> entry : FULL_MATRICES.entrySet())
        {
            entry.getValue().set(new Matrix4f(invBase).mul(entry.getValue()));
        }

        for (Map.Entry<String, Matrix4f> entry : ORIGIN_MATRICES.entrySet())
        {
            entry.getValue().set(new Matrix4f(invBase).mul(entry.getValue()));
        }
    }


    /**
     * Returns the camera-space fallback matrix when a bodypart has no resolved attachment bone.
     */
    public static Matrix4f getFallbackBodyPartMatrix()
    {
        return getFallbackBodyPartMatrix(CAMERA_ROOT);
    }


    /**
     * Returns the fallback matrix relative to {@code cameraRoot} when a bodypart has no resolved attachment bone.
     */
    public static Matrix4f getFallbackBodyPartMatrix(Matrix4f cameraRoot)
    {
        return new Matrix4f(cameraRoot).translate(0F, -0.75F, -1.2F).rotateY(MathUtils.PI);
    }


    public record Snapshot(Map<String, Matrix4f> full, Map<String, Matrix4f> origin, Matrix4f cameraRoot)
    {}
}
