package mchorse.bbs_mod.pov.clip;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera clip enabling first-person / third-person POV camera, hand, HUD, and overlay playback.
 */
public class PovClip extends CameraClip
{
    private static IHeadLookEvaluator headLookEvaluator;

    public final ValueInt selector = new ValueInt("selector", -1);
    public final ValueBoolean hands = new ValueBoolean("hands", true);
    public final ValueBoolean hud = new ValueBoolean("hud", true);
    public final ValueBoolean crosshair = new ValueBoolean("crosshair", true);
    public final ValueBoolean actions = new ValueBoolean("actions", true);
    public final ValueBoolean screenEffects = new ValueBoolean("screen_effects", true);
    public final ValueBoolean cursor = new ValueBoolean("cursor", true);
    public final ValueBoolean cameraShake = new ValueBoolean("camera_shake", true);

    public final ValueBoolean headLook = new ValueBoolean("head_look", true);
    public final ValueBoolean hardcoreLook = new ValueBoolean("hardcore_look", false);
    public final ValueBoolean blockOutline = new ValueBoolean("block_outline", true);
    public final ValueInt perspective = new ValueInt("perspective", 0, 0, 2);
    public final ValueFloat fov = new ValueFloat("fov", 70F, 1F, 180F);
    public final KeyframeChannel<Float> fovKeyframes = new KeyframeChannel<>("fov_keyframes", KeyframeFactories.FLOAT);


    public static void setHeadLookEvaluator(IHeadLookEvaluator evaluator)
    {
        headLookEvaluator = evaluator;
    }


    public PovClip()
    {
        super();

        this.add(this.selector);
        this.add(this.hands);
        this.add(this.hud);
        this.add(this.crosshair);
        this.add(this.actions);
        this.add(this.screenEffects);
        this.add(this.cursor);
        this.add(this.cameraShake);

        this.add(this.headLook);
        this.add(this.hardcoreLook);
        this.add(this.blockOutline);
        this.add(this.perspective);
        this.add(this.fov);
        this.add(this.fovKeyframes);
    }


    /**
     * Switches perspective and synchronizes 1P-only {@code hands} and {@code crosshair} defaults.
     */
    public void setPerspective(int perspective)
    {
        int clamped = Math.max(0, Math.min(2, perspective));
        boolean firstPerson = clamped == 0;

        this.perspective.set(clamped);
        this.hands.set(firstPerson);
        this.crosshair.set(firstPerson);
    }


    /**
     * Evaluates effective FOV from keyframe track if populated, otherwise static {@link #fov}.
     */
    public float getEffectiveFov(ClipContext context)
    {
        if (!this.fovKeyframes.isEmpty() && context != null)
        {
            return Math.max(1F, Math.min(180F, this.fovKeyframes.interpolate(context.relativeTick + context.transition)));
        }

        return this.fov.get();
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        if (headLookEvaluator != null)
        {
            headLookEvaluator.apply(this, context, position);
        }
        else if (PovCameraClips.isTopPovClip(context.clips, this, context.ticks))
        {
            position.angle.fov = this.getEffectiveFov(context);
        }
    }


    @Override
    protected Clip create()
    {
        return new PovClip();
    }


    /**
     * Client-side head-look and perspective camera evaluator hook.
     */
    @FunctionalInterface
    public interface IHeadLookEvaluator
    {
        public void apply(PovClip clip, ClipContext context, Position position);
    }
}
