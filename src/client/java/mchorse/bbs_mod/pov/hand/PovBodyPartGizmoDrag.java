package mchorse.bbs_mod.pov.hand;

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
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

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
     * Builds a {@link GizmoDrag} anchored at the currently rendered POV gizmo for {@code panel}.
     */
    public static GizmoDrag build(UIFilmPanel panel, Area viewport, UIPropTransform transform, float transition)
    {
        if (panel == null || viewport == null)
        {
            return null;
        }

        Camera povCamera = createPovCamera();
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(povCamera, viewport);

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

        Supplier<Matrix4f> fullSampler = () -> sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, true);
        Supplier<Matrix4f> originSampler = () -> sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, false);

        drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform.getTransform(), fullSampler));
        drag.setJacobian(GizmoDrag.computeTranslateJacobian(
            transform.getTransform(),
            () -> fullSampler.get().getTranslation(new Vector3f())
        ));
        drag.setFrameAxes(fullSampler.get(), originSampler.get());

        return drag;
    }


    /**
     * Resolves the camera-space matrix for the currently edited POV target ({@code ownFrame}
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
        Matrix4f cached = !key.isEmpty() ? PovHandMatrices.getFull(key) : null;

        if (cached != null)
        {
            return new Matrix4f(cached);
        }

        Replay replay = panel.getReplay();
        IEntity entity = panel.getController().getCurrentEntity();

        if (replay != null)
        {
            float exactTick = replay.getTick(panel.getKeyframeCursor(0F));

            return sampleTargetMatrix(replay, entity, exactTick, 0F, key, space == null || space.placesOnOwnFrame());
        }

        return PovHandMatrices.getFallbackBodyPartMatrix();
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

                return attach.mul(local, new Matrix4f());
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

                MatrixStackUtils.applyTransform(handStack, sidePose);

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
