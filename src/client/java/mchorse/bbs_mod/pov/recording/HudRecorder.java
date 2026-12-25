package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHandData;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameMode;

import java.util.List;

/**
 * Captures deduplicated POV HUD vitals, attack cooldown, and main inventory slots
 * ({@code inv_0..26} + {@code hotbar_inventory_slots} anchor), and inserts pre- and
 * post-{@code compressItemChannels()} boundary hold keyframes.
 */
public class HudRecorder
{
    private static final double EXP_EPSILON = 0.0001D;
    private static final float COOLDOWN_EPSILON = 0.001F;
    private static final int MAIN_INVENTORY_OFFSET = 9;

    private boolean initialized;
    private int startTick = -1;

    private int lastHealth;
    private int recordedRenderHealth;
    private int healthFlashEndTick = Integer.MIN_VALUE;
    private int lastPreviousHealth;
    private int lastHealthContainer;
    private int lastAbsorption;
    private int lastAbsorptionContainer;
    private int lastHeartType;
    private boolean lastHardcore;
    private boolean lastRegeneration;
    private int lastArmor;
    private int lastHunger;
    private boolean lastHungerEffect;
    private int lastMountHealth;
    private int lastMountHealthContainer;
    private int lastAir;
    private double lastExperience;
    private int lastExperienceLevel;
    private boolean lastHeartFlash;
    private float lastAttackCooldown = 1F;
    private boolean hasAttackCooldown;
    private boolean lastStatusBarsVisible = true;
    private int lastGameMode = PovClip.HUD_MODE_SURVIVAL;
    private final ItemStack[] lastInventory = new ItemStack[RecordedHudData.INVENTORY_SIZE];


    /**
     * Inserts pre-compression end-hold keyframes at {@code endTick} for all non-empty recorded
     * HUD and Hand playback channels while strictly excluding {@code layout}, {@code visible},
     * cursor, and all authored channels.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecordingEndKeyframes(CharacterKeyframes keyframes, int startTick, int endTick)
    {
        if (keyframes == null)
        {
            return;
        }

        RecordedHudData hud = keyframes.hud;

        insertEndHoldIfPresent(hud.health, endTick, true);
        insertEndHoldIfPresent(hud.previousHealth, endTick, true);
        insertEndHoldIfPresent(hud.healthContainer, endTick, true);
        insertEndHoldIfPresent(hud.absorption, endTick, true);
        insertEndHoldIfPresent(hud.absorptionContainer, endTick, true);
        insertEndHoldIfPresent(hud.heartType, endTick, true);
        insertEndHoldIfPresent(hud.hardcore, endTick, true);
        insertEndHoldIfPresent(hud.regeneration, endTick, true);
        insertEndHoldIfPresent(hud.armor, endTick, true);
        insertEndHoldIfPresent(hud.hunger, endTick, true);
        insertEndHoldIfPresent(hud.hungerEffect, endTick, true);
        insertEndHoldIfPresent(hud.mountHealth, endTick, true);
        insertEndHoldIfPresent(hud.mountHealthContainer, endTick, true);
        insertEndHoldIfPresent(hud.air, endTick, true);
        insertEndHoldIfPresent(hud.experience, endTick, false);
        insertEndHoldIfPresent(hud.experienceLevel, endTick, true);
        insertEndHoldIfPresent(hud.heartFlash, endTick, true);

        if (!hud.attackCooldown.isEmpty())
        {
            PovActionClip.linear(hud.attackCooldown, (float) endTick, 1F);
        }

        insertEndHoldIfPresent(hud.inventorySlots, endTick, true);

        for (KeyframeChannel<ItemStack> slot : hud.inventory)
        {
            insertEndHoldIfPresent(slot, endTick, true);
        }

        HandRecorder.addRecordingEndKeyframes(keyframes, endTick);

        /* Authored channels (layout, visible, hand appearance/pose) are never touched */
        for (KeyframeChannel<?> channel : keyframes.getChannels())
        {
            String id = channel.getId();

            if (RecordedHandData.isAuthoredChannel(id) || "hotbar_cursor_layout".equals(id) || "hotbar_cursor_visible".equals(id) || "hotbar_cursor_item".equals(id))
            {
                continue;
            }

            if (id.startsWith("hotbar_") && !id.equals("hotbar_attack_cooldown"))
            {
                insertEndHoldIfPresent(channel, endTick, true);
            }
        }
    }


    /**
     * Re-inserts start and end boundary keyframes AFTER {@link CharacterKeyframes#compressItemChannels()}
     * on {@code hotbar[0..8]}, {@code inv_0..26}, {@code hotbar_inventory_slots}, {@code offHand},
     * and {@code selectedSlot} so repeat compression never drops start/end hold states.
     */
    public static void addNativeItemBoundaryKeyframes(CharacterKeyframes keyframes, int startTick, int endTick)
    {
        if (keyframes == null)
        {
            return;
        }

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            ensureItemBoundaryPair(keyframes.hotbar.get(i), startTick, endTick);
        }

        for (int i = 0; i < RecordedHudData.INVENTORY_SIZE; i++)
        {
            KeyframeChannel<ItemStack> inv = keyframes.hud.inventory.get(i);

            inv.dropRepeats();
            ensureItemBoundaryPair(inv, startTick, endTick);
        }

        ensureItemBoundaryPair(keyframes.offHand, startTick, endTick);

        if (!keyframes.selectedSlot.isEmpty())
        {
            int startSlot = keyframes.selectedSlot.interpolate((float) startTick);
            int endSlot = keyframes.selectedSlot.interpolate((float) endTick);

            PovActionClip.constant(keyframes.selectedSlot, (float) startTick, startSlot);
            PovActionClip.constant(keyframes.selectedSlot, (float) endTick, endSlot);
        }

        PovActionClip.constant(keyframes.hud.inventorySlots, (float) startTick, true);
        PovActionClip.constant(keyframes.hud.inventorySlots, (float) endTick, true);
    }


    private static void ensureItemBoundaryPair(KeyframeChannel<ItemStack> channel, int startTick, int endTick)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        ItemStack startStack = channel.interpolate((float) startTick, ItemStack.EMPTY);
        ItemStack endStack = channel.interpolate((float) endTick, ItemStack.EMPTY);

        PovActionClip.constant(channel, (float) startTick, startStack == null ? ItemStack.EMPTY : startStack.copy());

        if (endTick > startTick)
        {
            PovActionClip.constant(channel, (float) endTick, endStack == null ? ItemStack.EMPTY : endStack.copy());
        }
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void insertEndHoldIfPresent(KeyframeChannel channel, int endTick, boolean constantInterp)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        List<Keyframe> list = channel.getKeyframes();
        Keyframe last = list.get(list.size() - 1);

        if (last.getTick() >= endTick - 0.0001F)
        {
            return;
        }

        Object copied = channel.getFactory().copy(last.getValue());

        if (constantInterp)
        {
            PovActionClip.constant(channel, (float) endTick, copied);
        }
        else
        {
            PovActionClip.linear(channel, (float) endTick, copied);
        }
    }


    /**
     * Maps live player {@link GameMode} and hardcore state into a {@link PovClip} HUD mode constant.
     */
    public static int resolveRecordedHudMode(GameMode gameMode, boolean hardcore)
    {
        if (gameMode == GameMode.CREATIVE)
        {
            return PovClip.HUD_MODE_CREATIVE;
        }

        if (gameMode == GameMode.SPECTATOR)
        {
            return PovClip.HUD_MODE_SPECTATOR;
        }

        return hardcore ? PovClip.HUD_MODE_HARDCORE : PovClip.HUD_MODE_SURVIVAL;
    }


    public HudRecorder()
    {}


    /**
     * Captures live player vitals, attack cooldown, game mode, and main inventory slots at {@code tick}.
     */
    public void capture(ClientPlayerEntity player, CharacterKeyframes keyframes, int tick)
    {
        this.capture(MinecraftClient.getInstance(), player, keyframes, tick);
    }


    /**
     * Captures live player vitals, attack cooldown, game mode, and main inventory slots at {@code tick}.
     */
    public void capture(MinecraftClient mc, ClientPlayerEntity player, CharacterKeyframes keyframes, int tick)
    {
        if (player == null || keyframes == null)
        {
            return;
        }

        int healthContainer = MathUtils.clamp(Math.round(player.getMaxHealth()), 0, 1200);
        int currentHealth = MathUtils.clamp(MathHelper.ceil(player.getHealth()), 0, healthContainer);
        int absorption = MathUtils.clamp(Math.round(player.getAbsorptionAmount()), 0, 1200);
        int absorptionContainer = MathUtils.clamp(Math.max(absorption, Math.round(player.getMaxAbsorption())), 0, 1200);
        int heartType = resolveHeartType(player);
        boolean hardcore = player.getWorld() != null && player.getWorld().getLevelProperties().isHardcore();
        boolean regeneration = player.hasStatusEffect(StatusEffects.REGENERATION);
        int armor = MathUtils.clamp(player.getArmor(), 0, 20);
        int hunger = MathUtils.clamp(player.getHungerManager().getFoodLevel(), 0, 20);
        boolean hungerEffect = player.hasStatusEffect(StatusEffects.HUNGER);
        int mountHealthContainer = 0;
        int mountHealth = 0;

        if (player.getVehicle() instanceof LivingEntity mount)
        {
            mountHealthContainer = MathUtils.clamp(Math.round(mount.getMaxHealth()), 0, 60);
            mountHealth = MathUtils.clamp(MathHelper.ceil(mount.getHealth()), 0, mountHealthContainer);
        }

        int air = MathUtils.clamp(player.getAir(), 0, 300);
        double experience = MathUtils.clamp((double) player.experienceProgress, 0D, 1D);
        int experienceLevel = MathUtils.clamp(player.experienceLevel, 0, 9999);
        float attackCooldown = MathUtils.clamp(player.getAttackCooldownProgress(0.5F), 0F, 1F);
        GameMode gm = mc != null && mc.interactionManager != null ? mc.interactionManager.getCurrentGameMode() : GameMode.SURVIVAL;
        int hudMode = resolveRecordedHudMode(gm, hardcore);
        boolean statusBarsVisible = mc != null && mc.interactionManager != null
            ? mc.interactionManager.hasStatusBars()
            : (hudMode == PovClip.HUD_MODE_SURVIVAL || hudMode == PovClip.HUD_MODE_HARDCORE);

        this.recordVitalsAndExp(
            keyframes.hud,
            tick,
            currentHealth,
            healthContainer,
            absorption,
            absorptionContainer,
            heartType,
            hardcore,
            regeneration,
            armor,
            hunger,
            hungerEffect,
            mountHealth,
            mountHealthContainer,
            air,
            experience,
            experienceLevel,
            attackCooldown,
            statusBarsVisible,
            hudMode
        );

        this.captureInventory(player, keyframes.hud, tick);
    }


    /**
     * Records vitals and experience values with deduplication and vanilla damage/heal flash tracking.
     */
    public void recordVitalsAndExp(
        RecordedHudData hud,
        int tick,
        int currentHealth,
        int healthContainer,
        int absorption,
        int absorptionContainer,
        int heartType,
        boolean hardcore,
        boolean regeneration,
        int armor,
        int hunger,
        boolean hungerEffect,
        int mountHealth,
        int mountHealthContainer,
        int air,
        double experience,
        int experienceLevel,
        float attackCooldown
    )
    {
        this.recordVitalsAndExp(
            hud,
            tick,
            currentHealth,
            healthContainer,
            absorption,
            absorptionContainer,
            heartType,
            hardcore,
            regeneration,
            armor,
            hunger,
            hungerEffect,
            mountHealth,
            mountHealthContainer,
            air,
            experience,
            experienceLevel,
            attackCooldown,
            true,
            hardcore ? PovClip.HUD_MODE_HARDCORE : PovClip.HUD_MODE_SURVIVAL
        );
    }


    /**
     * Records vitals, experience, status-bar visibility, and recorded game mode with deduplication.
     */
    public void recordVitalsAndExp(
        RecordedHudData hud,
        int tick,
        int currentHealth,
        int healthContainer,
        int absorption,
        int absorptionContainer,
        int heartType,
        boolean hardcore,
        boolean regeneration,
        int armor,
        int hunger,
        boolean hungerEffect,
        int mountHealth,
        int mountHealthContainer,
        int air,
        double experience,
        int experienceLevel,
        float attackCooldown,
        boolean statusBarsVisible,
        int gameMode
    )
    {
        if (hud == null)
        {
            return;
        }

        boolean first = !this.initialized;

        if (first)
        {
            this.initialized = true;
            this.startTick = tick;
            this.recordedRenderHealth = currentHealth;
            this.healthFlashEndTick = Integer.MIN_VALUE;

            PovActionClip.constant(hud.inventorySlots, (float) tick, true);
        }
        else
        {
            if (currentHealth < this.lastHealth)
            {
                if (tick >= this.healthFlashEndTick)
                {
                    this.recordedRenderHealth = this.lastHealth;
                }

                this.healthFlashEndTick = tick + 20;
            }
            else if (currentHealth > this.lastHealth)
            {
                if (tick >= this.healthFlashEndTick)
                {
                    this.recordedRenderHealth = this.lastHealth;
                }

                this.healthFlashEndTick = tick + 10;
            }
            else if (tick >= this.healthFlashEndTick)
            {
                this.recordedRenderHealth = currentHealth;
            }
        }

        int prevHealth = MathUtils.clamp(this.recordedRenderHealth, 0, Math.max(0, healthContainer));
        boolean heartFlash = tick < this.healthFlashEndTick;

        this.recordInt(hud.health, tick, currentHealth, first, this.lastHealth);
        this.lastHealth = currentHealth;

        this.recordInt(hud.previousHealth, tick, prevHealth, first, this.lastPreviousHealth);
        this.lastPreviousHealth = prevHealth;

        this.recordInt(hud.healthContainer, tick, healthContainer, first, this.lastHealthContainer);
        this.lastHealthContainer = healthContainer;

        this.recordInt(hud.absorption, tick, absorption, first, this.lastAbsorption);
        this.lastAbsorption = absorption;

        this.recordInt(hud.absorptionContainer, tick, absorptionContainer, first, this.lastAbsorptionContainer);
        this.lastAbsorptionContainer = absorptionContainer;

        this.recordInt(hud.heartType, tick, heartType, first, this.lastHeartType);
        this.lastHeartType = heartType;

        this.recordBool(hud.hardcore, tick, hardcore, first, this.lastHardcore);
        this.lastHardcore = hardcore;

        this.recordBool(hud.regeneration, tick, regeneration, first, this.lastRegeneration);
        this.lastRegeneration = regeneration;

        this.recordInt(hud.armor, tick, armor, first, this.lastArmor);
        this.lastArmor = armor;

        this.recordInt(hud.hunger, tick, hunger, first, this.lastHunger);
        this.lastHunger = hunger;

        this.recordBool(hud.hungerEffect, tick, hungerEffect, first, this.lastHungerEffect);
        this.lastHungerEffect = hungerEffect;

        this.recordInt(hud.mountHealth, tick, mountHealth, first, this.lastMountHealth);
        this.lastMountHealth = mountHealth;

        this.recordInt(hud.mountHealthContainer, tick, mountHealthContainer, first, this.lastMountHealthContainer);
        this.lastMountHealthContainer = mountHealthContainer;

        this.recordInt(hud.air, tick, air, first, this.lastAir);
        this.lastAir = air;

        if (first || Math.abs(experience - this.lastExperience) > EXP_EPSILON)
        {
            PovActionClip.linear(hud.experience, (float) tick, experience);
            this.lastExperience = experience;
        }

        this.recordInt(hud.experienceLevel, tick, experienceLevel, first, this.lastExperienceLevel);
        this.lastExperienceLevel = experienceLevel;

        this.recordBool(hud.heartFlash, tick, heartFlash, first, this.lastHeartFlash);
        this.lastHeartFlash = heartFlash;

        this.recordBool(hud.statusBarsVisible, tick, statusBarsVisible, first, this.lastStatusBarsVisible);
        this.lastStatusBarsVisible = statusBarsVisible;

        this.recordInt(hud.gameMode, tick, gameMode, first, this.lastGameMode);
        this.lastGameMode = gameMode;

        this.recordAttackCooldown(hud, tick, attackCooldown);
    }


    /**
     * Ensures start recording bounds exist on HUD channels at {@code startTick}.
     */
    public void ensureStartRecordingBounds(CharacterKeyframes keyframes, int startTick)
    {
        if (keyframes == null)
        {
            return;
        }

        if (this.startTick < 0)
        {
            this.startTick = startTick;
        }

        PovActionClip.constant(keyframes.hud.inventorySlots, (float) startTick, true);
    }


    /**
     * Ensures end recording bounds exist on recorded HUD channels at {@code endTick}.
     */
    public void ensureEndRecordingBounds(CharacterKeyframes keyframes, int endTick)
    {
        addRecordingEndKeyframes(keyframes, Math.max(0, this.startTick), endTick);
    }


    private void recordAttackCooldown(RecordedHudData hud, int tick, float cooldown)
    {
        if (!this.hasAttackCooldown)
        {
            this.hasAttackCooldown = true;
            this.lastAttackCooldown = cooldown;
            PovActionClip.linear(hud.attackCooldown, (float) tick, cooldown);

            return;
        }

        if (Math.abs(cooldown - this.lastAttackCooldown) <= COOLDOWN_EPSILON)
        {
            return;
        }

        if (this.lastAttackCooldown >= 1F - COOLDOWN_EPSILON && cooldown < 1F - COOLDOWN_EPSILON && tick > this.startTick)
        {
            PovActionClip.linear(hud.attackCooldown, (float) (tick - 1), 1F);
        }

        PovActionClip.linear(hud.attackCooldown, (float) tick, cooldown);
        this.lastAttackCooldown = cooldown;
    }


    private void captureInventory(ClientPlayerEntity player, RecordedHudData hud, int tick)
    {
        for (int i = 0; i < RecordedHudData.INVENTORY_SIZE; i++)
        {
            ItemStack current = player.getInventory().getStack(MAIN_INVENTORY_OFFSET + i);
            ItemStack safeCurrent = current == null ? ItemStack.EMPTY : current;

            if (tick == this.startTick || this.lastInventory[i] == null || !ItemStack.areEqual(safeCurrent, this.lastInventory[i]))
            {
                ItemStack copy = safeCurrent.isEmpty() ? ItemStack.EMPTY : safeCurrent.copy();

                PovActionClip.constant(hud.inventory.get(i), (float) tick, copy);
                this.lastInventory[i] = copy.copy();
            }
        }
    }


    private void recordInt(KeyframeChannel<Integer> channel, int tick, int value, boolean force, int previous)
    {
        if (force || value != previous)
        {
            PovActionClip.constant(channel, (float) tick, value);
        }
    }


    private void recordBool(KeyframeChannel<Boolean> channel, int tick, boolean value, boolean force, boolean previous)
    {
        if (force || value != previous)
        {
            PovActionClip.constant(channel, (float) tick, value);
        }
    }


    private static int resolveHeartType(ClientPlayerEntity player)
    {
        if (player.hasStatusEffect(StatusEffects.POISON))
        {
            return 1;
        }

        if (player.hasStatusEffect(StatusEffects.WITHER))
        {
            return 2;
        }

        if (player.isFrozen())
        {
            return 4;
        }

        return 0;
    }
}
