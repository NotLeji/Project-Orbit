package mchorse.bbs_mod.physics.client.ragdoll;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.physics.client.collision.CollisionCollector;
import mchorse.bbs_mod.physics.client.collision.CollisionShapes;
import mchorse.bbs_mod.physics.collision.CollisionKind;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who hangs off whom in a ragdoll — the three-step answer, in one place.
 *
 * <p>It lived inside the ragdoll builder until the preview needed it too, and a preview that worked
 * out attachment its own way would be a preview that lies. Both callers now read the same answer:
 * the simulation builds joints from it, the viewport draws lines along it.</p>
 *
 * <p>In order of authority:</p>
 * <ol>
 * <li>the author's explicit "attaches to" on the bone;</li>
 * <li>the nearest marked ancestor up the bone tree;</li>
 * <li><b>geometry</b> — whatever is left loose grows onto the skeleton nearest-first, measured from
 * a bone's pivot to another part's shapes.</li>
 * </ol>
 *
 * <p>The third step exists because of Minecraft's own player rig: its arms, head, legs and torso
 * are all children of empty container bones, so no ancestor walk joins any of them to anything, and
 * without it a standard player ragdoll is six parts falling separately. Growing nearest-first
 * cannot make a cycle — a part only ever attaches to something already connected — and when the
 * whole rig is loose the bulkiest part is declared the trunk, which for a humanoid is the torso.
 * </p>
 */
public final class RagdollAttachment
{
    private RagdollAttachment()
    {}

    /**
     * Resolves every marked bone's parent bone.
     *
     * @param pieces the marked bone slots of one form, as the collector found them
     * @param model  the model those bones belong to, for the tree walk
     * @return bone name → parent bone name. A bone missing from the map is the trunk: it hangs off
     *         nothing, which is correct for exactly one part per ragdoll
     */
    public static Map<String, String> resolve(FormRagdoll config, List<CollisionCollector.Piece> pieces, IModel model, MatrixCache matrices, Matrix4f actorWorld)
    {
        Map<String, CollisionCollector.Piece> byBone = new LinkedHashMap<>();

        for (CollisionCollector.Piece piece : pieces)
        {
            byBone.put(piece.label(), piece);
        }

        Map<String, String> parents = new HashMap<>();

        for (String bone : byBone.keySet())
        {
            String attachTo = config.get(bone).attachTo();
            String chosen = attachTo.isEmpty() || attachTo.equals(bone) || !byBone.containsKey(attachTo) ? null : attachTo;

            if (chosen == null)
            {
                chosen = nearestMarkedAncestor(model == null ? null : model.getBone(bone), byBone);
            }

            if (chosen != null)
            {
                parents.put(bone, chosen);
            }
        }

        breakCycles(parents, byBone);

        List<String> roots = new ArrayList<>();

        for (String bone : byBone.keySet())
        {
            if (!parents.containsKey(bone))
            {
                roots.add(bone);
            }
        }

        if (roots.size() <= 1)
        {
            return parents;
        }

        Map<String, List<String>> subtrees = new LinkedHashMap<>();

        for (String root : roots)
        {
            subtrees.put(root, new ArrayList<>());
        }

        for (String bone : byBone.keySet())
        {
            subtrees.get(rootOf(bone, parents)).add(bone);
        }

        String trunk = pickTrunkRoot(roots, subtrees, byBone);
        List<String> connected = new ArrayList<>(subtrees.get(trunk));

        roots.remove(trunk);

        /* Nearest unattached subtree root first, connecting components without closing loops inside a limb. */
        while (!roots.isEmpty())
        {
            String bestRoot = null;
            String bestTarget = null;
            float bestDistance = Float.MAX_VALUE;

            for (String root : roots)
            {
                Vector3f pivot = pivotWorld(byBone.get(root), matrices, actorWorld);

                if (pivot == null)
                {
                    continue;
                }

                for (String target : connected)
                {
                    float distance = distanceToShapes(pivot, byBone.get(target), matrices, actorWorld);

                    if (distance < bestDistance)
                    {
                        bestDistance = distance;
                        bestRoot = root;
                        bestTarget = target;
                    }
                }
            }

            if (bestRoot == null)
            {
                /* Nothing measurable left — roots whose frames the matrix cache does not have. */
                break;
            }

            parents.put(bestRoot, bestTarget);
            roots.remove(bestRoot);
            connected.addAll(subtrees.get(bestRoot));
        }

        return parents;
    }

    /**
     * Cuts one link out of every ring of attachments, so that what comes out is a forest.
     *
     * <p>The first two steps can close a ring where the third cannot. The tree walk alone never
     * does — parenthood is acyclic — but the author's own "attaches to" overrules it per bone, and
     * one line of it is enough: point the torso at the head while the head resolves to the torso
     * by parenthood, and the two hold each other. What comes of that is a ragdoll with no free
     * part anywhere in it, every bone jointed to another bone that is jointed back, and Jolt
     * solving a closed loop it was never given a way out of — a character that is stiff, jittery
     * or both, for a reason nothing on screen states.</p>
     *
     * <p>The member cut loose is the bulkiest one, for the same reason the trunk is picked that way
     * when the whole rig is loose: the biggest part is the one that reads as the body. It becomes a
     * root, not a loose bone — the geometry pass must not simply joint it back into the ring it was
     * just freed from. The viewport says which one it was without a word: a part with nothing
     * holding it is drawn in the trunk's white.</p>
     */
    private static void breakCycles(Map<String, String> parents, Map<String, CollisionCollector.Piece> byBone)
    {
        Set<String> settled = new HashSet<>();

        for (String start : byBone.keySet())
        {
            if (settled.contains(start))
            {
                continue;
            }

            Set<String> path = new LinkedHashSet<>();
            String at = start;

            while (at != null && !settled.contains(at) && path.add(at))
            {
                at = parents.get(at);
            }

            if (at != null && !settled.contains(at))
            {
                /* The walk came back to something it had already stepped on: everything from there
                 * to the end of the path is the ring. */
                String trunk = null;
                float best = -1F;
                boolean inRing = false;

                for (String bone : path)
                {
                    inRing |= bone.equals(at);

                    if (!inRing)
                    {
                        continue;
                    }

                    float volume = shapesVolume(byBone.get(bone));

                    if (volume > best)
                    {
                        best = volume;
                        trunk = bone;
                    }
                }

                parents.remove(trunk);
            }

            settled.addAll(path);
        }
    }

    /** Walks up the model's bone tree to the first ancestor that is itself a marked part. */
    private static String nearestMarkedAncestor(RigBone bone, Map<String, CollisionCollector.Piece> byBone)
    {
        RigBone parent = bone == null ? null : bone.getParentBone();

        while (parent != null)
        {
            String name = parent.getBoneName();

            if (byBone.containsKey(name))
            {
                return name;
            }

            parent = parent.getParentBone();
        }

        return null;
    }


    private static String rootOf(String bone, Map<String, String> parents)
    {
        String at = bone;

        while (parents.containsKey(at))
        {
            at = parents.get(at);
        }

        return at;
    }


    private static String pickTrunkRoot(List<String> roots, Map<String, List<String>> subtrees, Map<String, CollisionCollector.Piece> byBone)
    {
        String trunk = roots.get(0);
        float best = -1F;

        for (String root : roots)
        {
            float volume = 0F;

            for (String bone : subtrees.get(root))
            {
                volume += shapesVolume(byBone.get(bone));
            }

            if (volume > best)
            {
                best = volume;
                trunk = root;
            }
        }

        return trunk;
    }

    /**
     * A rough volume, for picking the trunk: every shape taken as its box. Exact volumes would
     * change the answer only when two candidates are within a third of each other, and a rig that
     * close to a tie has no meaningful trunk anyway.
     */
    private static float shapesVolume(CollisionCollector.Piece piece)
    {
        if (piece == null)
        {
            return 0F;
        }

        float volume = 0F;

        for (CollisionShapes.SubShape sub : piece.shapes())
        {
            volume += 8F * sub.half().x * sub.half().y * sub.half().z;
        }

        return volume;
    }

    /** Where a bone's pivot is, in the frame the caller measures in. */
    public static Vector3f pivotWorld(CollisionCollector.Piece piece, MatrixCache matrices, Matrix4f actorWorld)
    {
        MatrixCacheEntry entry = piece == null || matrices == null ? null : matrices.get(piece.path());

        if (entry == null || entry.matrix() == null)
        {
            return null;
        }

        return new Matrix4f(actorWorld).mul(entry.matrix()).getTranslation(new Vector3f());
    }

    /**
     * How far {@code point} is from a part's shapes: through the part's frame into each shape's own
     * space, clamped against its extents. Boxes are exact; capsules and cylinders are treated as
     * their boxes, which for choosing the nearest neighbour is as good as exact.
     */
    private static float distanceToShapes(Vector3f point, CollisionCollector.Piece piece, MatrixCache matrices, Matrix4f actorWorld)
    {
        if (piece == null || piece.shapes().isEmpty() || matrices == null)
        {
            return Float.MAX_VALUE;
        }

        MatrixCacheEntry entry = matrices.get(piece.path());

        if (entry == null || entry.matrix() == null)
        {
            return Float.MAX_VALUE;
        }

        Vector3f local = new Matrix4f(actorWorld).mul(entry.matrix()).invert().transformPosition(new Vector3f(point));
        float best = Float.MAX_VALUE;

        for (CollisionShapes.SubShape sub : piece.shapes())
        {
            Vector3f p = new Vector3f(local).sub(sub.offset());

            new Quaternionf(sub.rotation()).conjugate().transform(p);

            float distance;

            if (sub.kind() == CollisionKind.SPHERE)
            {
                distance = Math.max(0F, p.length() - sub.half().x);
            }
            else
            {
                float dx = Math.max(0F, Math.abs(p.x) - sub.half().x);
                float dy = Math.max(0F, Math.abs(p.y) - sub.half().y);
                float dz = Math.max(0F, Math.abs(p.z) - sub.half().z);

                distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            }

            best = Math.min(best, distance);
        }

        return best;
    }
}
