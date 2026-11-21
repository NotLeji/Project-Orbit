package mchorse.bbs_mod.pov.clip;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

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
    public final ValueFloat hudScale = new ValueFloat("hud_scale", 1F, 0.05F, 10F);
    public final ValueFloat hudX = new ValueFloat("hud_x", 0F, -1000F, 1000F);
    public final ValueFloat hudY = new ValueFloat("hud_y", 0F, -1000F, 1000F);
    public final ValueFloat guiScale = new ValueFloat("gui_scale", 1F, 0.05F, 10F);
    public final ValueFloat guiX = new ValueFloat("gui_x", 0F, -1000F, 1000F);
    public final ValueFloat guiY = new ValueFloat("gui_y", 0F, -1000F, 1000F);
    public final ValueFloat cursorScale = new ValueFloat("cursor_scale", 1F, 0.05F, 10F);

    public final KeyframeChannel<Float> fovKeyframes = new KeyframeChannel<>("fov_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> perspectiveKeyframes = new KeyframeChannel<>("perspective_keyframes", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> headLookKeyframes = new KeyframeChannel<>("head_look_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hardcoreLookKeyframes = new KeyframeChannel<>("hardcore_look_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> blockOutlineKeyframes = new KeyframeChannel<>("block_outline_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> handsKeyframes = new KeyframeChannel<>("hands_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudKeyframes = new KeyframeChannel<>("hud_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> hudScaleKeyframes = new KeyframeChannel<>("hud_scale_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> hudXKeyframes = new KeyframeChannel<>("hud_x_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> hudYKeyframes = new KeyframeChannel<>("hud_y_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> guiKeyframes = new KeyframeChannel<>("gui_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> guiScaleKeyframes = new KeyframeChannel<>("gui_scale_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> guiXKeyframes = new KeyframeChannel<>("gui_x_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> guiYKeyframes = new KeyframeChannel<>("gui_y_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> crosshairKeyframes = new KeyframeChannel<>("crosshair_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> actionsKeyframes = new KeyframeChannel<>("actions_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> screenEffectsKeyframes = new KeyframeChannel<>("screen_effects_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> cursorKeyframes = new KeyframeChannel<>("cursor_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> cursorScaleKeyframes = new KeyframeChannel<>("cursor_scale_keyframes", KeyframeFactories.FLOAT);


    public static void setHeadLookEvaluator(IHeadLookEvaluator evaluator)
    {
        headLookEvaluator = evaluator;
    }


    private static boolean evalFlag(KeyframeChannel<Boolean> channel, ValueBoolean fallback, float relativeTick)
    {
        if (channel != null && !channel.isEmpty())
        {
            return Boolean.TRUE.equals(channel.interpolate(relativeTick));
        }

        return fallback.get();
    }


    private static float evalFloat(KeyframeChannel<Float> channel, ValueFloat fallback, float relativeTick, float min, float max)
    {
        Float value = (channel != null && !channel.isEmpty()) ? channel.interpolate(relativeTick) : null;
        float resolved = value != null ? value : fallback.get();

        return MathUtils.clamp(resolved, min, max);
    }


    private static Transform applyOffsetAndScale(Transform base, float scale, float offsetX, float offsetY)
    {
        Transform result = (base == null ? Transform.DEFAULT : base).copy();

        result.translate.x += offsetX;
        result.translate.y += offsetY;
        result.scale.mul(scale, scale, scale);

        return result;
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
        this.add(this.hudScale);
        this.add(this.hudX);
        this.add(this.hudY);
        this.add(this.guiScale);
        this.add(this.guiX);
        this.add(this.guiY);
        this.add(this.cursorScale);
        this.add(this.fovKeyframes);
        this.add(this.perspectiveKeyframes);
        this.add(this.headLookKeyframes);
        this.add(this.hardcoreLookKeyframes);
        this.add(this.blockOutlineKeyframes);
        this.add(this.handsKeyframes);
        this.add(this.hudKeyframes);
        this.add(this.hudScaleKeyframes);
        this.add(this.hudXKeyframes);
        this.add(this.hudYKeyframes);
        this.add(this.guiKeyframes);
        this.add(this.guiScaleKeyframes);
        this.add(this.guiXKeyframes);
        this.add(this.guiYKeyframes);
        this.add(this.crosshairKeyframes);
        this.add(this.actionsKeyframes);
        this.add(this.screenEffectsKeyframes);
        this.add(this.cursorKeyframes);
        this.add(this.cursorScaleKeyframes);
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


    public float getEffectiveHudScale(float relativeTick)
    {
        return evalFloat(this.hudScaleKeyframes, this.hudScale, relativeTick, 0.05F, 10F);
    }


    public float getEffectiveHudX(float relativeTick)
    {
        return evalFloat(this.hudXKeyframes, this.hudX, relativeTick, -1000F, 1000F);
    }


    public float getEffectiveHudY(float relativeTick)
    {
        return evalFloat(this.hudYKeyframes, this.hudY, relativeTick, -1000F, 1000F);
    }


    public boolean isGuiActive(float relativeTick)
    {
        return evalFlag(this.guiKeyframes, this.gui, relativeTick);
    }


    public float getEffectiveGuiScale(float relativeTick)
    {
        return evalFloat(this.guiScaleKeyframes, this.guiScale, relativeTick, 0.05F, 10F);
    }


    public float getEffectiveGuiX(float relativeTick)
    {
        return evalFloat(this.guiXKeyframes, this.guiX, relativeTick, -1000F, 1000F);
    }


    public float getEffectiveGuiY(float relativeTick)
    {
        return evalFloat(this.guiYKeyframes, this.guiY, relativeTick, -1000F, 1000F);
    }


    /**
     * Combines a base HUD master transform with this clip's HUD offset and uniform scale.
     */
    public Transform applyHudTransform(Transform base, float relativeTick)
    {
        return applyOffsetAndScale(base, this.getEffectiveHudScale(relativeTick), this.getEffectiveHudX(relativeTick), this.getEffectiveHudY(relativeTick));
    }


    /**
     * Combines a base GUI transform with this clip's GUI offset and uniform scale.
     */
    public Transform applyGuiTransform(Transform base, float relativeTick)
    {
        return applyOffsetAndScale(base, this.getEffectiveGuiScale(relativeTick), this.getEffectiveGuiX(relativeTick), this.getEffectiveGuiY(relativeTick));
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


    public float getEffectiveCursorScale(float relativeTick)
    {
        return evalFloat(this.cursorScaleKeyframes, this.cursorScale, relativeTick, 0.05F, 10F);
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
