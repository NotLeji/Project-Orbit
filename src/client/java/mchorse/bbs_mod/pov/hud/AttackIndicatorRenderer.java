package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Renders the {@code 16x4} crosshair attack cooldown bar from {@code hotbar_attack_cooldown}
 * or reconstructed main-hand weapon attack speed ({@code 20.0 / (4.0 + mod)}).
 */
public class AttackIndicatorRenderer
{
    public static final int WIDTH = 16;
    public static final int HEIGHT = 4;
    public static final double BASE_ATTACK_SPEED = 4D;

    private static final Identifier BACKGROUND_TEXTURE = Identifier.ofVanilla("hud/crosshair_attack_indicator_background");
    private static final Identifier PROGRESS_TEXTURE = Identifier.ofVanilla("hud/crosshair_attack_indicator_progress");


    /**
     * Computes effective attack speed from the base {@code 4.0} player speed plus item modifier.
     */
    public static double computeAttackSpeed(double modifierSum)
    {
        return Math.max(0.001D, BASE_ATTACK_SPEED + modifierSum);
    }


    /**
     * Computes full attack cooldown duration in ticks using {@code 20.0 / (4.0 + mod)}.
     */
    public static double computeCooldownTicks(double modifierSum)
    {
        return 20D / computeAttackSpeed(modifierSum);
    }


    /**
     * Computes clamped {@code [0, 1]} attack cooldown progress from elapsed swing ticks and speed modifier.
     */
    public static float computeCooldownProgress(double elapsedTicks, double modifierSum)
    {
        if (elapsedTicks <= 0D)
        {
            return 0F;
        }

        double duration = computeCooldownTicks(modifierSum);

        return (float) MathUtils.clamp(elapsedTicks / duration, 0D, 1D);
    }


    /**
     * Returns whether the crosshair attack cooldown bar should be rendered for {@code progress}.
     */
    public static boolean shouldRenderBar(float progress)
    {
        return progress >= 0F && progress < 1F;
    }


    /**
     * Sums main-hand {@code GENERIC_ATTACK_SPEED} additive modifiers on {@code stack}.
     */
    public static double extractAttackSpeedModifier(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return 0D;
        }

        double[] sum = new double[1];

        stack.applyAttributeModifiers(EquipmentSlot.MAINHAND, (attribute, modifier) ->
        {
            if (EntityAttributes.GENERIC_ATTACK_SPEED.equals(attribute) && modifier.operation() == EntityAttributeModifier.Operation.ADD_VALUE)
            {
                sum[0] += modifier.value();
            }
        });

        return sum[0];
    }


    /**
     * Resolves {@code [0, 1]} attack cooldown progress from {@code hotbar_attack_cooldown}, or falls back
     * to reconstructing cooldown progress from main-hand swing keyframes and weapon attack speed.
     */
    public static float resolveCooldownProgress(CharacterKeyframes keyframes, float exactTick)
    {
        if (keyframes == null)
        {
            return 1F;
        }

        if (!keyframes.hud.attackCooldown.isEmpty())
        {
            return MathUtils.clamp(keyframes.hud.attackCooldown.interpolate(exactTick), 0F, 1F);
        }

        boolean leftMain = !keyframes.hand.mainArm.isEmpty() && Boolean.TRUE.equals(keyframes.hand.mainArm.interpolate(exactTick));
        KeyframeChannel<Float> swingChannel = leftMain ? keyframes.hand.leftSwingProgress : keyframes.hand.rightSwingProgress;

        if (swingChannel.isEmpty())
        {
            return 1F;
        }

        float swingStart = findLastSwingStart(swingChannel, exactTick);

        if (swingStart < 0F)
        {
            return 1F;
        }

        int slot = keyframes.getSelectedSlot(exactTick);
        double mod = keyframes.drivesHotbarSlot(slot) ? extractAttackSpeedModifier(keyframes.getMainHandStack(exactTick)) : 0D;

        return computeCooldownProgress(exactTick - swingStart, mod);
    }


    /**
     * Draws the {@code 16x4} crosshair cooldown bar when Minecraft's attack indicator option is {@code CROSSHAIR}.
     */
    public static void render(DrawContext drawContext, MinecraftClient mc, CharacterKeyframes keyframes, float exactTick, int originX, int originY, int width, int height)
    {
        if (mc == null || mc.options == null || mc.options.getAttackIndicator().getValue() != AttackIndicator.CROSSHAIR)
        {
            return;
        }

        float progress = resolveCooldownProgress(keyframes, exactTick);

        if (!shouldRenderBar(progress))
        {
            return;
        }

        int x = originX + width / 2 - WIDTH / 2;
        int y = originY + height / 2 - 7 + 16;
        int fillWidth = Math.min(WIDTH, Math.max(0, (int) (progress * 17F)));

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            GlStateManager.SrcFactor.ONE_MINUS_DST_COLOR,
            GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR,
            GlStateManager.SrcFactor.ONE,
            GlStateManager.DstFactor.ZERO
        );
        drawContext.drawGuiTexture(BACKGROUND_TEXTURE, x, y, WIDTH, HEIGHT);
        drawContext.drawGuiTexture(PROGRESS_TEXTURE, WIDTH, HEIGHT, 0, 0, x, y, fillWidth, HEIGHT);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }


    private static float findLastSwingStart(KeyframeChannel<Float> channel, float exactTick)
    {
        List<Keyframe<Float>> keys = channel.getKeyframes();
        float prevVal = 0F;
        float lastStart = -1F;

        for (Keyframe<Float> key : keys)
        {
            if (key.getTick() > exactTick)
            {
                break;
            }

            float val = key.getValue();

            if (val > 0F && (prevVal <= 0F || val < prevVal))
            {
                lastStart = key.getTick();
            }

            prevVal = val;
        }

        return lastStart;
    }
}
