package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.pov.actions.ParticleEffectPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.overlay.ParticleActionRenderer;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Set;

/**
 * Captures whitelisted 22-type burst particles (with {@link #BURST_GRACE} {@code = 2} ticks),
 * sprint block particles, and potion swirl particles in strict {@code burst -> sprint -> potion}
 * priority order into {@link ParticleEffectPovActionClip} tracks on layer {@code 6}.
 */
public class ParticleRecorder
{
    public static final int BURST_GRACE = 2;

    public static final Set<String> BURST_PARTICLE_TYPES = Set.of(
        "minecraft:crit",
        "minecraft:enchanted_hit",
        "minecraft:heart",
        "minecraft:angry_villager",
        "minecraft:happy_villager",
        "minecraft:damage_indicator",
        "minecraft:sweep_attack",
        "minecraft:explosion",
        "minecraft:explosion_emitter",
        "minecraft:firework",
        "minecraft:totem_of_undying",
        "minecraft:flame",
        "minecraft:soul_fire_flame",
        "minecraft:smoke",
        "minecraft:large_smoke",
        "minecraft:cloud",
        "minecraft:poof",
        "minecraft:splash",
        "minecraft:bubble",
        "minecraft:item",
        "minecraft:block",
        "minecraft:witch"
    );

    private static volatile ParticleRecorder activeInstance;

    private String pendingBurstId;
    private float pendingBurstOx;
    private float pendingBurstOy;
    private float pendingBurstOz;
    private float pendingBurstVx;
    private float pendingBurstVy;
    private float pendingBurstVz;
    private int pendingBurstCount;
    private ItemStack pendingBurstItem;
    private boolean hasPendingBurst;

    private String activeBurstId;
    private int burstGraceRemaining;

    private ParticleEffectPovActionClip activeClip;
    private String activeMode = "";
    private String activeTypeId = "";


    /**
     * Binds or clears the active {@link ParticleRecorder} for {@code ParticleManagerMixin}.
     */
    public static void setActiveInstance(ParticleRecorder recorder)
    {
        activeInstance = recorder;
    }


    /**
     * Invoked from {@code ParticleManagerMixin} when a live world particle spawns.
     */
    public static void onParticleSpawned(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz)
    {
        ParticleRecorder recorder = activeInstance;

        if (recorder == null || effect == null)
        {
            return;
        }

        if (BBSSettings.povBakeParticles != null && !BBSSettings.povBakeParticles.get())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc == null ? null : mc.player;

        if (player == null)
        {
            return;
        }

        if (!ParticleActionRenderer.isWithinSuppressionRadius(x, y, z, player.getX(), player.getEyeY(), player.getZ()))
        {
            return;
        }

        Identifier id = Registries.PARTICLE_TYPE.getId(effect.getType());

        if (id == null)
        {
            return;
        }

        String typeId = id.toString();

        if (!BURST_PARTICLE_TYPES.contains(typeId))
        {
            return;
        }

        ItemStack stack = ItemStack.EMPTY;

        if (effect instanceof ItemStackParticleEffect itemEffect)
        {
            stack = itemEffect.getItemStack();
        }
        else if (effect instanceof BlockStateParticleEffect blockEffect)
        {
            stack = new ItemStack(blockEffect.getBlockState().getBlock());
        }

        recorder.onBurstParticle(
            typeId,
            0,
            (float) (x - player.getX()),
            (float) (y - (player.getY() + 1.5D)),
            (float) (z - player.getZ()),
            (float) vx,
            (float) vy,
            (float) vz,
            1,
            stack
        );
    }


    /**
     * Records a burst particle observation (safe for headless testing).
     */
    public void onBurstParticle(String particleId, int tick, float ox, float oy, float oz, float vx, float vy, float vz, int count)
    {
        this.onBurstParticle(particleId, tick, ox, oy, oz, vx, vy, vz, count, null);
    }


    private void onBurstParticle(String particleId, int tick, float ox, float oy, float oz, float vx, float vy, float vz, int count, ItemStack stack)
    {
        if (particleId == null || !BURST_PARTICLE_TYPES.contains(particleId))
        {
            return;
        }

        this.pendingBurstId = particleId;
        this.pendingBurstOx = ox;
        this.pendingBurstOy = oy;
        this.pendingBurstOz = oz;
        this.pendingBurstVx = vx;
        this.pendingBurstVy = vy;
        this.pendingBurstVz = vz;
        this.pendingBurstCount = Math.max(1, count);
        this.pendingBurstItem = stack;
        this.hasPendingBurst = true;
    }


    /**
     * Captures resolved particle emissions for {@code player} at {@code tick}.
     */
    public void capture(ClientPlayerEntity player, RecordedPovActions actions, int tick)
    {
        if (player == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeParticles != null && !BBSSettings.povBakeParticles.get())
        {
            this.hasPendingBurst = false;
            this.finish(actions, tick);

            return;
        }

        String sprintBlock = null;

        if (player.isSprinting() && !player.isSubmergedInWater() && player.isOnGround() && player.getWorld() != null)
        {
            BlockPos below = player.getSteppingPos();
            BlockState state = player.getWorld().getBlockState(below);

            if (!state.isAir())
            {
                sprintBlock = Registries.BLOCK.getId(state.getBlock()).toString();
            }
        }

        String potionKey = null;

        for (StatusEffectInstance inst : player.getStatusEffects())
        {
            if (inst != null && inst.shouldShowParticles())
            {
                potionKey = inst.getEffectType().getIdAsString();

                break;
            }
        }

        this.tickResolved(actions, tick, sprintBlock, potionKey);
    }


    /**
     * Applies strict {@code burst (with BURST_GRACE) -> sprint -> potion} priority at {@code tick}.
     */
    public void tickResolved(RecordedPovActions actions, int tick, String sprintBlockId, String potionKey)
    {
        if (actions == null)
        {
            return;
        }

        if (this.hasPendingBurst)
        {
            this.activeBurstId = this.pendingBurstId;
            this.burstGraceRemaining = BURST_GRACE;
            this.hasPendingBurst = false;
            this.emitOrExtendBurst(actions, tick);

            return;
        }

        if (this.burstGraceRemaining > 0 && this.activeBurstId != null)
        {
            this.burstGraceRemaining -= 1;
            this.extendActiveClip(tick);

            return;
        }

        this.activeBurstId = null;

        if (sprintBlockId != null && !sprintBlockId.isEmpty())
        {
            this.emitOrExtendMode(actions, tick, "sprint", "minecraft:block", 2);

            return;
        }

        if (potionKey != null && !potionKey.isEmpty())
        {
            this.emitOrExtendMode(actions, tick, "potion", "minecraft:entity_effect", 1);

            return;
        }

        this.closeActiveClip(tick);
    }


    /**
     * Finalizes any open particle clip cleanly at {@code endTick}.
     */
    public void finish(RecordedPovActions actions, int endTick)
    {
        this.closeActiveClip(endTick);
    }


    private void emitOrExtendBurst(RecordedPovActions actions, int tick)
    {
        if (this.activeClip != null && "burst".equals(this.activeMode) && this.activeBurstId.equals(this.activeTypeId))
        {
            this.extendActiveClip(tick);

            return;
        }

        this.closeActiveClip(tick);

        ParticleEffectPovActionClip clip = new ParticleEffectPovActionClip();

        clip.tick.set(tick);
        clip.duration.set(1);
        clip.layer.set(RecordedPovActions.LAYER_PARTICLE_EFFECT);
        clip.particleType.set(this.activeBurstId);
        PovActionClip.constant(clip.active, 0F, true);
        PovActionClip.constant(clip.count, 0F, this.pendingBurstCount);
        PovActionClip.constant(clip.frequency, 0F, 1);
        PovActionClip.constant(clip.offsetX, 0F, this.pendingBurstOx);
        PovActionClip.constant(clip.offsetY, 0F, this.pendingBurstOy);
        PovActionClip.constant(clip.offsetZ, 0F, this.pendingBurstOz);
        PovActionClip.constant(clip.velocityX, 0F, this.pendingBurstVx);
        PovActionClip.constant(clip.velocityY, 0F, this.pendingBurstVy);
        PovActionClip.constant(clip.velocityZ, 0F, this.pendingBurstVz);

        if (this.pendingBurstItem != null && !this.pendingBurstItem.isEmpty())
        {
            PovActionClip.constant(clip.itemStack, 0F, this.pendingBurstItem.copy());
        }

        actions.addClip(clip);
        this.activeClip = clip;
        this.activeMode = "burst";
        this.activeTypeId = this.activeBurstId;
    }


    private void emitOrExtendMode(RecordedPovActions actions, int tick, String mode, String particleType, int count)
    {
        if (this.activeClip != null && mode.equals(this.activeMode) && particleType.equals(this.activeTypeId))
        {
            this.extendActiveClip(tick);

            return;
        }

        this.closeActiveClip(tick);

        ParticleEffectPovActionClip clip = new ParticleEffectPovActionClip();

        clip.tick.set(tick);
        clip.duration.set(1);
        clip.layer.set(RecordedPovActions.LAYER_PARTICLE_EFFECT);
        clip.particleType.set(particleType);
        PovActionClip.constant(clip.active, 0F, true);
        PovActionClip.constant(clip.count, 0F, count);
        PovActionClip.constant(clip.frequency, 0F, 1);
        PovActionClip.constant(clip.offsetY, 0F, "sprint".equals(mode) ? -1.4F : 0F);

        actions.addClip(clip);
        this.activeClip = clip;
        this.activeMode = mode;
        this.activeTypeId = particleType;
    }


    private void extendActiveClip(int tick)
    {
        if (this.activeClip != null)
        {
            int rel = Math.max(0, tick - this.activeClip.tick.get());

            this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));
        }
    }


    private void closeActiveClip(int tick)
    {
        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);
        this.activeClip = null;
        this.activeMode = "";
        this.activeTypeId = "";
    }
}
