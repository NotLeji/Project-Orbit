package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModelIKRuntime
{
    private ModelIKRuntime()
    {
    }

    public static void apply(ModelInstance instance, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets)
    {
        if (instance == null || instance.model == null || !(instance.form instanceof ModelForm form))
        {
            return;
        }

        IModel model = instance.model;
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null)
        {
            return;
        }

        List<ModelIKCache.CompiledChain> chains = compiled.chains();

        if (chains == null || chains.isEmpty())
        {
            return;
        }

        /* The chains' animatable scalars, read live from the bone properties: the form's static
         * setting, or the film's `ik` track when one is driving the bone (the property's runtime
         * value). One read per chain per solve — no override map and nothing to clear. */
        Map<String, IKControl> controls = new HashMap<>();

        for (ModelIKCache.CompiledChain chain : chains)
        {
            FormBone bone = form.bones.getBone(chain.tip());

            controls.put(chain.tip(), bone == null ? IKControl.DEFAULT : bone.ik.get());
        }

        ModelIKApplier.apply(model, chains, compiled.bones(), controllerTargets, poleTargets, form.ikTargetWeights, form.poleTargetWeights, controls);
    }

    /**
     * Applies serialized pose data to {@code pose} and snaps active unauthored IK controllers
     * to match the resulting FK pose when {@code data} is non-empty.
     */
    public static void applyPoseDataAndSnap(ModelForm form, IModel model, Pose pose, MapType data)
    {
        if (pose == null)
        {
            return;
        }

        pose.fromData(data);

        if (data != null && !data.isEmpty())
        {
            snapControllersToPose(form, model, pose);
        }
    }


    /**
     * Snap active IK controller bones in {@code pose} to match the FK tip positions and
     * orientations produced by {@code pose}. Used when pasting/loading an FK pose preset onto
     * a model that has IK enabled, so the IK solver reproduces the preset instead of pulling
     * the limbs back to rest controllers. Controllers already authored in {@code pose} are left
     * untouched.
     */
    public static void snapControllersToPose(ModelForm form, IModel model, Pose pose)
    {
        if (form == null || model == null || pose == null || pose.isEmpty())
        {
            return;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return;
        }

        List<ModelIKCache.CompiledChain> active = new ArrayList<>();
        Set<String> wanted = new LinkedHashSet<>();

        collectActiveSnapChains(form, pose, compiled, active, wanted);

        if (active.isEmpty())
        {
            return;
        }

        Map<String, PivotFrame> restFrames = new HashMap<>();
        Map<String, PivotFrame> fkFrames = new HashMap<>();

        model.resetPose();
        ModelPivotFrames.collect(model, wanted, restFrames, null, false);
        model.applyPose(pose);
        ModelPivotFrames.collect(model, wanted, fkFrames, null, false);
        model.resetPose();

        Set<String> poleWanted = new LinkedHashSet<>();
        Map<ModelIKCache.CompiledChain, Vector3f> desiredPoles = new LinkedHashMap<>();

        for (ModelIKCache.CompiledChain chain : active)
        {
            PivotFrame tipFrame = fkFrames.get(chain.tip());
            PivotFrame ctrlFrame = fkFrames.get(chain.target());

            if (tipFrame == null || ctrlFrame == null)
            {
                continue;
            }

            applyControllerSnap(model, pose.getOrCreate(chain.target()), chain.target(), tipFrame, ctrlFrame, chain.tipRotation());

            String poleId = chain.poleTarget();

            if (poleId == null || poleId.isEmpty())
            {
                continue;
            }

            PoseTransform existingPole = pose.transforms.get(poleId);

            if (existingPole != null && !existingPole.isDefault())
            {
                continue;
            }

            Vector3f polePos = computeFkPolePosition(chain, restFrames, fkFrames);

            if (polePos != null)
            {
                desiredPoles.put(chain, polePos);
                poleWanted.add(poleId);
            }
        }

        if (!desiredPoles.isEmpty())
        {
            snapPoleTargets(model, pose, poleWanted, desiredPoles);
        }
    }


    private static void collectActiveSnapChains(
        ModelForm form,
        Pose pose,
        ModelIKCache.Compiled compiled,
        List<ModelIKCache.CompiledChain> active,
        Set<String> wanted
    )
    {
        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            FormBone bone = form.bones.getBone(chain.tip());
            IKControl control = bone == null ? IKControl.DEFAULT : bone.ik.get();

            if (!control.enabled || control.weight <= 0F)
            {
                continue;
            }

            PoseTransform existing = pose.transforms.get(chain.target());

            if (existing != null && !existing.isDefault())
            {
                continue;
            }

            active.add(chain);
            wanted.add(chain.tip());
            wanted.add(chain.target());

            if (chain.poleTarget() != null && !chain.poleTarget().isEmpty())
            {
                wanted.add(chain.poleTarget());
            }

            for (String id : chain.chainRootToEffector())
            {
                wanted.add(id);
            }
        }
    }


    private static void snapPoleTargets(
        IModel model,
        Pose pose,
        Set<String> poleWanted,
        Map<ModelIKCache.CompiledChain, Vector3f> desiredPoles
    )
    {
        /* Re-collect pole frames after controller transforms are written, because pole
         * bones are commonly children of their controller bone. */
        Map<String, PivotFrame> postFrames = new HashMap<>();

        model.resetPose();
        model.applyPose(pose);
        ModelPivotFrames.collect(model, poleWanted, postFrames, null, false);
        model.resetPose();

        for (Map.Entry<ModelIKCache.CompiledChain, Vector3f> entry : desiredPoles.entrySet())
        {
            String poleId = entry.getKey().poleTarget();
            PivotFrame poleFrame = postFrames.get(poleId);

            if (poleFrame != null)
            {
                applyTranslationSnap(model, pose.getOrCreate(poleId), entry.getValue(), poleFrame);
            }
        }
    }

    private static Vector3f computeFkPolePosition(ModelIKCache.CompiledChain chain, Map<String, PivotFrame> restFrames, Map<String, PivotFrame> fkFrames)
    {
        List<String> ids = chain.chainRootToEffector();

        if (ids.size() < 2)
        {
            return null;
        }

        String rootId = ids.get(0);
        PivotFrame rootFrame = fkFrames.get(rootId);
        PivotFrame tipFrame = fkFrames.get(chain.tip());
        PivotFrame poleFrame = fkFrames.get(chain.poleTarget());

        if (rootFrame == null || tipFrame == null || poleFrame == null)
        {
            return null;
        }

        if (ids.size() >= 3)
        {
            Vector3f rootPos = rootFrame.position();
            Vector3f tipPos = tipFrame.position();
            Vector3f axis = new Vector3f(tipPos).sub(rootPos);
            float axisLenSq = axis.lengthSquared();

            if (axisLenSq >= 1.0E-6F)
            {
                /* Pick the intermediate joint farthest off the root->tip chord to define the FK bend plane. */
                Vector3f bestMid = null;
                Vector3f bestBend = null;
                float bestDistSq = 1.0E-5F;

                for (int i = 1; i < ids.size() - 1; i++)
                {
                    PivotFrame midFrame = fkFrames.get(ids.get(i));

                    if (midFrame == null)
                    {
                        continue;
                    }

                    Vector3f midPos = midFrame.position();
                    float t = new Vector3f(midPos).sub(rootPos).dot(axis) / axisLenSq;
                    Vector3f proj = new Vector3f(rootPos).fma(t, axis);
                    Vector3f bend = new Vector3f(midPos).sub(proj);
                    float distSq = bend.lengthSquared();

                    if (distSq > bestDistSq)
                    {
                        bestDistSq = distSq;
                        bestMid = midPos;
                        bestBend = bend;
                    }
                }

                if (bestMid != null && bestBend != null)
                {
                    float poleDist = Math.max(0.5F, poleFrame.position().distance(bestMid));

                    return new Vector3f(bestMid).fma(poleDist, bestBend.normalize());
                }
            }
        }

        /* Straight or single-segment chain (e.g. ik_no_bends body/arms/legs): carry the rest
         * pole offset rigidly with the root bone's FK rotation so the solver preserves the FK twist. */
        PivotFrame restRoot = restFrames.get(rootId);
        PivotFrame restPole = restFrames.get(chain.poleTarget());

        if (restRoot == null || restPole == null)
        {
            return null;
        }

        Quaternionf rootDelta = new Quaternionf(rootFrame.worldRotation()).mul(new Quaternionf(restRoot.worldRotation()).conjugate()).normalize();
        Vector3f restOffset = new Vector3f(restPole.position()).sub(restRoot.position());

        return new Vector3f(rootFrame.position()).add(rootDelta.transform(restOffset));
    }

    private static void applyControllerSnap(IModel model, PoseTransform dest, String targetBone, PivotFrame tipFrame, PivotFrame ctrlFrame, boolean matchRotation)
    {
        applyTranslationSnap(model, dest, tipFrame.position(), ctrlFrame);

        if (!matchRotation)
        {
            return;
        }

        Quaternionf invParent = new Quaternionf(ctrlFrame.parentRotation()).conjugate();
        Quaternionf desiredLocal = new Quaternionf(invParent).mul(tipFrame.worldRotation()).normalize();
        Vector3f euler = Matrices.toEulerZYXRadians(desiredLocal, new Vector3f());

        if (model instanceof Model cubic)
        {
            ModelGroup group = cubic.getGroup(targetBone);

            if (group != null)
            {
                euler.sub(
                    MathUtils.toRad(group.initial.rotate.x),
                    MathUtils.toRad(group.initial.rotate.y),
                    MathUtils.toRad(group.initial.rotate.z)
                );
            }

            dest.rotate.set(euler);
        }
        else if (model instanceof BOBJModel)
        {
            dest.rotate.set(euler);
        }
    }

    private static void applyTranslationSnap(IModel model, PoseTransform dest, Vector3f targetWorldPos, PivotFrame boneFrame)
    {
        Quaternionf invParent = new Quaternionf(boneFrame.parentRotation()).conjugate();
        Vector3f deltaLocal = invParent.transform(new Vector3f(targetWorldPos).sub(boneFrame.position()));
        Vector3f scale = boneFrame.scale();

        if (scale != null)
        {
            if (Math.abs(scale.x) > 1.0E-6F)
            {
                deltaLocal.x /= scale.x;
            }

            if (Math.abs(scale.y) > 1.0E-6F)
            {
                deltaLocal.y /= scale.y;
            }

            if (Math.abs(scale.z) > 1.0E-6F)
            {
                deltaLocal.z /= scale.z;
            }
        }

        if (model instanceof Model)
        {
            /* ICubicRenderer.translateGroup applies (-(tx - px)/16, (ty - py)/16, (tz - pz)/16). */
            dest.translate.set(-deltaLocal.x * 16F, deltaLocal.y * 16F, deltaLocal.z * 16F);
        }
        else if (model instanceof BOBJModel)
        {
            dest.translate.set(deltaLocal);
        }
    }

    /**
     * Whether pointing the chain that ends at {@code tip} (spanning {@code
     * chainLength} bones up) at {@code target} is cyclic — the target is one of
     * the chain's own bones, so the solve's variables would move the very point
     * it chases. Such a chain does not compile; the panel uses this to mark the
     * pick loudly.
     */
    public static boolean isCyclicTarget(IModel model, String tip, int chainLength, String target)
    {
        if (model == null || tip == null || tip.isEmpty() || target == null || target.isEmpty())
        {
            return false;
        }

        return ModelIKCache.chainIdsFor(model, tip, chainLength).contains(target);
    }

    /**
     * Whether the chain ending at {@code tip} has the classic two-bone shape:
     * exactly two directed bones after the auto-tail drop. A classic-marked
     * chain of any other shape solves on the core — the panel uses this to mark
     * the toggle so the fallback never surprises silently.
     */
    public static boolean isClassicShape(IModel model, String tip, int chainLength, boolean tipRotation)
    {
        if (model == null || tip == null || tip.isEmpty())
        {
            return false;
        }

        List<String> ids = ModelIKCache.chainIdsFor(model, tip, chainLength);
        int size = ids.size();

        if (tipRotation && ModelIKApplier.autoTailId(model, ids) != null)
        {
            size--;
        }

        return size == 3;
    }

    /**
     * The bones the chain ending at {@code tip} spans, root to tip — the panel's
     * overlap check (overlapping chains merge into one core tree, which kicks a
     * classic chain off its analytic path).
     */
    public static List<String> chainBones(IModel model, String tip, int chainLength)
    {
        if (model == null || tip == null || tip.isEmpty())
        {
            return Collections.emptyList();
        }

        return ModelIKCache.chainIdsFor(model, tip, chainLength);
    }

    /**
     * Opens the IK solve dump for the duration of one transform gesture, so the
     * log holds exactly the drag being investigated — the transform editor calls
     * this when a drag begins and ends. A no-op unless the applier's debug flag
     * is compiled on, so the call sites cost nothing in a normal build.
     */
    public static void logGesture(boolean active)
    {
        ModelIKApplier.setLogging(active);
    }

    /**
     * Whether the bone's ROTATION is owned by an enabled IK chain: the render
     * follows the solved orientation there, so an FK rotation gesture has no
     * honest response to offer — the gizmo refuses those and dims its rings.
     * The FK channels stay editable through the pads (they remain the blend
     * base and the pose IK falls back to when it's off). The chain tip counts
     * only when the chain also solves tip rotation. The scalars are read live
     * from the bone's {@code ik} property, so a film track that disables or
     * zeroes a chain for the current tick frees its bones automatically.
     */
    public static boolean isRotationConstrained(IModel model, ModelForm form, String bone)
    {
        if (model == null || form == null || bone == null || bone.isEmpty())
        {
            return false;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null)
        {
            return false;
        }

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            if (chain == null || chain.chainRootToEffector() == null)
            {
                continue;
            }

            FormBone tipBone = form.bones.getBone(chain.tip());
            IKControl control = tipBone == null ? IKControl.DEFAULT : tipBone.ik.get();

            if (!control.enabled || control.weight <= 0F)
            {
                continue;
            }

            if (!chain.chainRootToEffector().contains(bone))
            {
                continue;
            }

            if (!bone.equals(chain.tip()) || chain.tipRotation())
            {
                return true;
            }
        }

        return false;
    }

    /**
     * The chains the form's config compiles to on this model — the bones each one spans, root
     * to tip, keyed by the tip bone that names it, in the config's order. For tools that act on
     * a chain as a whole (the bake) without re-deriving the topology the solver uses.
     */
    public static Map<String, List<String>> getChains(IModel model, ModelForm form)
    {
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return Collections.emptyMap();
        }

        Map<String, List<String>> chains = new LinkedHashMap<>();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            chains.put(chain.tip(), List.copyOf(chain.chainRootToEffector()));
        }

        return chains;
    }

    public static List<String> getControllers(ModelInstance instance)
    {
        return targetsOf(instance, false);
    }

    /** The pole-target bones of all chains that have one — the film keys a pole anchor sheet off each. */
    public static List<String> getPoleControllers(ModelInstance instance)
    {
        return targetsOf(instance, true);
    }

    private static List<String> targetsOf(ModelInstance instance, boolean pole)
    {
        if (instance == null || instance.model == null || !(instance.form instanceof ModelForm form))
        {
            return Collections.emptyList();
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(instance.model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return Collections.emptyList();
        }

        Set<String> unique = new LinkedHashSet<>();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            String target = pole ? chain.poleTarget() : chain.target();

            if (target != null && !target.isEmpty())
            {
                unique.add(target);
            }
        }

        return unique.isEmpty() ? Collections.emptyList() : new ArrayList<>(unique);
    }
}
