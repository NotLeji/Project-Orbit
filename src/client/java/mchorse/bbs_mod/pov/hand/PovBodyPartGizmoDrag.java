package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.function.Supplier;

/**
 * Builds {@link GizmoDrag} snapshots (finite-difference Jacobian, frame axes, and arcball basis)
 * for POV hand bones and attached bodyparts in the {@code 70°} hand projection.
 */
public class PovBodyPartGizmoDrag
{
    /**
     * Creates a camera descriptor matching {@link PovHandRenderer#createHandProjection(float)}
     * in identity camera-relative space.
     */
    public static Camera createPovCamera()
    {
        Camera camera = new Camera();

        camera.projection.set(PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect()));
        camera.view.identity();
        camera.position.set(0D, 0D, 0D);

        return camera;
    }


    /**
     * Builds a {@link GizmoDrag} anchored at the currently rendered POV gizmo for {@code panel}
     * (in {@code 70°} hand space for POV panes, or in 3D world space for Camera 2).
     */
    public static GizmoDrag build(UIFilmPanel panel, Area viewport, UIPropTransform transform, float transition)
    {
        if (panel == null || viewport == null)
        {
            return null;
        }

        boolean worldSpace = PovHandPicking.isWorldSpacePovGizmoActive(panel);
        Camera dragCamera = worldSpace ? panel.getCamera() : createPovCamera();
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(dragCamera, viewport);

        if (drag == null)
        {
            return null;
        }

        drag.setGlobalAxes(new Matrix3f());

        if (transform == null || transform.getTransform() == null)
        {
            return drag;
        }

        Replay replay = panel.getReplay();
        IEntity entity = panel.getController().getCurrentEntity();

        if (replay == null)
        {
            return drag;
        }

        float exactTick = replay.getTick(panel.getKeyframeCursor(transition));
        Pair<String, TransformSpace> target = panel.povEditor != null ? panel.povEditor.getSelectedTargetBone() : null;
        String boneKey = target != null && target.a != null ? target.a : "";
        TransformSpace space = target != null && target.b != null ? target.b : transform.getSpace();
        Matrix4f eyeRotation = worldSpace && entity != null ? PovHandRenderer.createEyeRotation(entity, transition) : null;
        Vector3f displayOffset;

        if (worldSpace && entity != null)
        {
            Matrix4f localBase = resolveCurrentMatrix(panel, space);
            Matrix4f eyeToCam = PovHandRenderer.createEyeToCameraMatrix(
                replay,
                entity,
                exactTick,
                transition,
                new Vec3d(dragCamera.position.x, dragCamera.position.y, dragCamera.position.z)
            );
            Matrix4f mv = localBase == null ? null : new Matrix4f(dragCamera.view).mul(eyeToCam).mul(localBase);

            displayOffset = resolveDisplayOffset(mv, dragCamera.projection, isBareArmRootBone(panel));
        }
        else
        {
            displayOffset = resolveDisplayOffset(panel, resolveCurrentMatrix(panel, space));
        }

        Supplier<Matrix4f> fullSampler = () -> transformToDragSpace(eyeRotation, applyDisplayOffset(sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, true), displayOffset));
        Supplier<Matrix4f> originSampler = () -> transformToDragSpace(eyeRotation, applyDisplayOffset(sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, false), displayOffset));

        drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform.getTransform(), fullSampler));
        drag.setJacobian(GizmoDrag.computeTranslateJacobian(
            transform.getTransform(),
            () -> fullSampler.get().getTranslation(new Vector3f())
        ));
        drag.setFrameAxes(fullSampler.get(), originSampler.get());

        return drag;
    }


    /**
     * Left-multiplies an eye-local matrix by {@code eyeRotation} when dragging POV hands in 3D world space.
     */
    public static Matrix4f transformToDragSpace(Matrix4f eyeRotation, Matrix4f local)
    {
        if (eyeRotation == null || local == null)
        {
            return local;
        }

        return new Matrix4f(eyeRotation).mul(local);
    }


    /**
     * Resolves the world-space display matrix for the active POV target while {@link PovHandMatrices}
     * holds live transforms from {@link PovHandRenderer#renderWorldSpace}.
     */
    public static Matrix4f resolveWorldDisplayMatrix(UIFilmPanel panel, TransformSpace space, Matrix4f projection, Matrix4f worldBaseMatrix)
    {
        if (panel == null)
        {
            return null;
        }

        Pair<String, TransformSpace> target = panel.povEditor != null ? panel.povEditor.getSelectedTargetBone() : null;
        String key = target != null && target.a != null ? target.a : "";
        boolean ownFrame = space == null || space.placesOnOwnFrame();
        Matrix4f base = !key.isEmpty() ? (ownFrame ? PovHandMatrices.getFull(key) : PovHandMatrices.getOrigin(key)) : null;

        if (base == null)
        {
            Replay replay = panel.getReplay();
            IEntity entity = panel.getController().getCurrentEntity();

            if (replay != null)
            {
                float exactTick = replay.getTick(panel.getKeyframeCursor(0F));
                Matrix4f sampled = sampleTargetMatrix(replay, entity, exactTick, 0F, key, ownFrame);

                base = worldBaseMatrix != null && sampled != null ? new Matrix4f(worldBaseMatrix).mul(sampled) : sampled;
            }
            else
            {
                base = PovHandMatrices.getFallbackBodyPartMatrix();
            }
        }

        if (base == null)
        {
            return null;
        }

        Matrix4f mvForVisibility = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(base);
        Vector3f offset = resolveDisplayOffset(mvForVisibility, projection, isBareArmRootBone(panel));

        return applyDisplayOffset(base, offset);
    }


    /**
     * Resolves the camera-space matrix for the currently edited POV target ({@code space}
     * selects full bone matrix vs. parent/origin frame).
     */
    public static Matrix4f resolveCurrentMatrix(UIFilmPanel panel, TransformSpace space)
    {
        if (panel == null)
        {
            return null;
        }

        Pair<String, TransformSpace> target = panel.povEditor != null ? panel.povEditor.getSelectedTargetBone() : null;
        String key = target != null && target.a != null ? target.a : "";
        boolean ownFrame = space == null || space.placesOnOwnFrame();
        Matrix4f cached = !key.isEmpty() ? (ownFrame ? PovHandMatrices.getFull(key) : PovHandMatrices.getOrigin(key)) : null;

        if (cached != null)
        {
            return cached;
        }

        Replay replay = panel.getReplay();
        IEntity entity = panel.getController().getCurrentEntity();

        if (replay != null)
        {
            float exactTick = replay.getTick(panel.getKeyframeCursor(0F));

            return sampleTargetMatrix(replay, entity, exactTick, 0F, key, ownFrame);
        }

        return PovHandMatrices.getFallbackBodyPartMatrix();
    }


    /**
     * Resolves the camera-space matrix shifted by the display offset so off-screen shoulder pivots
     * anchor their 3D gizmo on the visible forearm/hand segment.
     */
    public static Matrix4f resolveDisplayMatrix(UIFilmPanel panel, TransformSpace space)
    {
        Matrix4f base = resolveCurrentMatrix(panel, space);

        if (base == null)
        {
            return null;
        }

        return applyDisplayOffset(base, resolveDisplayOffset(panel, base));
    }


    /**
     * Returns {@code matrix} translated in its local frame by {@code localOffset}, or {@code matrix} unchanged.
     */
    public static Matrix4f applyDisplayOffset(Matrix4f matrix, Vector3f localOffset)
    {
        if (matrix == null || localOffset == null || localOffset.lengthSquared() == 0F)
        {
            return matrix;
        }

        return new Matrix4f(matrix).translate(localOffset);
    }


    /**
     * Returns whether a local offset point under {@code matrix} projects comfortably inside viewport NDC.
     */
    public static boolean isProjectedVisible(Matrix4f matrix, Matrix4f projection, float localX, float localY, float localZ)
    {
        if (matrix == null || projection == null)
        {
            return false;
        }

        Vector4f clip = new Matrix4f(projection).mul(matrix).transform(new Vector4f(localX, localY, localZ, 1F));

        if (clip.w <= 0.05F)
        {
            return false;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        float ndcZ = clip.z / clip.w;

        return Math.abs(ndcX) <= 0.90F && Math.abs(ndcY) <= 0.90F && ndcZ >= -1F && ndcZ <= 1F;
    }


    /**
     * Chooses a bone-local display offset keeping off-screen hand/arm pivots inside the {@code 70°} hand frustum.
     */
    public static Vector3f resolveDisplayOffset(Matrix4f boneMatrix, Matrix4f projection, boolean preferForearm)
    {
        if (boneMatrix == null || projection == null)
        {
            return new Vector3f();
        }

        if (preferForearm)
        {
            if (isProjectedVisible(boneMatrix, projection, 0F, -0.55F, 0F))
            {
                return new Vector3f(0F, -0.55F, 0F);
            }

            if (isProjectedVisible(boneMatrix, projection, 0F, 0F, 0F))
            {
                return new Vector3f();
            }

            Vector3f[] candidates = new Vector3f[] {
                new Vector3f(0F, -0.35F, 0F),
                new Vector3f(0F, 0.55F, 0F),
                new Vector3f(0F, 0F, -0.55F),
                new Vector3f(0F, 0F, 0.55F)
            };

            for (Vector3f candidate : candidates)
            {
                if (isProjectedVisible(boneMatrix, projection, candidate.x, candidate.y, candidate.z))
                {
                    return candidate;
                }
            }

            Vector4f clip = new Matrix4f(projection).mul(boneMatrix).transform(new Vector4f(0F, -0.55F, 0F, 1F));

            return clip.w > 0.05F ? new Vector3f(0F, -0.55F, 0F) : new Vector3f();
        }

        if (isProjectedVisible(boneMatrix, projection, 0F, 0F, 0F))
        {
            return new Vector3f();
        }

        Vector3f[] objectCandidates = new Vector3f[] {
            new Vector3f(0F, 0.35F, 0F),
            new Vector3f(0F, -0.55F, 0F),
            new Vector3f(0F, 0.55F, 0F)
        };

        for (Vector3f candidate : objectCandidates)
        {
            if (isProjectedVisible(boneMatrix, projection, candidate.x, candidate.y, candidate.z))
            {
                return candidate;
            }
        }

        return new Vector3f();
    }


    /**
     * Resolves the local display offset for the currently selected POV gizmo bone in {@code panel}.
     */
    public static Vector3f resolveDisplayOffset(UIFilmPanel panel, Matrix4f boneMatrix)
    {
        Matrix4f projection = PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect());

        return resolveDisplayOffset(boneMatrix, projection, isBareArmRootBone(panel));
    }


    private static boolean isBareArmRootBone(UIFilmPanel panel)
    {
        if (panel == null || panel.getReplay() == null || panel.povEditor == null)
        {
            return false;
        }

        Pair<String, TransformSpace> target = panel.povEditor.getSelectedTargetBone();
        String key = target != null && target.a != null ? target.a : "";

        if (key.isEmpty())
        {
            return false;
        }

        Replay replay = panel.getReplay();
        float exactTick = replay.getTick(panel.getKeyframeCursor(0F));
        HandState state = HandSampler.sample(replay, exactTick);
        Form base = HandStateApplier.prepareRenderForm(replay, state, exactTick);

        if (base == null)
        {
            return false;
        }

        try
        {
            String mainBone = HandBoneUtils.resolveMainBone(base);
            String offBone = HandBoneUtils.resolveOffhandBone(base);
            Hand handSide = null;

            if (key.equals(mainBone))
            {
                handSide = Hand.MAIN_HAND;
            }
            else if (key.equals(offBone))
            {
                handSide = Hand.OFF_HAND;
            }

            if (handSide == null)
            {
                return false;
            }

            ItemStack item = handSide == Hand.MAIN_HAND ? state.mainHandItem : state.offHandItem;

            if (item != null && !item.isEmpty())
            {
                return false;
            }

            FormRenderer<?> renderer = FormUtilsClient.getRenderer(FormUtils.getRoot(base));

            return renderer instanceof ModelFormRenderer modelRenderer && modelRenderer.hasPovArmBranch(handSide);
        }
        finally
        {
            HandStateApplier.reset(base, replay);
        }
    }


    private static Matrix4f sampleTargetMatrix(Replay replay, IEntity entity, float exactTick, float transition, String key, boolean ownFrame)
    {
        HandState state = HandSampler.sample(replay, exactTick);
        Form workingForm = HandStateApplier.prepareRenderForm(replay, state, exactTick);

        if (workingForm == null)
        {
            return PovHandMatrices.getFallbackBodyPartMatrix();
        }

        try
        {
            HandStateApplier.apply(workingForm, replay, state, exactTick);
            PovBodyPartPlayback.syncParts(workingForm, HandSampler.resolveBaseForm(replay));

            BodyPart directPart = findBodyPartByPath(workingForm, key);

            if (directPart != null)
            {
                Matrix4f attach = PovBodyPartPlayback.resolveAttachmentMatrix(directPart);
                Matrix4f local = directPart.transform.get().createMatrix();

                return ownFrame ? attach.mul(local, new Matrix4f()) : new Matrix4f(attach);
            }

            MatrixStack handStack = new MatrixStack();
            boolean hasYaw = !replay.keyframes.hand.renderYaw.isEmpty();
            boolean hasPitch = !replay.keyframes.hand.renderPitch.isEmpty();

            PovHandRenderer.applyCameraLag(handStack, state, state.viewYaw, state.viewPitch, hasYaw, hasPitch);
            PovHandRenderer.applyBobbing(handStack, state);
            MatrixStackUtils.applyTransform(handStack, state.cameraOffset);

            Hand handSide = resolveHandForBone(workingForm, key);
            FormRenderer<?> renderer = FormUtilsClient.getRenderer(FormUtils.getRoot(workingForm));

            if (handSide != null)
            {
                boolean isMain = handSide == Hand.MAIN_HAND;
                boolean isRight = isMain != state.mainArm;
                PoseTransform sidePose = isRight ? state.rightPose : state.leftPose;
                Arm arm = isRight ? Arm.RIGHT : Arm.LEFT;
                float equipProgress = 1F - (isMain ? state.mainEquip : state.offEquip);
                float swingProgress = HandPlaybackSession.getEffectiveSwingProgress(state, handSide);
                ItemStack item = isMain ? state.mainHandItem : state.offHandItem;
                boolean hasItem = item != null && !item.isEmpty();

                MatrixStackUtils.applyTransform(handStack, sidePose);

                if (hasItem)
                {
                    PovHandRenderer.applyHandObjectTransform(handStack, arm, equipProgress, swingProgress);

                    return new Matrix4f(handStack.peek().getPositionMatrix());
                }

                if (renderer instanceof ModelFormRenderer modelRenderer)
                {
                    boolean hasArmBranch = modelRenderer.hasPovArmBranch(handSide);

                    if (hasArmBranch)
                    {
                        PovHandRenderer.applyBareArmTransform(handStack, arm, equipProgress, swingProgress);

                        ModelInstance model = modelRenderer.getModel();
                        ArmorSlot slot = model == null ? null : (isMain ? model.getFpMain() : model.getFpOffhand());

                        if (slot != null)
                        {
                            handStack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                            MatrixStackUtils.applyTransform(handStack, slot.transform);
                            handStack.multiply(RotationAxis.POSITIVE_Y.rotation(-MathUtils.PI));
                        }
                    }
                    else
                    {
                        PovHandRenderer.applyHandObjectTransform(handStack, arm, equipProgress, swingProgress);
                    }
                }
            }

            if (!key.isEmpty() && renderer != null)
            {
                IEntity evalEntity = entity != null ? entity : new StubEntity();
                MatrixCache cache = renderer.collectMatrices(evalEntity, transition);
                MatrixCacheEntry entry = cache.get(key);

                if (entry != null)
                {
                    Matrix4f local = ownFrame ? entry.matrix() : entry.origin();

                    if (local != null)
                    {
                        return new Matrix4f(handStack.peek().getPositionMatrix()).mul(local);
                    }
                }
            }

            return new Matrix4f(handStack.peek().getPositionMatrix());
        }
        finally
        {
            HandStateApplier.reset(workingForm, replay);
        }
    }


    private static Hand resolveHandForBone(Form form, String key)
    {
        if (form == null || key == null || key.isEmpty())
        {
            return null;
        }

        String mainBone = HandBoneUtils.resolveMainBone(form);
        String offBone = HandBoneUtils.resolveOffhandBone(form);

        if (key.equals(mainBone))
        {
            return Hand.MAIN_HAND;
        }

        if (key.equals(offBone))
        {
            return Hand.OFF_HAND;
        }

        IBoneHierarchy hierarchy = FormUtilsClient.getBoneHierarchy(form);

        if (hierarchy != null)
        {
            if (hierarchy.getAllChildrenKeys(mainBone).contains(key))
            {
                return Hand.MAIN_HAND;
            }

            if (hierarchy.getAllChildrenKeys(offBone).contains(key))
            {
                return Hand.OFF_HAND;
            }
        }

        return null;
    }


    private static BodyPart findBodyPartByPath(Form root, String path)
    {
        if (root == null || path == null || path.isEmpty())
        {
            return null;
        }

        for (BodyPart part : root.parts.getList())
        {
            if (path.equals(part.getId()))
            {
                return part;
            }

            if (part.getForm() != null)
            {
                BodyPart nested = findBodyPartByPath(part.getForm(), path);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }
}
