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
    public final ValueBoolean gui = new ValueBoolean("gui", true);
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
    public final KeyframeChannel<Integer> perspectiveKeyframes = new KeyframeChannel<>("perspective_keyframes", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> headLookKeyframes = new KeyframeChannel<>("head_look_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hardcoreLookKeyframes = new KeyframeChannel<>("hardcore_look_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> blockOutlineKeyframes = new KeyframeChannel<>("block_outline_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> handsKeyframes = new KeyframeChannel<>("hands_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudKeyframes = new KeyframeChannel<>("hud_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> guiKeyframes = new KeyframeChannel<>("gui_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> crosshairKeyframes = new KeyframeChannel<>("crosshair_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> actionsKeyframes = new KeyframeChannel<>("actions_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> screenEffectsKeyframes = new KeyframeChannel<>("screen_effects_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> cursorKeyframes = new KeyframeChannel<>("cursor_keyframes", KeyframeFactories.BOOLEAN);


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
        this.add(this.gui);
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
        this.add(this.perspectiveKeyframes);
        this.add(this.headLookKeyframes);
        this.add(this.hardcoreLookKeyframes);
        this.add(this.blockOutlineKeyframes);
        this.add(this.handsKeyframes);
        this.add(this.hudKeyframes);
        this.add(this.guiKeyframes);
        this.add(this.crosshairKeyframes);
        this.add(this.actionsKeyframes);
        this.add(this.screenEffectsKeyframes);
        this.add(this.cursorKeyframes);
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


    private static boolean evalFlag(KeyframeChannel<Boolean> channel, ValueBoolean fallback, float relativeTick)
    {
        if (channel != null && !channel.isEmpty())
        {
            return Boolean.TRUE.equals(channel.interpolate(relativeTick));
        }

        return fallback.get();
    }


    public int getEffectivePerspective(float relativeTick)
    {
        if (!this.perspectiveKeyframes.isEmpty())
        {
            Integer value = this.perspectiveKeyframes.interpolate(relativeTick);

            if (value != null)
            {
                return Math.max(0, Math.min(2, value));
            }
        }

        return this.perspective.get();
    }


    public boolean isHeadLookActive(float relativeTick)
    {
        return evalFlag(this.headLookKeyframes, this.headLook, relativeTick);
    }


    public boolean isHardcoreLookActive(float relativeTick)
    {
        return evalFlag(this.hardcoreLookKeyframes, this.hardcoreLook, relativeTick);
    }


    public boolean isBlockOutlineActive(float relativeTick)
    {
        return evalFlag(this.blockOutlineKeyframes, this.blockOutline, relativeTick);
    }


    public boolean isHandsActive(float relativeTick)
    {
        return evalFlag(this.handsKeyframes, this.hands, relativeTick);
    }


    public boolean isHudActive(float relativeTick)
    {
        return evalFlag(this.hudKeyframes, this.hud, relativeTick);
    }


    public boolean isGuiActive(float relativeTick)
    {
        return evalFlag(this.guiKeyframes, this.gui, relativeTick);
    }


    public boolean isCrosshairActive(float relativeTick)
    {
        return evalFlag(this.crosshairKeyframes, this.crosshair, relativeTick);
    }


    public boolean isActionsActive(float relativeTick)
    {
        return evalFlag(this.actionsKeyframes, this.actions, relativeTick);
    }


    public boolean isScreenEffectsActive(float relativeTick)
    {
        return evalFlag(this.screenEffectsKeyframes, this.screenEffects, relativeTick);
    }


    public boolean isCursorActive(float relativeTick)
    {
        return evalFlag(this.cursorKeyframes, this.cursor, relativeTick);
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
