package mchorse.bbs_mod.pov.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.Random;

/**
 * Renders POV player vitals inside HUD space: up to 60 rows of hearts with 3-tick blink phase,
 * pale blinking damage fill, low-HP jitter, regen wave, absorption rise-trend blinking, armor,
 * mount hearts (up to 30 slots) hiding food, hunger shake, air bubbles, and XP bar + level.
 */
public class VitalsRenderer
{
    public static final int MAX_CONTAINER_HP = 1200;
    public static final int MAX_HEART_ROWS = 60;
    public static final int MAX_MOUNT_CONTAINER_HP = 60;
    public static final int MAX_MOUNT_SLOTS = 30;
    public static final int HUD_GREEN = 8453920;

    private static final Identifier ARMOR_EMPTY_TEXTURE = Identifier.ofVanilla("hud/armor_empty");
    private static final Identifier ARMOR_HALF_TEXTURE = Identifier.ofVanilla("hud/armor_half");
    private static final Identifier ARMOR_FULL_TEXTURE = Identifier.ofVanilla("hud/armor_full");

    private static final Identifier FOOD_EMPTY_TEXTURE = Identifier.ofVanilla("hud/food_empty");
    private static final Identifier FOOD_HALF_TEXTURE = Identifier.ofVanilla("hud/food_half");
    private static final Identifier FOOD_FULL_TEXTURE = Identifier.ofVanilla("hud/food_full");
    private static final Identifier FOOD_EMPTY_HUNGER_TEXTURE = Identifier.ofVanilla("hud/food_empty_hunger");
    private static final Identifier FOOD_HALF_HUNGER_TEXTURE = Identifier.ofVanilla("hud/food_half_hunger");
    private static final Identifier FOOD_FULL_HUNGER_TEXTURE = Identifier.ofVanilla("hud/food_full_hunger");

    private static final Identifier AIR_TEXTURE = Identifier.ofVanilla("hud/air");
    private static final Identifier AIR_BURSTING_TEXTURE = Identifier.ofVanilla("hud/air_bursting");

    private static final Identifier VEHICLE_CONTAINER_TEXTURE = Identifier.ofVanilla("hud/heart/vehicle_container");
    private static final Identifier VEHICLE_FULL_TEXTURE = Identifier.ofVanilla("hud/heart/vehicle_full");
    private static final Identifier VEHICLE_HALF_TEXTURE = Identifier.ofVanilla("hud/heart/vehicle_half");

    private static final Identifier EXP_BACKGROUND_TEXTURE = Identifier.ofVanilla("hud/experience_bar_background");
    private static final Identifier EXP_PROGRESS_TEXTURE = Identifier.ofVanilla("hud/experience_bar_progress");

    private final Random random = new Random();


    /**
     * Computes heart container slot count clamped to {@code 600} slots ({@code 60} rows).
     */
    public static int computeHealthSlots(int healthContainer)
    {
        int clamped = MathUtils.clamp(healthContainer, 0, MAX_CONTAINER_HP);

        return MathHelper.ceil(clamped / 2D);
    }


    /**
     * Computes total heart row count capped at {@link #MAX_HEART_ROWS}.
     */
    public static int computeHealthRows(int healthSlots, int absorptionSlots)
    {
        int totalSlots = Math.max(0, healthSlots) + Math.max(0, absorptionSlots);

        return Math.min(MAX_HEART_ROWS, MathHelper.ceil(totalSlots / 10D));
    }


    /**
     * Computes vertical spacing per heart row matching vanilla's {@code clamp(10 - (rows - 2), 3, 10)}.
     */
    public static int computeRowStep(int rows)
    {
        return MathUtils.clamp(10 - (rows - 2), 3, 10);
    }


    /**
     * Returns whether the pale blinking damage fill should be drawn for {@code previousHealth}.
     */
    public static boolean shouldDrawPaleDamageFill(boolean showBlinkingPhase, int currentHealth, int previousHealth)
    {
        return showBlinkingPhase && currentHealth < previousHealth;
    }


    /**
     * Returns whether a 3-tick blink cycle is in its visible phase at {@code flashAge}.
     */
    public static boolean isBlinkPhaseActive(boolean heartFlash, int flashAge)
    {
        return heartFlash && Math.max(0, flashAge) / 3 % 2 == 0;
    }


    /**
     * Resolves the 3-tick blink phase from {@code hotbar_heart_flash} at integer tick {@code floorTick}.
     */
    public static boolean resolveHeartFlashPhase(KeyframeChannel<Boolean> flashChannel, int floorTick)
    {
        if (flashChannel == null || flashChannel.isEmpty())
        {
            return false;
        }

        if (!Boolean.TRUE.equals(flashChannel.interpolate(floorTick)))
        {
            return false;
        }

        int startTick = floorTick;

        for (int t = floorTick - 1; t >= 0; t--)
        {
            if (!Boolean.TRUE.equals(flashChannel.interpolate(t)))
            {
                break;
            }

            startTick = t;
        }

        return isBlinkPhaseActive(true, floorTick - startTick);
    }


    /**
     * Resolves {@code previousHealth}, scanning {@code [tick - 20, tick - 1]} max of {@code health} if unkeyed.
     */
    public static int resolvePreviousHealth(RecordedHudData hud, float exactTick, int currentHealth, int healthContainer)
    {
        if (hud == null)
        {
            return currentHealth;
        }

        if (!hud.previousHealth.isEmpty())
        {
            return MathUtils.clamp(hud.previousHealth.interpolate(exactTick), 0, healthContainer);
        }

        if (hud.health.isEmpty())
        {
            return MathUtils.clamp(20, 0, healthContainer);
        }

        int floorTick = (int) Math.floor(exactTick);
        int start = Math.max(0, floorTick - 20);
        int maxHealth = currentHealth;

        for (int t = start; t < floorTick; t++)
        {
            maxHealth = Math.max(maxHealth, hud.health.interpolate(t));
        }

        return MathUtils.clamp(maxHealth, 0, healthContainer);
    }


    /**
     * Computes the active regenerating heart slot index for the {@code -2px} bounce wave, or {@code -1}.
     */
    public static int computeRegenIndex(boolean regeneration, int healthContainer, int currentHealth, int floorTick)
    {
        if (!regeneration)
        {
            return -1;
        }

        int cycle = Math.max(1, MathHelper.ceil(Math.max(healthContainer, currentHealth) + 5F));

        return Math.floorMod(floorTick, cycle);
    }


    /**
     * Returns whether low-HP jitter should apply at {@code currentHealth + absorption <= 4}.
     */
    public static boolean isLowHealthJitter(int currentHealth, int absorption)
    {
        return currentHealth + absorption <= 4;
    }


    /**
     * Returns whether absorption hearts should blink from {@code heartFlash}, {@code absorptionFlash},
     * or a 10-tick absorption rise trend ending at {@code floorTick}.
     */
    public static boolean isAbsorptionBlinking(RecordedHudData hud, int floorTick, boolean showBlinkingPhase)
    {
        if (showBlinkingPhase)
        {
            return true;
        }

        if (hud == null)
        {
            return false;
        }

        if (!hud.absorptionFlash.isEmpty() && Boolean.TRUE.equals(hud.absorptionFlash.interpolate(floorTick)))
        {
            return true;
        }

        if (hud.absorption.isEmpty())
        {
            return false;
        }

        int current = Math.max(0, hud.absorption.interpolate(floorTick));

        if (current <= 0)
        {
            return false;
        }

        int minStart = Math.max(0, floorTick - 10);

        for (int t = floorTick; t > minStart; t--)
        {
            int atT = Math.max(0, hud.absorption.interpolate(t));
            int beforeT = Math.max(0, hud.absorption.interpolate(t - 1));

            if (atT > beforeT)
            {
                return isBlinkPhaseActive(true, floorTick - t);
            }
        }

        return false;
    }


    /**
     * Computes mount heart slot count capped at {@link #MAX_MOUNT_SLOTS}.
     */
    public static int computeMountSlots(int mountHealthContainer)
    {
        int clamped = MathUtils.clamp(mountHealthContainer, 0, MAX_MOUNT_CONTAINER_HP);

        return MathHelper.ceil(clamped / 2D);
    }


    /**
     * Resolves mount health, forcing {@code 0} when {@code mountHealthContainer <= 0}.
     */
    public static int resolveEffectiveMountHealth(int mountHealth, int mountHealthContainer)
    {
        if (mountHealthContainer <= 0)
        {
            return 0;
        }

        return MathUtils.clamp(mountHealth, 0, Math.min(MAX_MOUNT_CONTAINER_HP, mountHealthContainer));
    }


    /**
     * Returns whether food drumsticks should shake when {@code hunger <= 6}.
     */
    public static boolean shouldShakeFood(int hunger, int floorTick)
    {
        if (hunger > 6)
        {
            return false;
        }

        int period = Math.max(1, hunger * 3 + 1);

        return Math.floorMod(floorTick, period) == 0;
    }


    /**
     * Returns whether air bubbles should be drawn ({@code air < 300}).
     */
    public static boolean shouldRenderAir(int air)
    {
        return air < 300;
    }


    /**
     * Computes full air bubble count for {@code air} in {@code [0, 300]}.
     */
    public static int computeFullAirBubbles(int air)
    {
        int clamped = MathUtils.clamp(air, 0, 300);

        return MathHelper.ceil((clamped - 2) * 10D / 300D);
    }


    /**
     * Computes total air bubble slots (full + bursting) for {@code air} in {@code [0, 300]}.
     */
    public static int computeTotalAirBubbleSlots(int air)
    {
        int clamped = MathUtils.clamp(air, 0, 300);

        return MathHelper.ceil(clamped * 10D / 300D);
    }


    /**
     * Computes XP progress bar fill width in pixels across the {@code 182px} bar.
     */
    public static int computeExpFillWidth(double experience)
    {
        double clamped = MathUtils.clamp(experience, 0D, 1D);

        return Math.min(182, Math.max(0, (int) (clamped * 183D)));
    }


    /**
     * Returns whether the XP level number should be rendered ({@code level > 0}).
     */
    public static boolean shouldRenderExpLevel(int experienceLevel)
    {
        return experienceLevel > 0;
    }


    /**
     * Renders hearts, absorption, armor, mount hearts / hunger, air bubbles, and XP bar/level in HUD space.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, RecordedHudData hud, float exactTick)
    {
        this.render(drawContext, mc, hud, exactTick, null, 0F);
    }


    /**
     * Renders hearts, absorption, armor, mount hearts / hunger, air bubbles, and XP bar/level in HUD space,
     * filtered by optional {@link PovClip} per-bar overrides.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, RecordedHudData hud, float exactTick, PovClip povClip, float clipRelTick)
    {
        this.render(drawContext, mc, hud, exactTick, povClip, clipRelTick, null);
    }


    /**
     * Renders hearts, absorption, armor, mount hearts / hunger, air bubbles, and XP bar/level in HUD space,
     * reflecting optional {@link PovClip} bar overrides and live server {@link LiveActorState}.
     */
    public void render(DrawContext drawContext, MinecraftClient mc, RecordedHudData hud, float exactTick, PovClip povClip, float clipRelTick, LiveActorState liveActor)
    {
        if (drawContext == null || hud == null)
        {
            return;
        }

        int floorTick = Math.max(0, (int) Math.floor(exactTick));
        boolean showHearts = povClip == null || povClip.isHudHeartsActive(clipRelTick);
        boolean showArmor = povClip == null || povClip.isHudArmorActive(clipRelTick);
        boolean showFood = povClip == null || povClip.isHudFoodActive(clipRelTick);
        boolean showAir = povClip == null || povClip.isHudAirActive(clipRelTick);
        boolean showExp = povClip == null || povClip.isHudExperienceActive(clipRelTick);
        boolean forceHardcore = povClip != null && povClip.getEffectiveHudGameMode(clipRelTick) == PovClip.HUD_MODE_HARDCORE
            || ((povClip == null || povClip.getEffectiveHudGameMode(clipRelTick) == PovClip.HUD_MODE_AUTO)
                && PovHudRenderer.resolveAutoGameMode(hud, exactTick) == PovClip.HUD_MODE_HARDCORE);

        this.random.setSeed(floorTick * 312871L);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        Transform heartsLayout = hud.heartsLayout.isEmpty() ? Transform.DEFAULT : hud.heartsLayout.interpolate(exactTick);
        Transform foodLayout = hud.foodLayout.isEmpty() ? Transform.DEFAULT : hud.foodLayout.interpolate(exactTick);
        Transform expLayout = hud.expLayout.isEmpty() ? Transform.DEFAULT : hud.expLayout.interpolate(exactTick);

        MatrixStack matrices = drawContext.getMatrices();

        if (showHearts || showArmor)
        {
            HotbarLayoutTransform.pushSubLayout(matrices, heartsLayout, HotbarLayoutTransform.HEARTS_PIVOT_X, HotbarLayoutTransform.HEARTS_PIVOT_Y);
            this.renderHeartsAndArmor(drawContext, hud, exactTick, floorTick, showHearts, showArmor, forceHardcore, liveActor);
            matrices.pop();
        }

        if (showFood || showAir)
        {
            HotbarLayoutTransform.pushSubLayout(matrices, foodLayout, HotbarLayoutTransform.FOOD_PIVOT_X, HotbarLayoutTransform.FOOD_PIVOT_Y);
            this.renderFoodOrMountAndAir(drawContext, hud, exactTick, floorTick, showFood, showAir);
            matrices.pop();
        }

        if (showExp)
        {
            HotbarLayoutTransform.pushSubLayout(matrices, expLayout, HotbarLayoutTransform.EXP_PIVOT_X, HotbarLayoutTransform.EXP_PIVOT_Y);
            this.renderExperience(drawContext, mc, hud, exactTick);
            matrices.pop();
        }

        RenderSystem.disableBlend();
    }


    private void renderHeartsAndArmor(DrawContext drawContext, RecordedHudData hud, float exactTick, int floorTick, boolean showHearts, boolean showArmor, boolean forceHardcore, LiveActorState liveActor)
    {
        int healthContainer = MathUtils.clamp(hud.healthContainer.isEmpty() ? 20 : hud.healthContainer.interpolate(exactTick), 0, MAX_CONTAINER_HP);
        int currentHealth = MathUtils.clamp(hud.health.isEmpty() ? 20 : hud.health.interpolate(exactTick), 0, healthContainer);
        int previousHealth = resolvePreviousHealth(hud, exactTick, currentHealth, healthContainer);
        int absorption = MathUtils.clamp(hud.absorption.isEmpty() ? 0 : hud.absorption.interpolate(exactTick), 0, MAX_CONTAINER_HP);
        int absContainer = Math.max(absorption, MathUtils.clamp(hud.absorptionContainer.isEmpty() ? 0 : hud.absorptionContainer.interpolate(exactTick), 0, MAX_CONTAINER_HP));
        int heartTypeIndex = MathUtils.clamp(hud.heartType.isEmpty() ? 0 : hud.heartType.interpolate(exactTick), 0, 4);
        boolean hardcore = forceHardcore || (!hud.hardcore.isEmpty() && Boolean.TRUE.equals(hud.hardcore.interpolate(exactTick)));
        boolean regeneration = !hud.regeneration.isEmpty() && Boolean.TRUE.equals(hud.regeneration.interpolate(exactTick));
        int armor = MathUtils.clamp(hud.armor.isEmpty() ? 0 : hud.armor.interpolate(exactTick), 0, 20);
        boolean liveActive = liveActor != null && liveActor.hasActor;

        if (liveActive)
        {
            healthContainer = MathUtils.clamp(Math.round(liveActor.maxHealth), 1, MAX_CONTAINER_HP);
            currentHealth = liveActor.isDeadAt(exactTick) ? 0 : MathUtils.clamp(Math.round(liveActor.health), 0, healthContainer);
            previousHealth = Math.max(currentHealth, MathUtils.clamp(liveActor.previousHealth, 0, healthContainer));
            absorption = MathUtils.clamp(Math.round(liveActor.absorption), 0, MAX_CONTAINER_HP);
            absContainer = Math.max(absContainer, absorption);
            heartTypeIndex = 0;
        }

        boolean showBlinkingPhase = resolveHeartFlashPhase(hud.heartFlash, floorTick) || (liveActive && liveActor.isHeartFlashing(floorTick));
        boolean absorptionBlink = isAbsorptionBlinking(hud, floorTick, showBlinkingPhase);
        boolean paleDamage = shouldDrawPaleDamageFill(showBlinkingPhase, currentHealth, previousHealth);
        boolean jitter = isLowHealthJitter(currentHealth, absorption);
        int regenIndex = computeRegenIndex(regeneration, healthContainer, currentHealth, floorTick);

        int healthSlots = computeHealthSlots(healthContainer);
        int absSlots = computeHealthSlots(absContainer);
        int rows = Math.max(1, computeHealthRows(healthSlots, absSlots));
        int rowStep = computeRowStep(rows);
        HeartStyle style = HeartStyle.fromIndex(heartTypeIndex);

        if (showArmor && armor > 0)
        {
            int armorY = showHearts ? -17 - (rows - 1) * rowStep - 10 : -17;

            this.renderArmorRow(drawContext, armor, armorY);
        }

        if (!showHearts)
        {
            return;
        }

        int totalSlots = Math.min(MAX_HEART_ROWS * 10, healthSlots + absSlots);

        for (int slot = totalSlots - 1; slot >= 0; slot--)
        {
            int row = slot / 10;
            int col = slot % 10;
            int hx = col * 8;
            int hy = -17 - row * rowStep;

            if (jitter)
            {
                hy += this.random.nextInt(2);
            }

            if (slot < healthSlots && slot == regenIndex)
            {
                hy -= 2;
            }

            boolean isAbsorptionSlot = slot >= healthSlots;
            boolean containerBlink = isAbsorptionSlot ? absorptionBlink : showBlinkingPhase;

            drawContext.drawGuiTexture(HeartStyle.CONTAINER.getTexture(hardcore, false, containerBlink), hx, hy, 9, 9);

            if (isAbsorptionSlot)
            {
                int absHp = (slot - healthSlots) * 2;

                if (absHp < absorption)
                {
                    boolean half = absHp + 1 == absorption;

                    drawContext.drawGuiTexture(HeartStyle.ABSORBING.getTexture(hardcore, half, absorptionBlink), hx, hy, 9, 9);
                }

                continue;
            }

            int hp = slot * 2;

            if (paleDamage && hp < previousHealth)
            {
                boolean halfPale = hp + 1 == previousHealth;

                drawContext.drawGuiTexture(style.getTexture(hardcore, halfPale, true), hx, hy, 9, 9);
            }

            if (hp < currentHealth)
            {
                boolean half = hp + 1 == currentHealth;

                drawContext.drawGuiTexture(style.getTexture(hardcore, half, false), hx, hy, 9, 9);
            }
        }
    }


    private void renderArmorRow(DrawContext drawContext, int armor, int y)
    {
        for (int i = 0; i < 10; i++)
        {
            int x = i * 8;
            int threshold = i * 2 + 1;
            Identifier sprite = threshold < armor ? ARMOR_FULL_TEXTURE : (threshold == armor ? ARMOR_HALF_TEXTURE : ARMOR_EMPTY_TEXTURE);

            drawContext.drawGuiTexture(sprite, x, y, 9, 9);
        }
    }


    private void renderFoodOrMountAndAir(DrawContext drawContext, RecordedHudData hud, float exactTick, int floorTick, boolean showFood, boolean showAir)
    {
        int rightRows = 0;

        if (showFood)
        {
            int mountContainer = MathUtils.clamp(hud.mountHealthContainer.isEmpty() ? 0 : hud.mountHealthContainer.interpolate(exactTick), 0, MAX_MOUNT_CONTAINER_HP);
            int mountSlots = computeMountSlots(mountContainer);

            if (mountSlots > 0)
            {
                int mountHealth = resolveEffectiveMountHealth(hud.mountHealth.isEmpty() ? 0 : hud.mountHealth.interpolate(exactTick), mountContainer);

                this.renderMountHearts(drawContext, mountSlots, mountHealth);
                rightRows = MathHelper.ceil(mountSlots / 10D);
            }
            else
            {
                int hunger = MathUtils.clamp(hud.hunger.isEmpty() ? 20 : hud.hunger.interpolate(exactTick), 0, 20);
                boolean hungerEffect = !hud.hungerEffect.isEmpty() && Boolean.TRUE.equals(hud.hungerEffect.interpolate(exactTick));

                this.renderFoodRow(drawContext, hunger, hungerEffect, floorTick);
                rightRows = 1;
            }
        }

        int air = MathUtils.clamp(hud.air.isEmpty() ? 300 : hud.air.interpolate(exactTick), 0, 300);

        if (showAir && shouldRenderAir(air))
        {
            int airY = -17 - rightRows * 10;

            this.renderAirRow(drawContext, air, airY);
        }
    }


    private void renderMountHearts(DrawContext drawContext, int mountSlots, int mountHealth)
    {
        int remaining = mountSlots;
        int offset = 0;
        int rowY = -17;

        while (remaining > 0)
        {
            int rowCount = Math.min(remaining, 10);

            for (int i = 0; i < rowCount; i++)
            {
                int x = 182 - i * 8 - 9;
                int hp = (offset + i) * 2;

                drawContext.drawGuiTexture(VEHICLE_CONTAINER_TEXTURE, x, rowY, 9, 9);

                if (hp + 1 < mountHealth)
                {
                    drawContext.drawGuiTexture(VEHICLE_FULL_TEXTURE, x, rowY, 9, 9);
                }
                else if (hp + 1 == mountHealth)
                {
                    drawContext.drawGuiTexture(VEHICLE_HALF_TEXTURE, x, rowY, 9, 9);
                }
            }

            rowY -= 10;
            remaining -= rowCount;
            offset += 10;
        }
    }


    private void renderFoodRow(DrawContext drawContext, int hunger, boolean hungerEffect, int floorTick)
    {
        Identifier emptyTex = hungerEffect ? FOOD_EMPTY_HUNGER_TEXTURE : FOOD_EMPTY_TEXTURE;
        Identifier halfTex = hungerEffect ? FOOD_HALF_HUNGER_TEXTURE : FOOD_HALF_TEXTURE;
        Identifier fullTex = hungerEffect ? FOOD_FULL_HUNGER_TEXTURE : FOOD_FULL_TEXTURE;
        boolean shake = shouldShakeFood(hunger, floorTick);

        for (int i = 0; i < 10; i++)
        {
            int y = -17;

            if (shake)
            {
                y += this.random.nextInt(3) - 1;
            }

            int x = 182 - i * 8 - 9;
            int threshold = i * 2 + 1;

            drawContext.drawGuiTexture(emptyTex, x, y, 9, 9);

            if (threshold < hunger)
            {
                drawContext.drawGuiTexture(fullTex, x, y, 9, 9);
            }
            else if (threshold == hunger)
            {
                drawContext.drawGuiTexture(halfTex, x, y, 9, 9);
            }
        }
    }


    private void renderAirRow(DrawContext drawContext, int air, int y)
    {
        int full = computeFullAirBubbles(air);
        int total = computeTotalAirBubbleSlots(air);

        for (int i = 0; i < total; i++)
        {
            int x = 182 - i * 8 - 9;
            Identifier sprite = i < full ? AIR_TEXTURE : AIR_BURSTING_TEXTURE;

            drawContext.drawGuiTexture(sprite, x, y, 9, 9);
        }
    }


    private void renderExperience(DrawContext drawContext, MinecraftClient mc, RecordedHudData hud, float exactTick)
    {
        double experience = hud.experience.isEmpty() ? 0D : hud.experience.interpolate(exactTick);
        int level = MathUtils.clamp(hud.experienceLevel.isEmpty() ? 0 : hud.experienceLevel.interpolate(exactTick), 0, 9999);
        int fillWidth = computeExpFillWidth(experience);

        drawContext.drawGuiTexture(EXP_BACKGROUND_TEXTURE, 0, -7, 182, 5);

        if (fillWidth > 0)
        {
            drawContext.drawGuiTexture(EXP_PROGRESS_TEXTURE, 182, 5, 0, 0, 0, -7, fillWidth, 5);
        }

        if (shouldRenderExpLevel(level) && mc != null && mc.textRenderer != null)
        {
            TextRenderer textRenderer = mc.textRenderer;
            String text = String.valueOf(level);
            int x = (182 - textRenderer.getWidth(text)) / 2;
            int y = -13;

            drawContext.drawText(textRenderer, text, x + 1, y, 0, false);
            drawContext.drawText(textRenderer, text, x - 1, y, 0, false);
            drawContext.drawText(textRenderer, text, x, y + 1, 0, false);
            drawContext.drawText(textRenderer, text, x, y - 1, 0, false);
            drawContext.drawText(textRenderer, text, x, y, HUD_GREEN, false);
        }
    }


    /**
     * Sprite lookup matching Minecraft 1.21.1 {@code InGameHud.HeartType} variants.
     */
    public enum HeartStyle
    {
        CONTAINER("hud/heart/container", "hud/heart/container_blinking", "hud/heart/container", "hud/heart/container_blinking",
            "hud/heart/container_hardcore", "hud/heart/container_hardcore_blinking", "hud/heart/container_hardcore", "hud/heart/container_hardcore_blinking"),
        NORMAL("hud/heart/full", "hud/heart/full_blinking", "hud/heart/half", "hud/heart/half_blinking",
            "hud/heart/hardcore_full", "hud/heart/hardcore_full_blinking", "hud/heart/hardcore_half", "hud/heart/hardcore_half_blinking"),
        POISONED("hud/heart/poisoned_full", "hud/heart/poisoned_full_blinking", "hud/heart/poisoned_half", "hud/heart/poisoned_half_blinking",
            "hud/heart/poisoned_hardcore_full", "hud/heart/poisoned_hardcore_full_blinking", "hud/heart/poisoned_hardcore_half", "hud/heart/poisoned_hardcore_half_blinking"),
        WITHERED("hud/heart/withered_full", "hud/heart/withered_full_blinking", "hud/heart/withered_half", "hud/heart/withered_half_blinking",
            "hud/heart/withered_hardcore_full", "hud/heart/withered_hardcore_full_blinking", "hud/heart/withered_hardcore_half", "hud/heart/withered_hardcore_half_blinking"),
        ABSORBING("hud/heart/absorbing_full", "hud/heart/absorbing_full_blinking", "hud/heart/absorbing_half", "hud/heart/absorbing_half_blinking",
            "hud/heart/absorbing_hardcore_full", "hud/heart/absorbing_hardcore_full_blinking", "hud/heart/absorbing_hardcore_half", "hud/heart/absorbing_hardcore_half_blinking"),
        FROZEN("hud/heart/frozen_full", "hud/heart/frozen_full_blinking", "hud/heart/frozen_half", "hud/heart/frozen_half_blinking",
            "hud/heart/frozen_hardcore_full", "hud/heart/frozen_hardcore_full_blinking", "hud/heart/frozen_hardcore_half", "hud/heart/frozen_hardcore_half_blinking");

        private final Identifier full;
        private final Identifier fullBlinking;
        private final Identifier half;
        private final Identifier halfBlinking;
        private final Identifier hardcoreFull;
        private final Identifier hardcoreFullBlinking;
        private final Identifier hardcoreHalf;
        private final Identifier hardcoreHalfBlinking;


        public static HeartStyle fromIndex(int index)
        {
            return switch (index)
            {
                case 1 -> POISONED;
                case 2 -> WITHERED;
                case 3 -> ABSORBING;
                case 4 -> FROZEN;
                default -> NORMAL;
            };
        }


        private HeartStyle(String full, String fullBlinking, String half, String halfBlinking,
            String hardcoreFull, String hardcoreFullBlinking, String hardcoreHalf, String hardcoreHalfBlinking)
        {
            this.full = Identifier.ofVanilla(full);
            this.fullBlinking = Identifier.ofVanilla(fullBlinking);
            this.half = Identifier.ofVanilla(half);
            this.halfBlinking = Identifier.ofVanilla(halfBlinking);
            this.hardcoreFull = Identifier.ofVanilla(hardcoreFull);
            this.hardcoreFullBlinking = Identifier.ofVanilla(hardcoreFullBlinking);
            this.hardcoreHalf = Identifier.ofVanilla(hardcoreHalf);
            this.hardcoreHalfBlinking = Identifier.ofVanilla(hardcoreHalfBlinking);
        }


        public Identifier getTexture(boolean hardcore, boolean half, boolean blinking)
        {
            if (hardcore)
            {
                if (half)
                {
                    return blinking ? this.hardcoreHalfBlinking : this.hardcoreHalf;
                }

                return blinking ? this.hardcoreFullBlinking : this.hardcoreFull;
            }

            if (half)
            {
                return blinking ? this.halfBlinking : this.half;
            }

            return blinking ? this.fullBlinking : this.full;
        }
    }
}
