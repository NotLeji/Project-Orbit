package mchorse.bbs_mod.pov.clip;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.misc.ValueVector4f;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;
import org.joml.Vector4f;

/**
 * Camera clip enabling first-person / third-person POV camera, hand, HUD, and overlay playback.
 */
public class PovClip extends CameraClip
{
    public static final int HUD_MODE_AUTO = 0;
    public static final int HUD_MODE_SURVIVAL = 1;
    public static final int HUD_MODE_CREATIVE = 2;
    public static final int HUD_MODE_HARDCORE = 3;
    public static final int HUD_MODE_SPECTATOR = 4;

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
    public final ValueBoolean firstPersonModel = new ValueBoolean("first_person_model", false);
    public final ValueBoolean blockOutline = new ValueBoolean("block_outline", true);
    public final ValueInt perspective = new ValueInt("perspective", 0, 0, 2);
    public final ValueFloat fov = new ValueFloat("fov", 70F, 1F, 180F);
    public final ValueInt hudGameMode = new ValueInt("hud_game_mode", HUD_MODE_AUTO, HUD_MODE_AUTO, HUD_MODE_SPECTATOR);
    public final ValueBoolean hudHearts = new ValueBoolean("hud_hearts", true);
    public final ValueBoolean hudFood = new ValueBoolean("hud_food", true);
    public final ValueBoolean hudArmor = new ValueBoolean("hud_armor", true);
    public final ValueBoolean hudAir = new ValueBoolean("hud_air", true);
    public final ValueBoolean hudExperience = new ValueBoolean("hud_experience", true);
    public final ValueFloat hudScale = new ValueFloat("hud_scale", 1F, 0.05F, 10F);
    public final ValueFloat hudX = new ValueFloat("hud_x", 0F, -1000F, 1000F);
    public final ValueFloat hudY = new ValueFloat("hud_y", 0F, -1000F, 1000F);
    public final ValueFloat guiScale = new ValueFloat("gui_scale", 1F, 0.05F, 10F);
    public final ValueFloat guiX = new ValueFloat("gui_x", 0F, -1000F, 1000F);
    public final ValueFloat guiY = new ValueFloat("gui_y", 0F, -1000F, 1000F);
    public final ValueString deathMessage = new ValueString("death_message", "");
    public final ValueFloat cursorScale = new ValueFloat("cursor_scale", 1F, 0.05F, 10F);
    public final ValueFloat cursorX = new ValueFloat("cursor_x", 0F, -1000F, 1000F);
    public final ValueFloat cursorY = new ValueFloat("cursor_y", 0F, -1000F, 1000F);
    public final ValueLink cursorTexture = new ValueLink("cursor_texture", null);
    public final ValueVector4f cursorCrop = new ValueVector4f("cursor_crop", new Vector4f(0F, 0F, 0F, 0F));

    public final KeyframeChannel<Float> fovKeyframes = new KeyframeChannel<>("fov_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> perspectiveKeyframes = new KeyframeChannel<>("perspective_keyframes", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> headLookKeyframes = new KeyframeChannel<>("head_look_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> firstPersonModelKeyframes = new KeyframeChannel<>("first_person_model_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> blockOutlineKeyframes = new KeyframeChannel<>("block_outline_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> handsKeyframes = new KeyframeChannel<>("hands_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudKeyframes = new KeyframeChannel<>("hud_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> hudGameModeKeyframes = new KeyframeChannel<>("hud_game_mode_keyframes", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> hudHeartsKeyframes = new KeyframeChannel<>("hud_hearts_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudFoodKeyframes = new KeyframeChannel<>("hud_food_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudArmorKeyframes = new KeyframeChannel<>("hud_armor_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudAirKeyframes = new KeyframeChannel<>("hud_air_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> hudExperienceKeyframes = new KeyframeChannel<>("hud_experience_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> hudScaleKeyframes = new KeyframeChannel<>("hud_scale_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> hudXKeyframes = new KeyframeChannel<>("hud_x_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> hudYKeyframes = new KeyframeChannel<>("hud_y_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> guiKeyframes = new KeyframeChannel<>("gui_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> guiScaleKeyframes = new KeyframeChannel<>("gui_scale_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> guiXKeyframes = new KeyframeChannel<>("gui_x_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> guiYKeyframes = new KeyframeChannel<>("gui_y_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<String> deathMessageKeyframes = new KeyframeChannel<>("death_message_keyframes", KeyframeFactories.STRING);
    public final KeyframeChannel<Boolean> crosshairKeyframes = new KeyframeChannel<>("crosshair_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> actionsKeyframes = new KeyframeChannel<>("actions_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> screenEffectsKeyframes = new KeyframeChannel<>("screen_effects_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> cursorKeyframes = new KeyframeChannel<>("cursor_keyframes", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> cursorScaleKeyframes = new KeyframeChannel<>("cursor_scale_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> cursorXKeyframes = new KeyframeChannel<>("cursor_x_keyframes", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> cursorYKeyframes = new KeyframeChannel<>("cursor_y_keyframes", KeyframeFactories.FLOAT);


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


    private static int evalInt(KeyframeChannel<Integer> channel, ValueInt fallback, float relativeTick, int min, int max)
    {
        Integer value = (channel != null && !channel.isEmpty()) ? channel.interpolate(relativeTick) : null;
        int resolved = value != null ? value : fallback.get();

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

        this.perspective.modes(
            IKey.constant("First-person"),
            IKey.constant("Third-person Back"),
            IKey.constant("Third-person Front")
        );
        this.hudGameMode.modes(
            IKey.constant("Auto"),
            IKey.constant("Survival"),
            IKey.constant("Creative"),
            IKey.constant("Hardcore"),
            IKey.constant("Spectator")
        );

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
        this.add(this.firstPersonModel);
        this.add(this.blockOutline);
        this.add(this.perspective);
        this.add(this.fov);
        this.add(this.hudGameMode);
        this.add(this.hudHearts);
        this.add(this.hudFood);
        this.add(this.hudArmor);
        this.add(this.hudAir);
        this.add(this.hudExperience);
        this.add(this.hudScale);
        this.add(this.hudX);
        this.add(this.hudY);
        this.add(this.guiScale);
        this.add(this.guiX);
        this.add(this.guiY);
        this.add(this.deathMessage);
        this.add(this.cursorScale);
        this.add(this.cursorX);
        this.add(this.cursorY);
        this.add(this.cursorTexture);
        this.add(this.cursorCrop);
        this.add(this.fovKeyframes);
        this.add(this.perspectiveKeyframes);
        this.add(this.headLookKeyframes);
        this.add(this.firstPersonModelKeyframes);
        this.add(this.blockOutlineKeyframes);
        this.add(this.handsKeyframes);
        this.add(this.hudKeyframes);
        this.add(this.hudGameModeKeyframes);
        this.add(this.hudHeartsKeyframes);
        this.add(this.hudFoodKeyframes);
        this.add(this.hudArmorKeyframes);
        this.add(this.hudAirKeyframes);
        this.add(this.hudExperienceKeyframes);
        this.add(this.hudScaleKeyframes);
        this.add(this.hudXKeyframes);
        this.add(this.hudYKeyframes);
        this.add(this.guiKeyframes);
        this.add(this.guiScaleKeyframes);
        this.add(this.guiXKeyframes);
        this.add(this.guiYKeyframes);
        this.add(this.deathMessageKeyframes);
        this.add(this.crosshairKeyframes);
        this.add(this.actionsKeyframes);
        this.add(this.screenEffectsKeyframes);
        this.add(this.cursorKeyframes);
        this.add(this.cursorScaleKeyframes);
        this.add(this.cursorXKeyframes);
        this.add(this.cursorYKeyframes);
    }


    /**
     * Switches perspective and synchronizes 1P-only {@code hands} and {@code crosshair} defaults.
     */
    public void setPerspective(int perspective)
    {
        int clamped = MathUtils.clamp(perspective, 0, 2);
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
        if (context == null)
        {
            return this.fov.get();
        }

        return evalFloat(this.fovKeyframes, this.fov, context.relativeTick + context.transition, 1F, 180F);
    }


    public int getEffectivePerspective(float relativeTick)
    {
        return evalInt(this.perspectiveKeyframes, this.perspective, relativeTick, 0, 2);
    }


    public boolean isHeadLookActive(float relativeTick)
    {
        return evalFlag(this.headLookKeyframes, this.headLook, relativeTick);
    }


    public boolean isFirstPersonModelActive(float relativeTick)
    {
        return evalFlag(this.firstPersonModelKeyframes, this.firstPersonModel, relativeTick);
    }


    public int getEffectiveHudGameMode(float relativeTick)
    {
        return evalInt(this.hudGameModeKeyframes, this.hudGameMode, relativeTick, HUD_MODE_AUTO, HUD_MODE_SPECTATOR);
    }


    public boolean isHudHeartsActive(float relativeTick)
    {
        return evalFlag(this.hudHeartsKeyframes, this.hudHearts, relativeTick);
    }


    public boolean isHudFoodActive(float relativeTick)
    {
        return evalFlag(this.hudFoodKeyframes, this.hudFood, relativeTick);
    }


    public boolean isHudArmorActive(float relativeTick)
    {
        return evalFlag(this.hudArmorKeyframes, this.hudArmor, relativeTick);
    }


    public boolean isHudAirActive(float relativeTick)
    {
        return evalFlag(this.hudAirKeyframes, this.hudAir, relativeTick);
    }


    public boolean isHudExperienceActive(float relativeTick)
    {
        return evalFlag(this.hudExperienceKeyframes, this.hudExperience, relativeTick);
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
     * Evaluates custom death message override from keyframe track if populated, otherwise static {@link #deathMessage}.
     */
    public String getEffectiveDeathMessage(float relativeTick)
    {
        if (!this.deathMessageKeyframes.isEmpty())
        {
            String value = this.deathMessageKeyframes.interpolate(relativeTick);

            return value == null ? "" : value;
        }

        String fallback = this.deathMessage.get();

        return fallback == null ? "" : fallback;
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


    public float getEffectiveCursorX(float relativeTick)
    {
        return evalFloat(this.cursorXKeyframes, this.cursorX, relativeTick, -1000F, 1000F);
    }


    public float getEffectiveCursorY(float relativeTick)
    {
        return evalFloat(this.cursorYKeyframes, this.cursorY, relativeTick, -1000F, 1000F);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        if (headLookEvaluator != null)
        {
            headLookEvaluator.apply(this, context, position);
        }
        else if (PovCameraClips.isHighestPovClip(context.clips, this, context.ticks))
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
