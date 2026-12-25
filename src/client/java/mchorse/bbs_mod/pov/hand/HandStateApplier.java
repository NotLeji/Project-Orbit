package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackBehaviours;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.math.Operation;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.OverlayBlend;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Applies descendant {@code pov_hand_pose_tracks}, {@code pov_hand_pose} overlays,
 * model/texture overrides, and color/overlay channels onto a hand {@link Form}.
 */
public class HandStateApplier
{
    private static final Map<Form, CachedForm> WORKING_COPIES = new WeakHashMap<>();


    /**
     * Returns an isolated working copy of {@code baseForm} synced with {@code baseForm}'s
     * pose version and applies {@code state} and {@code handPoseTracks} onto it.
     */
    public static Form prepareRenderForm(Character replay, HandState state, float exactTick)
    {
        Form baseForm = HandSampler.resolveBaseForm(replay);

        if (baseForm == null)
        {
            return null;
        }

        int version = baseForm.getPoseVersion();
        String desiredModel = state != null ? state.model : "";
        CachedForm cached = WORKING_COPIES.get(baseForm);

        if (cached == null || cached.version != version || cached.copy == null || !desiredModel.equals(cached.lastModel))
        {
            cached = new CachedForm(version, desiredModel, FormUtils.copy(baseForm));
            WORKING_COPIES.put(baseForm, cached);
        }

        BaseType sourceParts = baseForm.parts.toData();

        if (!sourceParts.equals(cached.partsData))
        {
            PovBodyPartPlayback.syncParts(cached.copy, sourceParts);
            cached.partsData = sourceParts;
        }

        apply(cached.copy, replay, state, exactTick);

        return cached.copy;
    }


    /**
     * Applies {@code replay.keyframes.hand.handPoseTracks} and {@code state} overlays
     * onto {@code targetForm} using runtime values.
     */
    public static void apply(Form targetForm, Character replay, HandState state, float exactTick)
    {
        apply(targetForm, replay == null ? null : replay.keyframes.hand, state, exactTick);
    }


    /**
     * Applies {@code handData.handPoseTracks} and {@code state} overlays
     * onto {@code targetForm} using runtime values.
     */
    public static void apply(Form targetForm, RecordedHandData handData, HandState state, float exactTick)
    {
        if (targetForm == null)
        {
            return;
        }

        HandBoneUtils.ensureOverlays(targetForm);
        TrackBehaviours.clearOverrides(targetForm);

        if (handData != null)
        {
            handData.handPoseTracks.applyProperties(targetForm, exactTick);
        }

        if (state == null)
        {
            return;
        }

        if (targetForm instanceof ModelForm modelForm)
        {
            applyModelOverrides(modelForm, state);
        }

        if (state.colorOverlay.a > 0F)
        {
            Color overlay = targetForm.overlayColor.get().copy();

            OverlayBlend.stack(overlay, state.colorOverlay);
            targetForm.overlayColor.setRuntimeValue(overlay);
        }
    }


    /**
     * Clears runtime hand tracks and overrides applied to {@code targetForm}.
     */
    public static void reset(Form targetForm, Character replay)
    {
        reset(targetForm, replay == null ? null : replay.keyframes.hand);
    }


    /**
     * Clears runtime hand tracks and overrides applied to {@code targetForm}.
     */
    public static void reset(Form targetForm, RecordedHandData handData)
    {
        if (targetForm == null)
        {
            return;
        }

        if (handData != null)
        {
            handData.handPoseTracks.resetProperties(targetForm);
        }

        TrackBehaviours.clearOverrides(targetForm);
        targetForm.overlayColor.setRuntimeValue(null);

        if (targetForm instanceof ModelForm modelForm)
        {
            modelForm.model.setRuntimeValue(null);
            modelForm.texture.setRuntimeValue(null);
            modelForm.color.setRuntimeValue(null);
            modelForm.pose.setRuntimeValue(null);
            modelForm.poseOverlay.setRuntimeValue(null);
        }
    }


    private static void applyModelOverrides(ModelForm modelForm, HandState state)
    {
        String effectiveModel = HandSampler.resolveEffectiveModel(modelForm, state);

        if (!effectiveModel.equals(modelForm.model.getOriginalValue()))
        {
            modelForm.model.setRuntimeValue(effectiveModel);
        }

        Link effectiveTexture = HandSampler.resolveEffectiveTexture(modelForm, state);

        if (effectiveTexture != null && !effectiveTexture.equals(modelForm.texture.getOriginalValue()))
        {
            modelForm.texture.setRuntimeValue(effectiveTexture);
        }
        else if (effectiveTexture == null && !effectiveModel.equals(modelForm.model.getOriginalValue()))
        {
            /* Texture must not inherit from baseModel when pov_hand_model switches models. */
            modelForm.texture.set(null);
        }

        Color combinedColor = modelForm.color.get().copy();

        combinedColor.mul(state.color);
        modelForm.color.setRuntimeValue(combinedColor);

        if (!state.pose.transforms.isEmpty())
        {
            Pose overlay = modelForm.poseOverlay.get().copy();

            mergePose(overlay, state.pose);
            modelForm.poseOverlay.setRuntimeValue(overlay);
        }
    }


    private static void mergePose(Pose target, Pose overlay)
    {
        for (Map.Entry<String, PoseTransform> entry : overlay.transforms.entrySet())
        {
            PoseTransform dst = target.getOrCreate(entry.getKey());
            PoseTransform src = entry.getValue();

            dst.visible &= src.visible;

            if (!Operation.equals(src.fix, 0F))
            {
                dst.translate.lerp(src.translate, src.fix);
                dst.scale.lerp(src.scale, src.fix);
                dst.lerpRotation(src, src.fix);
            }
            else
            {
                dst.translate.add(src.translate);
                dst.scale.add(src.scale).sub(1F, 1F, 1F);
                dst.addRotation(src);
            }
        }
    }


    private static final class CachedForm
    {
        private final int version;
        private final String lastModel;
        private final Form copy;
        private BaseType partsData;


        private CachedForm(int version, String lastModel, Form copy)
        {
            this.version = version;
            this.lastModel = lastModel;
            this.copy = copy;
        }
    }
}
