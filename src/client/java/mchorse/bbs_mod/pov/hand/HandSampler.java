package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.film.replays.tracks.TrackKind;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.Map;

/**
 * Samples {@link RecordedHandData} and {@link Character} equipment channels into a {@link HandState}.
 */
public class HandSampler
{
    private static final String DEFAULT_HAND_MODEL = "player/steve";


    /**
     * Unwraps cyclic {@code [0, 1]} swing progress across wrap boundaries when {@code v0 > 0 && v1 < v0}.
     */
    public static float unwrapCyclic(float v0, float v1, float frac)
    {
        if (v0 > 0F && v1 < v0)
        {
            float wrapped = (v0 + (v1 + 1F - v0) * frac) % 1F;

            return wrapped < 0F ? wrapped + 1F : wrapped;
        }

        return Lerps.lerp(v0, v1, frac);
    }


    /**
     * Samples a swing progress channel using cyclic unwrapping between adjacent keys.
     */
    public static float sampleSwingProgress(KeyframeChannel<Float> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return 0F;
        }

        int wholeTick = (int) Math.floor(tick);
        float transition = tick - wholeTick;
        float current = MathUtils.clamp(channel.interpolate((float) wholeTick), 0F, 1F);

        if (transition <= 0F)
        {
            return current;
        }

        float next = MathUtils.clamp(channel.interpolate((float) (wholeTick + 1)), 0F, 1F);

        if (current > 0F && next < current)
        {
            return unwrapCyclic(current, next, transition);
        }

        return MathUtils.clamp(channel.interpolate(tick), 0F, 1F);
    }


    /**
     * Inverts recorded equip lowering ({@code 1F - channelValue}) unless actively scoping a spyglass.
     */
    public static float invertEquip(float channelValue, boolean scopingSpyglass)
    {
        return scopingSpyglass ? 1F : MathUtils.clamp(1F - channelValue, 0F, 1F);
    }


    /**
     * Computes camera lag and bobbing inertia influence as {@code 1F - max(fix)}.
     */
    public static float computeLagInfluence(Pose pose, PoseTransform rightPose, PoseTransform leftPose)
    {
        float maxFix = 0F;

        if (rightPose != null)
        {
            maxFix = Math.max(maxFix, rightPose.fix);
        }

        if (leftPose != null)
        {
            maxFix = Math.max(maxFix, leftPose.fix);
        }

        if (pose != null)
        {
            for (PoseTransform transform : pose.transforms.values())
            {
                if (transform != null)
                {
                    maxFix = Math.max(maxFix, transform.fix);
                }
            }
        }

        return MathUtils.clamp(1F - MathUtils.clamp(maxFix, 0F, 1F), 0F, 1F);
    }


    /**
     * Resolves the inherited hand base form: {@code pov_base_form -> replay.form -> "player/steve"}.
     */
    public static Form resolveBaseForm(Character replay)
    {
        if (replay == null)
        {
            return createDefaultHandForm();
        }

        return resolveBaseForm(replay.keyframes.hand.baseForm.get(), replay.form.get());
    }


    /**
     * Resolves the inherited hand base form from explicit base and replay form candidates.
     */
    public static Form resolveBaseForm(Form povBase, Form replayForm)
    {
        if (povBase != null)
        {
            return povBase;
        }

        if (replayForm instanceof ModelForm)
        {
            return replayForm;
        }

        return createDefaultHandForm();
    }


    /**
     * Creates the fallback {@code "player/steve"} {@link ModelForm} for first-person hands.
     */
    public static ModelForm createDefaultHandForm()
    {
        ModelForm fallback = new ModelForm();

        fallback.model.set(DEFAULT_HAND_MODEL);

        return fallback;
    }


    /**
     * Resolves the effective model path for the hand after applying {@code pov_hand_model}.
     */
    public static String resolveEffectiveModel(Form baseForm, HandState state)
    {
        if (state != null && state.model != null && !state.model.isEmpty())
        {
            return state.model;
        }

        if (baseForm instanceof ModelForm modelForm && !modelForm.model.get().isEmpty())
        {
            return modelForm.model.get();
        }

        return DEFAULT_HAND_MODEL;
    }


    /**
     * Resolves the effective hand texture; inherits base texture only if model matches base model.
     */
    public static Link resolveEffectiveTexture(Form baseForm, HandState state)
    {
        if (state != null && state.texture != null)
        {
            return state.texture;
        }

        if (baseForm instanceof ModelForm modelForm)
        {
            String baseModel = modelForm.model.get();
            String effectiveModel = resolveEffectiveModel(baseForm, state);

            if (effectiveModel.equals(baseModel))
            {
                return modelForm.texture.get();
            }
        }

        return null;
    }


    /**
     * Samples all POV hand channels from {@code replay} at {@code exactTick}.
     */
    public static HandState sample(Character replay, float exactTick)
    {
        return sample(replay == null ? null : replay.keyframes, exactTick);
    }


    /**
     * Samples all POV hand channels from {@code keyframes} at {@code exactTick}.
     */
    public static HandState sample(CharacterKeyframes keyframes, float exactTick)
    {
        HandState state = new HandState();

        if (keyframes == null)
        {
            return state;
        }

        RecordedHandData hand = keyframes.hand;

        state.visible = hand.visible.isEmpty() ? true : hand.visible.interpolate(exactTick, true);
        state.model = hand.model.isEmpty() ? "" : hand.model.interpolate(exactTick, "");
        state.texture = hand.texture.isEmpty() ? null : hand.texture.interpolate(exactTick, null);
        state.color.copy(hand.color.isEmpty() ? Color.white() : hand.color.interpolate(exactTick, Color.white()));
        state.colorOverlay.copy(hand.colorOverlay.isEmpty() ? new Color(1F, 1F, 1F, 0F) : hand.colorOverlay.interpolate(exactTick, new Color(1F, 1F, 1F, 0F)));
        state.cameraOffset.copy(hand.cameraOffset.isEmpty() ? new Transform() : hand.cameraOffset.interpolate(exactTick, new Transform()));
        state.pose.copy(hand.pose.isEmpty() ? new Pose() : hand.pose.interpolate(exactTick, new Pose()));
        state.itemPose.copy(hand.itemPose.isEmpty() ? new Pose() : hand.itemPose.interpolate(exactTick, new Pose()));
        state.rightHandVisible = hand.rightHandVisible.isEmpty() ? true : hand.rightHandVisible.interpolate(exactTick, true);
        state.leftHandVisible = hand.leftHandVisible.isEmpty() ? false : hand.leftHandVisible.interpolate(exactTick, false);
        state.rightPose.copy(hand.rightPose.isEmpty() ? new PoseTransform() : hand.rightPose.interpolate(exactTick, new PoseTransform()));
        state.leftPose.copy(hand.leftPose.isEmpty() ? new PoseTransform() : hand.leftPose.interpolate(exactTick, new PoseTransform()));
        state.mainArm = hand.mainArm.isEmpty() ? false : hand.mainArm.interpolate(exactTick, false);

        state.worldInteraction = hand.worldInteraction.isEmpty() ? true : hand.worldInteraction.interpolate(exactTick, true);
        state.replayInteraction = hand.replayInteraction.isEmpty() ? true : hand.replayInteraction.interpolate(exactTick, true);

        state.rightSwingProgress = sampleSwingProgress(hand.rightSwingProgress, exactTick);
        state.leftSwingProgress = sampleSwingProgress(hand.leftSwingProgress, exactTick);
        state.activeHand = MathUtils.clamp(sampleFloored(hand.activeHand, exactTick, 0), 0, 2);
        state.activeItem = hand.activeItem.isEmpty() ? null : sampleFloored(hand.activeItem, exactTick, null);
        state.showUseParticles = hand.showUseParticles.isEmpty() ? true : hand.showUseParticles.interpolate(exactTick, true);
        state.useTime = Math.max(0, sampleFloored(hand.useTime, exactTick, 0));
        state.bobPhase = hand.bobPhase.isEmpty() ? 0F : hand.bobPhase.interpolate(exactTick, 0F);
        state.bobStrength = Math.max(0F, hand.bobStrength.isEmpty() ? 0F : hand.bobStrength.interpolate(exactTick, 0F));
        state.viewYaw = keyframes.yaw.isEmpty() ? 0F : keyframes.yaw.interpolate(exactTick, 0D).floatValue();
        state.viewPitch = keyframes.pitch.isEmpty() ? 0F : keyframes.pitch.interpolate(exactTick, 0D).floatValue();
        state.renderYaw = hand.renderYaw.isEmpty() ? state.viewYaw : hand.renderYaw.interpolate(exactTick, state.viewYaw);
        state.renderPitch = hand.renderPitch.isEmpty() ? state.viewPitch : hand.renderPitch.interpolate(exactTick, state.viewPitch);

        int selectedSlot = keyframes.getSelectedSlot(exactTick);

        state.mainHandItem = keyframes.hotbar.get(selectedSlot).isEmpty() ? null : keyframes.hotbar.get(selectedSlot).interpolate(exactTick, null);
        state.offHandItem = keyframes.offHand.isEmpty() ? null : keyframes.offHand.interpolate(exactTick, null);

        boolean mainSpyglass = state.activeHand == 1 && isSpyglass(state.activeItem);
        boolean offSpyglass = state.activeHand == 2 && isSpyglass(state.activeItem);

        state.mainEquip = invertEquip(hand.mainEquip.isEmpty() ? 0F : hand.mainEquip.interpolate(exactTick, 0F), mainSpyglass);
        state.offEquip = invertEquip(hand.offEquip.isEmpty() ? 0F : hand.offEquip.interpolate(exactTick, 0F), offSpyglass);
        state.lagInfluence = computeLagInfluenceWithTracks(state.pose, state.rightPose, state.leftPose, hand.handPoseTracks, exactTick);

        return state;
    }


    private static boolean isSpyglass(ItemStack stack)
    {
        return stack != null && !stack.isEmpty() && stack.isOf(Items.SPYGLASS);
    }


    private static float computeLagInfluenceWithTracks(Pose pose, PoseTransform rightPose, PoseTransform leftPose, FormProperties tracks, float exactTick)
    {
        float maxFix = 1F - computeLagInfluence(pose, rightPose, leftPose);

        if (tracks != null)
        {
            for (Map.Entry<TrackId, KeyframeChannel> entry : tracks.tracks.entrySet())
            {
                if (entry.getKey().is(TrackKind.BONE) && !entry.getValue().isEmpty())
                {
                    Object value = entry.getValue().interpolate(exactTick);

                    if (value instanceof PoseTransform boneTransform)
                    {
                        maxFix = Math.max(maxFix, boneTransform.fix);
                    }
                }
            }
        }

        return MathUtils.clamp(1F - MathUtils.clamp(maxFix, 0F, 1F), 0F, 1F);
    }


    private static <T> T sampleFloored(KeyframeChannel<T> channel, float tick, T defaultValue)
    {
        if (channel == null || channel.isEmpty())
        {
            return defaultValue;
        }

        KeyframeSegment<T> segment = channel.find(tick);

        if (segment == null)
        {
            return defaultValue;
        }

        if (tick >= segment.b.getTick())
        {
            return segment.b.getValue();
        }

        return segment.a.getValue();
    }
}
