package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mixin.client.GameRendererInvoker;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Captures all 13 POV screen &amp; atmosphere effects: 8-corner eye suffocation probe,
 * underwater, pumpkin, 4-tick {@code sin(p * PI / 2)} spyglass ramp, frost, portal, fire,
 * world-border vignette, 40-tick totem pop, 200-tick night-vision flash, blindness, darkness
 * pulse, and nausea.
 */
public class ScreenEffectRecorder
{
    public static final int TOTEM_DURATION_TICKS = 40;
    public static final int SPYGLASS_RAMP_TICKS = 4;
    public static final int NIGHT_VISION_FLASH_TICKS = 200;
    private static final float FLOAT_EPSILON = 0.002F;

    private final Map<String, TrackedEffect> activeEffects = new LinkedHashMap<>();

    private int spyglassTicks;
    private int lastFloatingTimeLeft;
    private boolean portalDecayActive;


    /**
     * Computes 4-tick spyglass ramp intensity {@code sin(clamp(ticks / 4, 0, 1) * PI / 2)}.
     */
    public static float computeSpyglassIntensity(int ticks)
    {
        float p = MathUtils.clamp(ticks / (float) SPYGLASS_RAMP_TICKS, 0F, 1F);

        return MathHelper.sin(p * MathUtils.PI * 0.5F);
    }


    /**
     * Computes vanilla night-vision intensity with {@code <= 200t} blink flicker.
     */
    public static float computeNightVisionIntensity(int durationTicks)
    {
        if (durationTicks > NIGHT_VISION_FLASH_TICKS)
        {
            return 1F;
        }

        if (durationTicks <= 0)
        {
            return 0F;
        }

        return MathUtils.clamp(0.7F + MathHelper.sin((durationTicks - 1F) * MathUtils.PI * 0.2F) * 0.3F, 0F, 1F);
    }


    /**
     * Computes world-border warning vignette intensity in {@code [0, 1]}.
     */
    public static float computeBorderVignetteIntensity(double distanceInsideBorder, int warningBlocks)
    {
        if (warningBlocks <= 0 || distanceInsideBorder >= warningBlocks)
        {
            return 0F;
        }

        return MathUtils.clamp((float) (1D - Math.max(0D, distanceInsideBorder) / warningBlocks), 0F, 1F);
    }


    /**
     * Captures all active screen effects on {@code player} at {@code tick}.
     */
    public void capture(MinecraftClient mc, ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        if (mc == null || player == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeScreenEffects != null && !BBSSettings.povBakeScreenEffects.get())
        {
            this.finish(actions, tick);

            return;
        }

        this.captureSuffocation(player, actions, tick);
        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_UNDERWATER, player.isSubmergedIn(FluidTags.WATER) ? 1F : 0F, 1F);
        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_PUMPKIN, player.getEquippedStack(EquipmentSlot.HEAD).isOf(Blocks.CARVED_PUMPKIN.asItem()) ? 1F : 0F, 1F);

        if (player.isUsingSpyglass())
        {
            this.spyglassTicks = Math.min(SPYGLASS_RAMP_TICKS, this.spyglassTicks + 1);
        }
        else
        {
            this.spyglassTicks = 0;
        }

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_SPYGLASS, this.spyglassTicks > 0 ? computeSpyglassIntensity(this.spyglassTicks) : 0F, 1F);
        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_FROST, player.getFrozenTicks() > 0 ? MathUtils.clamp(player.getFreezingScale(), 0F, 1F) : 0F, 1F);
        float portalIntensity = this.resolvePortalIntensity(player);

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_PORTAL, portalIntensity, 1F);
        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_FIRE, player.isOnFire() && !player.isSpectator() ? 1F : 0F, 1F);

        World world = player.getWorld();
        float vignette = 0F;

        if (world != null)
        {
            WorldBorder border = world.getWorldBorder();
            double dist = border.getDistanceInsideBorder(player);

            vignette = computeBorderVignetteIntensity(dist, border.getWarningBlocks());
        }

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_VIGNETTE, vignette, 1F);
        this.captureStatusScreenEffects(player, actions, tick);
        this.detectTotemPop(mc, actions, tick);
    }


    /**
     * Emits a 40-tick totem pop {@link ScreenEffectPovActionClip} starting at {@code tick}.
     */
    public void triggerTotemPop(RecordedPovActions actions, int tick)
    {
        if (actions == null)
        {
            return;
        }

        ScreenEffectPovActionClip clip = new ScreenEffectPovActionClip();

        clip.tick.set(tick);
        clip.duration.set(TOTEM_DURATION_TICKS);
        clip.layer.set(RecordedPovActions.LAYER_SCREEN_EFFECT);
        clip.effectType.set(ScreenEffectPovActionClip.EFFECT_TOTEM);

        PovActionClip.constant(clip.intensity, 0F, 1F);
        PovActionClip.linear(clip.progress, 0F, 0F);
        PovActionClip.linear(clip.progress, (float) TOTEM_DURATION_TICKS, 1F);
        actions.addClip(clip);
    }


    /**
     * Closes all open non-totem screen effect clips cleanly at {@code endTick}.
     */
    public void finish(RecordedPovActions actions, int endTick)
    {
        Iterator<TrackedEffect> it = this.activeEffects.values().iterator();

        while (it.hasNext())
        {
            TrackedEffect tracked = it.next();
            int dur = Math.max(1, endTick - tracked.clip.tick.get());

            tracked.clip.duration.set(dur);
            tracked.clip.trimToRecording(tracked.clip.tick.get() + dur);
            it.remove();
        }

        this.portalDecayActive = false;
    }


    private float resolvePortalIntensity(ClientPlayerEntity player)
    {
        boolean inPortal = player.portalManager != null && player.portalManager.isInPortal();

        if (inPortal)
        {
            this.portalDecayActive = true;
        }

        if (!this.portalDecayActive || player.hasStatusEffect(StatusEffects.NAUSEA))
        {
            this.portalDecayActive = inPortal;

            return 0F;
        }

        float intensity = MathUtils.clamp(player.nauseaIntensity, 0F, 1F);

        if (intensity <= 0.001F)
        {
            this.portalDecayActive = false;

            return 0F;
        }

        return intensity;
    }


    private void captureSuffocation(ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        BlockState wall = probeEyeSuffocation(player);

        if (wall == null)
        {
            this.closeEffect(ScreenEffectPovActionClip.EFFECT_SUFFOCATION, tick);

            return;
        }

        TrackedEffect tracked = this.ensureEffect(actions, ScreenEffectPovActionClip.EFFECT_SUFFOCATION, tick, 1F, 1F);
        int rel = Math.max(0, tick - tracked.clip.tick.get());
        ItemStack blockStack = new ItemStack(wall.getBlock());

        if (tracked.lastBlock == null || !ItemStack.areEqual(blockStack, tracked.lastBlock))
        {
            PovActionClip.constant(tracked.clip.blockItem, (float) rel, blockStack.copy());
            tracked.lastBlock = blockStack.copy();
        }
    }


    private static BlockState probeEyeSuffocation(ClientPlayerEntity player)
    {
        World world = player.getWorld();

        if (world == null || player.noClip)
        {
            return null;
        }

        float width = player.getWidth() * 0.8F;
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int i = 0; i < 8; i++)
        {
            double x = player.getX() + (double) (((i >> 0) % 2 - 0.5F) * width);
            double y = player.getEyeY() + (double) (((i >> 1) % 2 - 0.5F) * 0.1F);
            double z = player.getZ() + (double) (((i >> 2) % 2 - 0.5F) * width);

            mutable.set(x, y, z);

            BlockState state = world.getBlockState(mutable);

            if (state.shouldBlockVision(world, mutable))
            {
                return state;
            }
        }

        return null;
    }


    private void captureStatusScreenEffects(ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        StatusEffectInstance nightVision = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        float nvIntensity = nightVision == null ? 0F : computeNightVisionIntensity(nightVision.getDuration());

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_NIGHT_VISION, nvIntensity, 1F);

        StatusEffectInstance blindness = player.getStatusEffect(StatusEffects.BLINDNESS);
        float blindIntensity = blindness == null ? 0F : MathUtils.clamp(blindness.getDuration() / 20F, 0F, 1F);

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_BLINDNESS, blindIntensity, 1F);

        StatusEffectInstance darkness = player.getStatusEffect(StatusEffects.DARKNESS);
        float darkIntensity = darkness == null ? 0F : MathUtils.clamp(darkness.getFadeFactor(player, 1F), 0F, 1F);

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_DARKNESS, darkIntensity, darkIntensity);

        StatusEffectInstance nausea = player.getStatusEffect(StatusEffects.NAUSEA);
        float nauseaIntensity = nausea == null ? 0F : MathUtils.clamp(nausea.getDuration() / 20F, 0.25F, 1F);

        this.updateSimple(actions, tick, ScreenEffectPovActionClip.EFFECT_NAUSEA, nauseaIntensity, 1F);
    }


    private void detectTotemPop(MinecraftClient mc, RecordedPovActions actions, int tick)
    {
        if (!(mc.gameRenderer instanceof GameRendererInvoker invoker))
        {
            return;
        }

        int timeLeft = invoker.bbs$getFloatingItemTimeLeft();
        ItemStack floating = invoker.bbs$getFloatingItem();

        if (timeLeft > this.lastFloatingTimeLeft && timeLeft > 0 && floating != null && floating.isOf(Items.TOTEM_OF_UNDYING))
        {
            this.triggerTotemPop(actions, tick);
        }

        this.lastFloatingTimeLeft = timeLeft;
    }


    private void updateSimple(RecordedPovActions actions, int tick, String effectType, float intensity, float pulse)
    {
        if (intensity <= 0.001F)
        {
            this.closeEffect(effectType, tick);

            return;
        }

        TrackedEffect tracked = this.ensureEffect(actions, effectType, tick, intensity, pulse);
        int rel = Math.max(0, tick - tracked.clip.tick.get());

        tracked.clip.duration.set(Math.max(tracked.clip.duration.get(), rel + 1));

        if (Math.abs(intensity - tracked.lastIntensity) > FLOAT_EPSILON)
        {
            PovActionClip.linear(tracked.clip.intensity, (float) rel, intensity);
            tracked.lastIntensity = intensity;
        }

        if (Math.abs(pulse - tracked.lastPulse) > FLOAT_EPSILON)
        {
            PovActionClip.linear(tracked.clip.pulse, (float) rel, pulse);
            tracked.lastPulse = pulse;
        }
    }


    private TrackedEffect ensureEffect(RecordedPovActions actions, String effectType, int tick, float intensity, float pulse)
    {
        TrackedEffect existing = this.activeEffects.get(effectType);

        if (existing != null)
        {
            int rel = Math.max(0, tick - existing.clip.tick.get());

            existing.clip.duration.set(Math.max(existing.clip.duration.get(), rel + 1));

            return existing;
        }

        ScreenEffectPovActionClip clip = new ScreenEffectPovActionClip();

        clip.tick.set(tick);
        clip.duration.set(1);
        clip.layer.set(RecordedPovActions.LAYER_SCREEN_EFFECT);
        clip.effectType.set(effectType);
        PovActionClip.linear(clip.intensity, 0F, intensity);
        PovActionClip.linear(clip.pulse, 0F, pulse);
        actions.addClip(clip);

        TrackedEffect tracked = new TrackedEffect(clip, intensity, pulse);

        this.activeEffects.put(effectType, tracked);

        return tracked;
    }


    private void closeEffect(String effectType, int tick)
    {
        TrackedEffect tracked = this.activeEffects.remove(effectType);

        if (tracked == null)
        {
            return;
        }

        int dur = Math.max(1, tick - tracked.clip.tick.get());

        tracked.clip.duration.set(dur);
        tracked.clip.trimToRecording(tracked.clip.tick.get() + dur);
    }


    private static final class TrackedEffect
    {
        public final ScreenEffectPovActionClip clip;
        public float lastIntensity;
        public float lastPulse;
        public ItemStack lastBlock;


        public TrackedEffect(ScreenEffectPovActionClip clip, float lastIntensity, float lastPulse)
        {
            this.clip = clip;
            this.lastIntensity = lastIntensity;
            this.lastPulse = lastPulse;
        }
    }
}
