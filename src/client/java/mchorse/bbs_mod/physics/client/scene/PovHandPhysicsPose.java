package mchorse.bbs_mod.physics.client.scene;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.physics.collision.FormCollisions;
import mchorse.bbs_mod.physics.forms.FormTreeWalk;
import mchorse.bbs_mod.pov.camera.PovSmoothSneak;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.pov.hand.HandPlaybackSession;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.pov.hand.HandState;
import mchorse.bbs_mod.pov.hand.HandStateApplier;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic whole-tick evaluator projecting a POV replay's first-person hand and bodypart
 * form into world-space matrices for kinematic Jolt physics bodies.
 */
public final class PovHandPhysicsPose
{
    /**
     * Resolves the POV hand form that should emit physics colliders for {@code replay}, or null
     * when neither {@link Replay#povHandPhysics} nor collision markup is enabled on the POV form.
     */
    public static Form resolvePhysicsForm(Film film, Replay replay)
    {
        if (replay == null)
        {
            return null;
        }

        boolean toggle = replay.povHandPhysics.get();
        Form customBase = replay.keyframes.hand.baseForm.get();
        boolean isPov = toggle || (customBase == null && isPovReplay(film, replay));
        Form resolvedBase = isPov ? HandSampler.resolveBaseForm(replay) : null;

        return resolvePhysicsForm(toggle, isPov, customBase, resolvedBase);
    }


    static Form resolvePhysicsForm(boolean povHandPhysics, boolean isPovReplay, Form customBase, Form resolvedBase)
    {
        if (povHandPhysics)
        {
            return resolvedBase;
        }

        if (customBase != null)
        {
            return FormTreeWalk.any(customBase, FormCollisions::has) ? customBase : null;
        }

        if (!isPovReplay)
        {
            return null;
        }

        return resolvedBase != null && FormTreeWalk.any(resolvedBase, FormCollisions::has) ? resolvedBase : null;
    }


    private static boolean isPovReplay(Film film, Replay replay)
    {
        if (replay.fp.get())
        {
            return true;
        }

        if (film == null || film.camera == null)
        {
            return false;
        }

        for (Clip clip : film.camera.get())
        {
            if (clip instanceof PovClip povClip && PovCameraClips.resolveReplay(film, povClip) == replay)
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Builds the camera-space ({@code -Z} forward, {@code +X} right, {@code +Y} up) to Minecraft
     * world-space matrix for an eye at {@code (eyeX, eyeY, eyeZ)} looking along {@code (headYaw, pitch)}.
     */
    public static Matrix4f computeCameraWorld(double eyeX, double eyeY, double eyeZ, float headYaw, float pitch)
    {
        return new Matrix4f()
            .translate((float) eyeX, (float) eyeY, (float) eyeZ)
            .rotateY(MathUtils.toRad(180F - headYaw))
            .rotateX(MathUtils.toRad(-pitch));
    }


    /**
     * Computes the deterministic POV eye camera-to-world matrix for {@code entity} at {@code exactTick}.
     */
    public static Matrix4f computeCameraWorld(Replay replay, IEntity entity, float exactTick)
    {
        double eyeHeight = PovSmoothSneak.computeEyeHeight(replay, entity.getForm(), exactTick);

        return computeCameraWorld(
            entity.getX(),
            entity.getY() + eyeHeight,
            entity.getZ(),
            entity.getHeadYaw(),
            entity.getPitch()
        );
    }


    /**
     * Evaluates world-space matrices for all visible arm bones and attached POV bodyparts of
     * {@code workingForm} at {@code exactTick}. Hidden hands are omitted from the returned map.
     */
    public static Map<String, Matrix4f> evaluateWorldMatrices(Replay replay, IEntity entity, Form workingForm, float exactTick)
    {
        if (replay == null || entity == null || workingForm == null)
        {
            return Collections.emptyMap();
        }

        HandState state = HandSampler.sample(replay, exactTick);

        if (!state.visible)
        {
            return Collections.emptyMap();
        }

        Map<String, Matrix4f> worldMatrices = new HashMap<>();

        HandStateApplier.apply(workingForm, replay, state, exactTick);
        replay.keyframes.hand.bodypartTracks.applyProperties(workingForm, exactTick);

        try
        {
            MatrixStack stack = new MatrixStack();
            Matrix4f cameraWorld = computeCameraWorld(replay, entity, exactTick);

            MatrixStackUtils.multiply(stack, cameraWorld);
            PovHandRenderer.applyBobbing(stack, state);
            MatrixStackUtils.applyTransform(stack, state.cameraOffset);

            Matrix4f cameraRoot = new Matrix4f(stack.peek().getPositionMatrix());

            evaluateHand(workingForm, entity, state, Hand.MAIN_HAND, cameraRoot, worldMatrices);
            evaluateHand(workingForm, entity, state, Hand.OFF_HAND, cameraRoot, worldMatrices);
            evaluateBodyParts(workingForm, entity, cameraRoot, worldMatrices);
        }
        finally
        {
            replay.keyframes.hand.bodypartTracks.resetProperties(workingForm);
            HandStateApplier.reset(workingForm, replay);
        }

        return worldMatrices;
    }


    private static void evaluateHand(Form workingForm, IEntity entity, HandState state, Hand hand, Matrix4f cameraRoot, Map<String, Matrix4f> out)
    {
        boolean isMain = hand == Hand.MAIN_HAND;
        boolean isRight = isMain != state.mainArm;
        boolean armVisible = isRight ? state.rightHandVisible : state.leftHandVisible;
        PoseTransform sidePose = isRight ? state.rightPose : state.leftPose;

        if (!sidePose.visible)
        {
            return;
        }

        ItemStack item = isMain ? state.mainHandItem : state.offHandItem;
        boolean hasItem = item != null && !item.isEmpty();

        if (!hasItem && !armVisible)
        {
            return;
        }

        Arm arm = isRight ? Arm.RIGHT : Arm.LEFT;
        float equipProgress = 1F - (isMain ? state.mainEquip : state.offEquip);
        float swingProgress = HandPlaybackSession.getEffectiveSwingProgress(state, hand);
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(workingForm);
        boolean hasArmBranch = renderer instanceof ModelFormRenderer modelRenderer && modelRenderer.hasPovArmBranch(hand);

        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, cameraRoot);
        MatrixStackUtils.applyTransform(stack, sidePose);

        if (!hasItem && hasArmBranch)
        {
            PovHandRenderer.applyBareArmTransform(stack, arm, equipProgress, swingProgress);
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));

            ModelFormRenderer modelRenderer = (ModelFormRenderer) renderer;
            ModelInstance model = modelRenderer.getModel();

            if (model != null)
            {
                ArmorSlot slot = isMain ? model.getFpMain() : model.getFpOffhand();

                if (slot != null)
                {
                    MatrixStackUtils.applyTransform(stack, slot.transform);
                }
            }
        }
        else
        {
            PovHandRenderer.applyHandObjectTransform(stack, arm, equipProgress, swingProgress);
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        Matrix4f handBase = new Matrix4f(stack.peek().getPositionMatrix());
        String armBone = isMain ? HandBoneUtils.resolveMainBone(workingForm) : HandBoneUtils.resolveOffhandBone(workingForm);

        if (armBone != null && !armBone.isEmpty())
        {
            out.put(armBone, handBase);
        }

        if (renderer == null)
        {
            return;
        }

        MatrixCache localMatrices = renderer instanceof ModelFormRenderer modelRenderer
            ? modelRenderer.capturePovArmMatrices(hand)
            : renderer.collectMatrices(entity, 0F);

        if (localMatrices == null)
        {
            return;
        }

        boolean filterByName = !(renderer instanceof ModelFormRenderer);

        for (Map.Entry<String, MatrixCacheEntry> entry : localMatrices.entrySet())
        {
            String key = entry.getKey();
            MatrixCacheEntry value = entry.getValue();

            if (key == null || value == null || value.matrix() == null)
            {
                continue;
            }

            if (filterByName && !matchesHandBone(key, armBone, isRight))
            {
                continue;
            }

            out.put(key, new Matrix4f(handBase).mul(value.matrix()));
        }
    }


    private static boolean matchesHandBone(String bonePath, String primaryArmBone, boolean isRight)
    {
        if (bonePath.isEmpty())
        {
            return true;
        }

        if (primaryArmBone != null && !primaryArmBone.isEmpty() && bonePath.equals(primaryArmBone))
        {
            return true;
        }

        String lower = bonePath.toLowerCase();

        if (isRight)
        {
            return lower.contains("right_arm") || lower.contains("arm_right") || lower.contains("right_hand") || lower.contains("right_sleeve");
        }

        return lower.contains("left_arm") || lower.contains("arm_left") || lower.contains("left_hand") || lower.contains("left_sleeve");
    }


    private static void evaluateBodyParts(Form workingForm, IEntity entity, Matrix4f cameraRoot, Map<String, Matrix4f> out)
    {
        List<BodyPart> parts = workingForm.parts.getAllTyped();

        if (parts.isEmpty())
        {
            return;
        }

        Matrix4f fallback = computeFallbackBodyPartMatrix(cameraRoot);

        for (BodyPart part : parts)
        {
            Form partForm = part.getForm();

            if (partForm == null)
            {
                continue;
            }

            Matrix4f attach = resolveAttachment(part, out, fallback);
            MatrixStack stack = new MatrixStack();

            MatrixStackUtils.multiply(stack, attach);
            MatrixStackUtils.applyTransform(stack, part.transform.get());

            Matrix4f partMatrix = new Matrix4f(stack.peek().getPositionMatrix());

            out.put(part.getId(), partMatrix);

            IEntity partEntity = part.getRenderEntity(entity);
            FormRenderer<?> renderer = FormUtilsClient.getRenderer(partForm);

            if (renderer == null)
            {
                continue;
            }

            MatrixCache subMatrices = renderer.collectMatrices(partEntity, 0F);

            if (subMatrices == null)
            {
                continue;
            }

            for (Map.Entry<String, MatrixCacheEntry> entry : subMatrices.entrySet())
            {
                String subKey = entry.getKey();
                MatrixCacheEntry value = entry.getValue();

                if (subKey == null || subKey.isEmpty() || value == null || value.matrix() == null)
                {
                    continue;
                }

                out.put(StringUtils.combinePaths(part.getId(), subKey), new Matrix4f(partMatrix).mul(value.matrix()));
            }
        }
    }


    private static Matrix4f resolveAttachment(BodyPart part, Map<String, Matrix4f> out, Matrix4f fallback)
    {
        String bone = part.bone.get();

        if (bone != null && !bone.isEmpty())
        {
            Matrix4f boneMatrix = out.get(bone);

            if (boneMatrix != null)
            {
                return part.filterBoneMatrix(boneMatrix);
            }
        }

        return fallback;
    }


    private static Matrix4f computeFallbackBodyPartMatrix(Matrix4f cameraRoot)
    {
        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, cameraRoot);
        stack.translate(0F, -0.75F, -1.2F);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));

        return new Matrix4f(stack.peek().getPositionMatrix());
    }


    private PovHandPhysicsPose()
    {}
}
