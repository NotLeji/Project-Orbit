package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.EntityInvoker;
import mchorse.bbs_mod.mixin.LivingEntityRollAccessor;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.pov.camera.PovPlayerProtection;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class ActionPlayer
{
    public static final float MAX_ACTOR_HEALTH = 1024F;

    public Project film;
    public int tick;
    public boolean playing = true;
    public int countdown;
    public int exception;
    public PlayerType type;

    public boolean syncing;
    private boolean pendingResync;

    private ServerPlayerEntity serverPlayer;
    private ServerWorld world;
    private int duration;

    private Map<String, LivingEntity> actors = new HashMap<>();

    private Form cachedForm;

    /**
     * The film dresses the first person player for the duration of the playback, so what it
     * takes over has to be given back. It borrows exactly what it drives - the hotbar, the
     * armour and the off hand - and never the rest of the inventory, which no camera can see.
     */
    private boolean borrowedEquipment;
    private List<ItemStack> cachedHotbar = new ArrayList<>();
    private Map<EquipmentSlot, ItemStack> cachedEquipment = new EnumMap<>(EquipmentSlot.class);
    private int cacheSelectedSlot;
    private IEntity fpEntity;

    private float cacheHp;
    private int cacheHunger;
    private int cacheXpLevel;
    private float cacheXpProgress;
    private final Map<String, Set<RegistryEntry<StatusEffect>>> appliedStatusEffects = new HashMap<>();

    /**
     * Returns whether a playback-driven status effect instance needs re-applying due to missing,
     * amplifier change, or timeline seek/duration drift.
     */
    public static boolean shouldRefreshStatusEffect(int currentAmp, int currentDuration, int targetAmp, int targetDuration)
    {
        return currentAmp != targetAmp || Math.abs(currentDuration - targetDuration) > 25;
    }

    /**
     * Computes how {@link #goTo(int, int)} should move from {@code from} to {@code target}.
     * Backward seeks in {@link PlayerType#FILM_EDITOR} rewind world damage and replay forward
     * from tick {@code 0} instead of executing crossed action clips in reverse order.
     */
    public static SeekPlan computeSeekPlan(int from, int target, PlayerType type)
    {
        int clampedTarget = Math.max(0, target);

        if (from < clampedTarget)
        {
            return new SeekPlan(false, from, clampedTarget);
        }

        if (from == clampedTarget)
        {
            return new SeekPlan(false, clampedTarget, clampedTarget);
        }

        if (type == PlayerType.FILM_EDITOR)
        {
            return new SeekPlan(true, 0, clampedTarget);
        }

        return new SeekPlan(false, clampedTarget, clampedTarget);
    }

    /**
     * Resolves an actor's effective maximum HP across its {@code Form.hp} and recorded HUD channels,
     * clamped to vanilla {@code GENERIC_MAX_HEALTH} bounds {@code [1, 1024]}.
     */
    public static float resolveEffectiveMaxHealth(Character replay)
    {
        if (replay == null)
        {
            return 20F;
        }

        return resolveEffectiveMaxHealth(replay.form.get(), replay.keyframes.hud);
    }

    /**
     * Resolves effective maximum HP from optional {@code form} and {@code hud} channels.
     */
    public static float resolveEffectiveMaxHealth(Form form, RecordedHudData hud)
    {
        float formHp = form != null ? form.hp.get() : 20F;
        int hudMax = hud == null ? 0 : Math.max(
            maxIntChannel(hud.healthContainer),
            maxIntChannel(hud.health)
        );
        float effective = (form != null && formHp < 20F && hudMax <= 20) ? formHp : Math.max(formHp, hudMax);

        return MathUtils.clamp(effective, 1F, MAX_ACTOR_HEALTH);
    }


    public static String resolveActorName(Character replay)
    {
        if (replay == null)
        {
            return "";
        }

        return resolveActorName(replay.nameTag.get(), replay.getName());
    }


    public static String resolveActorName(String nameTag, String fallbackName)
    {
        if (nameTag != null && !nameTag.isEmpty())
        {
            return nameTag;
        }

        if (fallbackName == null || fallbackName.isEmpty() || fallbackName.equals("-") || fallbackName.indexOf('/') >= 0 || fallbackName.indexOf(':') >= 0)
        {
            return "";
        }

        return fallbackName;
    }


    /**
     * Replaces the victim and attacker placeholders in a raw death message without colliding when
     * both entities share the same default entity-type name (e.g. two {@link ActorEntity} instances).
     */
    public static String formatActorDeathMessage(String rawMessage, String ownDefaultName, String victimReplayName, String attackerRawName, String attackerReplayName)
    {
        if (rawMessage == null || rawMessage.isEmpty())
        {
            return "";
        }

        String text = rawMessage;

        if (victimReplayName != null && !victimReplayName.isEmpty() && ownDefaultName != null && !ownDefaultName.isEmpty() && !ownDefaultName.equals(victimReplayName))
        {
            int idx = text.indexOf(ownDefaultName);

            if (idx >= 0)
            {
                text = text.substring(0, idx) + victimReplayName + text.substring(idx + ownDefaultName.length());
            }
        }

        if (attackerReplayName != null && !attackerReplayName.isEmpty() && attackerRawName != null && !attackerRawName.isEmpty() && !attackerRawName.equals(attackerReplayName))
        {
            int idx = text.lastIndexOf(attackerRawName);

            if (idx >= 0)
            {
                text = text.substring(0, idx) + attackerReplayName + text.substring(idx + attackerRawName.length());
            }
        }

        if (attackerReplayName != null && !attackerReplayName.isEmpty() && text.contains(SuperFakePlayer.FAKE_PLAYER_NAME))
        {
            text = text.replace(SuperFakePlayer.FAKE_PLAYER_NAME, attackerReplayName);
        }

        return text;
    }

    private static int maxIntChannel(KeyframeChannel<Integer> channel)
    {
        if (channel == null || channel.isEmpty())
        {
            return 0;
        }

        int max = 0;

        for (Keyframe<Integer> kf : channel.getKeyframes())
        {
            if (kf.getValue() != null)
            {
                max = Math.max(max, kf.getValue());
            }
        }

        return max;
    }

    private static void applyEffectiveMaxHealth(ActorEntity actor, Character replay, boolean refillHealth)
    {
        float maxHp = resolveEffectiveMaxHealth(replay);
        EntityAttributeInstance attr = actor.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);

        if (attr != null)
        {
            attr.setBaseValue(maxHp);
        }

        if (refillHealth || actor.getHealth() > maxHp)
        {
            actor.setHealth(maxHp);
        }
    }

    private static Character findEnclosingReplay(BaseValue value)
    {
        BaseValue current = value.getParent();

        while (current != null)
        {
            if (current instanceof Character replay)
            {
                return replay;
            }

            current = current.getParent();
        }

        return null;
    }

    public ActionPlayer(ServerPlayerEntity serverPlayer, ServerWorld world, Project film, int tick, int countdown, int exception, PlayerType type)
    {
        this.world = world;
        this.film = film;
        this.tick = tick;
        this.countdown = countdown;
        this.exception = exception;
        this.type = type;

        this.serverPlayer = serverPlayer;
        this.duration = film.calculateDuration();

        this.updateReplayEntities();

        Character fpReplay = film.getFirstPersonReplay();

        if (this.type == PlayerType.NORMAL && this.serverPlayer != null && fpReplay != null)
        {
            this.borrowEquipment(fpReplay.keyframes);

            Morph morph = Morph.getMorph(this.serverPlayer);

            if (morph != null)
            {
                this.cachedForm = FormUtils.copy(morph.getForm());
            }

            ServerNetwork.sendMorphToTracked(this.serverPlayer, fpReplay.form.get());

            this.cacheHp = this.serverPlayer.getHealth();
            this.cacheHunger = this.serverPlayer.getHungerManager().getFoodLevel();
            this.cacheXpLevel = this.serverPlayer.experienceLevel;
            this.cacheXpProgress = this.serverPlayer.experienceProgress;

            applyFilmPlayerSettingsTo(this.serverPlayer, this.film.hp.get(), this.film.hunger.get(), this.film.xpLevel.get(), this.film.xpProgress.get());
        }
    }

    /** Equipment slots the film drives directly; the hotbar is driven by slot index instead. */
    private static final EquipmentSlot[] BORROWED_SLOTS = {EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private void borrowEquipment(CharacterKeyframes keyframes)
    {
        PlayerInventory inventory = this.serverPlayer.getInventory();

        if (!this.borrowedEquipment)
        {
            PovPlayerProtection.acquire(this.serverPlayer);
        }

        this.borrowedEquipment = true;
        this.cacheSelectedSlot = inventory.selectedSlot;
        this.fpEntity = new MCEntity(this.serverPlayer);

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            this.cachedHotbar.add(inventory.getStack(i).copy());

            /* Cells the replay says nothing about are left to the world during playback (see
             * ReplayKeyframes#applyEquipment), but they're still emptied once - otherwise the
             * player's own things would wander into frame. */
            if (!keyframes.drivesHotbarSlot(i))
            {
                inventory.setStack(i, ItemStack.EMPTY);
            }
        }

        for (EquipmentSlot slot : BORROWED_SLOTS)
        {
            this.cachedEquipment.put(slot, this.serverPlayer.getEquippedStack(slot).copy());

            if (keyframes.getEquipmentChannel(slot).isEmpty())
            {
                this.serverPlayer.equipStack(slot, ItemStack.EMPTY);
            }
        }
    }

    private void returnEquipment()
    {
        PlayerInventory inventory = this.serverPlayer.getInventory();

        /* Playback can be stopped more than once (the film ends, then the manager stops it) */
        if (this.borrowedEquipment)
        {
            PovPlayerProtection.release(this.serverPlayer);
        }

        this.borrowedEquipment = false;

        for (int i = 0; i < this.cachedHotbar.size(); i++)
        {
            inventory.setStack(i, this.cachedHotbar.get(i));
        }

        for (Map.Entry<EquipmentSlot, ItemStack> entry : this.cachedEquipment.entrySet())
        {
            this.serverPlayer.equipStack(entry.getKey(), entry.getValue());
        }

        ServerNetwork.sendSelectedSlot(this.serverPlayer, this.cacheSelectedSlot);
    }

    public static void applyFilmPlayerSettingsTo(ServerPlayerEntity player, float hp, float hunger, int xpLevel, float xpProgress)
    {
        player.setHealth(hp);
        player.getHungerManager().setFoodLevel((int) hunger);
        player.setExperienceLevel(xpLevel);
        player.experienceProgress = xpProgress;
    }

    /**
     * Reconcile the bodies in the world with the replays that ask for one. Whoever is still wanted
     * and still alive is left standing: this runs on every structural edit of the film, and razing
     * the whole cast each time handed every actor a new entity id - clients kept pointing at ids
     * that had just been discarded, and the bodies blinked out of the scene for a tick or two.
     */
    public void updateReplayEntities()
    {
        Map<String, LivingEntity> previous = new HashMap<>(this.actors);

        this.actors.clear();

        List<Character> list = this.film.replays.getList();

        for (int i = 0; i < list.size(); i++)
        {
            Character replay = list.get(i);
            boolean isActor = replay.actor.get() || replay.fp.get();

            if (i == this.exception || !isActor || !replay.enabled.get())
            {
                continue;
            }

            if (replay.fp.get() && this.serverPlayer != null)
            {
                if (this.type == PlayerType.NORMAL)
                {
                    this.actors.put(replay.getId(), this.serverPlayer);
                }
            }
            else
            {
                LivingEntity kept = previous.remove(replay.getId());

                /* Kept only when it is still an actor's body: a replay that just stopped being
                 * first person leaves the player behind under the same key, and the player is
                 * nobody's to keep driving as a puppet. */
                if (kept instanceof ActorEntity actor && !actor.isRemoved())
                {
                    this.actors.put(replay.getId(), actor);
                }
                else
                {
                    this.actors.put(replay.getId(), this.spawnActor(replay));
                }
            }
        }

        for (LivingEntity entity : previous.values())
        {
            if (!entity.isPlayer())
            {
                if (entity instanceof ActorEntity actor)
                {
                    actor.dropPickedUp();
                }

                entity.discard();
            }
        }

        this.broadcastActors();
    }

    /**
     * Restores the cast for a film restart/reset: discards any dead or dying shells,
     * respawns missing/killed actors, and resets combat state on surviving actors.
     */
    public void resetActors()
    {
        this.actors.entrySet().removeIf((entry) ->
        {
            LivingEntity entity = entry.getValue();

            if (entity instanceof ActorEntity actor && (actor.isRemoved() || actor.isDead()))
            {
                if (!actor.isRemoved())
                {
                    actor.dropPickedUp();
                    actor.discard();
                }

                return true;
            }

            return !entity.isPlayer() && entity.isRemoved();
        });

        this.updateReplayEntities();

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            if (entry.getValue() instanceof ActorEntity actor)
            {
                Character replay = (Character) this.film.replays.get(entry.getKey());

                applyEffectiveMaxHealth(actor, replay, true);
                actor.timeUntilRegen = 0;
                actor.hurtTime = 0;
                actor.maxHurtTime = 0;
                actor.deathTime = 0;
                actor.fallDistance = 0F;
                actor.setDeathMessageText("");
                actor.extinguish();
                actor.clearStatusEffects();
            }
        }

        if (this.serverPlayer != null && this.borrowedEquipment)
        {
            this.serverPlayer.clearStatusEffects();
        }

        this.appliedStatusEffects.clear();
    }

    private ActorEntity spawnActor(Character replay)
    {
        ActorEntity actor = new ActorEntity(BBSMod.ACTOR_ENTITY, this.world);

        actor.setReplay(this.film.getId(), replay.getId());
        actor.setReplayName(resolveActorName(replay));
        actor.setPickUpItems(replay.actorPickup.get());
        actor.setForm(FormUtils.copy(replay.form.get()));
        applyEffectiveMaxHealth(actor, replay, true);

        this.apply(actor, replay, this.tick, false);
        this.world.spawnEntity(actor);

        return actor;
    }

    private void broadcastActors()
    {
        for (ServerPlayerEntity player : this.world.getPlayers())
        {
            ServerNetwork.sendActors(player, this.film.getId(), this.actors);
        }
    }

    /**
     * Actors are props the film puts out, not creatures the world keeps, and the world may take one
     * away at any moment: a chunk that unloaded and came back drops its actor on the despawn flag.
     * The film would then keep driving a corpse - the take simply loses a body and never gets it
     * back. Anything missing is put back where its keyframes say it stands, and the map goes out
     * again so clients stop pointing at a dead id.
     *
     * <p>A body someone KILLED is the exception, and the reason the removal is asked for by name:
     * being hit is what the flag is for, and a death is a thing being filmed, not an accident to
     * undo. Putting it straight back made an actor unkillable by any means - a blow, a mob, even
     * {@code /kill} - because the next tick spawned a replacement. It stays down until the film is
     * restarted, which is what builds the cast again.</p>
     */
    private void reviveLostActors()
    {
        List<String> lost = null;

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            LivingEntity actor = entry.getValue();

            if (!actor.isPlayer() && actor.isRemoved())
            {
                if (lost == null)
                {
                    lost = new ArrayList<>();
                }

                lost.add(entry.getKey());
            }
        }

        if (lost == null)
        {
            return;
        }

        for (String id : lost)
        {
            Character replay = (Character) this.film.replays.get(id);
            LivingEntity previous = this.actors.get(id);
            boolean killed = previous != null && previous.getRemovalReason() == Entity.RemovalReason.KILLED;

            if (killed || replay == null || !replay.enabled.get())
            {
                this.actors.remove(id);
            }
            else
            {
                this.actors.put(id, this.spawnActor(replay));
            }
        }

        this.broadcastActors();
    }

    public ServerWorld getWorld()
    {
        return this.world;
    }

    /**
     * By uuid rather than by identity: dying and respawning hands the same person a brand new
     * {@link ServerPlayerEntity}, and a playback compared by reference then belonged to nobody.
     * It outlived the disconnect that should have ended it, still holding the equipment it had
     * borrowed - which the player never got back.
     */
    public boolean isPlayedBy(ServerPlayerEntity player)
    {
        return this.serverPlayer != null && player != null && this.serverPlayer.getUuid().equals(player.getUuid());
    }

    /** The same person, but the entity they are now - a respawn replaces the object entirely. */
    private void refreshPlayer()
    {
        if (this.serverPlayer == null)
        {
            return;
        }

        ServerPlayerEntity live = this.world.getServer().getPlayerManager().getPlayer(this.serverPlayer.getUuid());

        if (live != null)
        {
            this.serverPlayer = live;
        }
    }

    public void apply(LivingEntity actor, Character replay, float tick, boolean ticking)
    {
        /* Replay-local, the way the client already reads it when it draws: a looping replay wraps
         * the film's tick into its own window. The server never wrapped, so a looping replay's body
         * stood at the unwrapped tick - off in a part of the take the loop never reaches - while
         * the drawn one played its loop. */
        tick = replay.getTick((int) tick);

        double x = replay.keyframes.x.interpolate(tick);
        double y = replay.keyframes.y.interpolate(tick);
        double z = replay.keyframes.z.interpolate(tick);
        float yawHead = replay.keyframes.headYaw.interpolate(tick).floatValue();
        float yawBody = replay.keyframes.bodyYaw.interpolate(tick).floatValue();
        float pitch = replay.keyframes.pitch.interpolate(tick).floatValue();

        Vec3d pos = actor.getPos();
        boolean grounded = replay.keyframes.grounded.interpolate(tick) > 0;

        if (ticking)
        {
            /* Probe downwards so vanilla's collision registers the floor - see
             * ReplayKeyframes#GRAVITY_PROBE. */
            double dY = y - pos.y - (grounded ? CharacterKeyframes.GRAVITY_PROBE : 0D);

            actor.move(MovementType.SELF, new Vec3d(x - pos.x, dY, z - pos.z));
        }

        actor.setPosition(x, y, z);
        actor.setYaw(yawHead);
        actor.setHeadYaw(yawHead);
        actor.setPitch(pitch);
        actor.setBodyYaw(yawBody);
        boolean sneaking = EntityState.isOn(replay.keyframes.state(EntityState.SNEAKING).interpolate(tick));
        boolean swimming = EntityState.isOn(replay.keyframes.state(EntityState.SWIMMING).interpolate(tick));
        boolean gliding = EntityState.isOn(replay.keyframes.state(EntityState.GLIDING).interpolate(tick));

        actor.setSneaking(sneaking);
        actor.setOnGround(grounded);

        /* The sprinting flag is tracked data, so setting it here is what makes the
         * client spawn vanilla's sprinting particles for this actor. Swimming and gliding are
         * the same kind of thing: the flag is what spreads the elytra's wings and lays the body
         * flat on every client watching, and neither would happen from the frame alone. */
        actor.setSprinting(EntityState.isOn(replay.keyframes.state(EntityState.SPRINTING).interpolate(tick)));
        actor.setSwimming(swimming);
        ((EntityInvoker) actor).bbs$setFlag(EntityState.FALL_FLYING_FLAG, gliding);
        actor.setPose(EntityState.pose(gliding, swimming, sneaking));

        /* Vanilla counts the roll up while flying, and an actor is placed rather than flown, so
         * the recorded count is handed over - it's what ramps the elytra's dive. */
        ((LivingEntityRollAccessor) actor).bbs$setRoll(replay.keyframes.roll.interpolate(tick).intValue());

        /* Riding and creative flight are recorded but not written here: a replay doesn't mount
         * anyone, and flight is a permission on a real player. Both only pick an animation. */

        if (actor instanceof ServerPlayerEntity player)
        {
            /* On a player equipStack() is a write into the real inventory, so the replay may
             * only dress one whose equipment the film borrowed at startup and gives back on
             * stop. A replay turned first person mid-playback borrowed nothing and dresses
             * nobody. */
            if (this.borrowedEquipment)
            {
                this.dressPlayer(player, replay.keyframes, tick);
            }

            if (player.networkHandler != null)
            {
                player.networkHandler.syncWithPlayerPosition();
            }
        }
        else
        {
            actor.equipStack(EquipmentSlot.MAINHAND, replay.keyframes.getMainHandStack(tick));
            actor.equipStack(EquipmentSlot.OFFHAND, replay.keyframes.offHand.interpolate(tick, ItemStack.EMPTY));
            actor.equipStack(EquipmentSlot.HEAD, replay.keyframes.armorHead.interpolate(tick, ItemStack.EMPTY));
            actor.equipStack(EquipmentSlot.CHEST, replay.keyframes.armorChest.interpolate(tick, ItemStack.EMPTY));
            actor.equipStack(EquipmentSlot.LEGS, replay.keyframes.armorLegs.interpolate(tick, ItemStack.EMPTY));
            actor.equipStack(EquipmentSlot.FEET, replay.keyframes.armorFeet.interpolate(tick, ItemStack.EMPTY));
        }

        double vx = x - replay.keyframes.x.interpolate(tick - 1);
        double vy = y - replay.keyframes.y.interpolate(tick - 1);
        double vz = z - replay.keyframes.z.interpolate(tick - 1);

        if (vy == 0D)
        {
            vy = -CharacterKeyframes.GRAVITY_PROBE;
        }

        actor.setVelocity(vx, vy, vz);

        actor.fallDistance = replay.keyframes.fall.interpolate(tick).floatValue();

        if (tick >= 0F && (this.type == PlayerType.NORMAL || actor instanceof ActorEntity))
        {
            this.syncStatusEffects(actor, replay, tick);
        }
    }


    private void syncStatusEffects(LivingEntity actor, Character replay, float replayTick)
    {
        if (actor instanceof ServerPlayerEntity && !this.borrowedEquipment)
        {
            return;
        }

        List<StatusEffectEntry> active = StatusEffectsPovActionClip.collectActiveEffects(replay.povActions, replayTick, true);
        Map<RegistryEntry<StatusEffect>, StatusEffectEntry> desired = new LinkedHashMap<>();

        for (StatusEffectEntry entry : active)
        {
            Identifier id = Identifier.tryParse(entry.effectId);

            if (id == null)
            {
                continue;
            }

            Optional<RegistryEntry.Reference<StatusEffect>> resolved = Registries.STATUS_EFFECT.getEntry(id);

            if (resolved.isPresent())
            {
                RegistryEntry<StatusEffect> key = resolved.get();
                StatusEffectEntry existing = desired.get(key);

                if (existing == null || entry.amplifier >= existing.amplifier)
                {
                    desired.put(key, entry);
                }
            }
        }

        String replayId = replay.getId();
        Set<RegistryEntry<StatusEffect>> applied = this.appliedStatusEffects.computeIfAbsent(replayId, (k) -> new HashSet<>());

        applied.removeIf((effect) ->
        {
            if (desired.containsKey(effect))
            {
                return false;
            }

            actor.removeStatusEffect(effect);

            return true;
        });

        for (Map.Entry<RegistryEntry<StatusEffect>, StatusEffectEntry> pair : desired.entrySet())
        {
            RegistryEntry<StatusEffect> type = pair.getKey();
            StatusEffectEntry entry = pair.getValue();
            int duration = Math.max(2, entry.durationTicks <= 0 ? 40 : entry.durationTicks);
            StatusEffectInstance current = actor.getStatusEffect(type);

            if (current == null || shouldRefreshStatusEffect(current.getAmplifier(), current.getDuration(), entry.amplifier, duration))
            {
                actor.addStatusEffect(new StatusEffectInstance(type, duration, entry.amplifier, entry.ambient, entry.showParticles, entry.showIcon));
            }

            applied.add(type);
        }
    }

    /**
     * Lay the replay's frame out onto the first person player: nine hotbar cells, the armour,
     * the off hand and the selection. Nothing is put into the main hand - that's the selected
     * cell, and it's already there.
     */
    private void dressPlayer(ServerPlayerEntity player, CharacterKeyframes keyframes, float tick)
    {
        /* Selection first, so anything reading "the hand" during this frame reads the cell the
         * frame means rather than the one it just left. */
        int slot = keyframes.getSelectedSlot(tick);

        if (player.getInventory().selectedSlot != slot)
        {
            ServerNetwork.sendSelectedSlot(player, slot);
        }

        keyframes.applyEquipment(tick, this.fpEntity);
    }

    public boolean tick()
    {
        if (this.countdown > 0)
        {
            this.countdown -= 1;

            return false;
        }

        this.reviveLostActors();

        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            Character replay = (Character) this.film.replays.get(entry.getKey());

            if (replay != null)
            {
                this.apply(entry.getValue(), replay, this.tick, true);
            }
        }

        if (!this.playing)
        {
            return false;
        }

        if (this.tick >= 0)
        {
            this.applyAction();
        }

        this.tick += 1;

        return !this.syncing && this.type != PlayerType.RECORDING && this.tick >= this.duration;
    }

    private void applyAction()
    {
        SuperFakePlayer fakePlayer = SuperFakePlayer.get(this.world);
        List<Character> list = this.film.replays.getList();

        for (int pass = 0; pass < 2; pass++)
        {
            boolean damagePass = pass == 1;

            for (int i = 0; i < list.size(); i++)
            {
                if (i == this.exception)
                {
                    continue;
                }

                Character replay = list.get(i);

                if (!replay.enabled.get())
                {
                    continue;
                }

                LivingEntity actor = this.actors.get(replay.getId());

                /* Replay-local for the same reason the pose is - see apply(). The client answers its
                 * own clips on the wrapped tick, so an unwrapped one here had the two disagreeing. */
                replay.applyActions(actor, fakePlayer, this.film, replay.getTick(this.tick), damagePass);
            }
        }

        /* Chests the clips of this tick still hold open go up, the rest come
         * down - including when the film was scrubbed rather than played */
        fakePlayer.flushLids();
    }

    public void syncData(DataPath key, BaseType data)
    {
        /* findRecursively (not getRecursively) so an unresolvable path doesn't
         * throw and abort the whole server task. */
        BaseValue baseValue = this.film.findRecursively(key);

        if (baseValue != null)
        {
            this.pendingResync = false;
            baseValue.fromData(data);

            /* The edit may have moved the film's end - a keyframe past the camera's last clip, or
             * a replay switched off - and the playback stops (and takes its actors down) by it. */
            this.duration = this.film.calculateDuration();

            if (baseValue == this.film || baseValue.getId().equals("actor") || baseValue.getId().equals("fp") || baseValue.getId().equals("enabled") || baseValue.getId().equals("characters") || baseValue.getId().equals("replays"))
            {
                this.updateReplayEntities();
            }
            else if (baseValue.getId().equals("actor_pickup") && baseValue.getParent() instanceof Character replay)
            {
                if (this.actors.get(replay.getId()) instanceof ActorEntity actor)
                {
                    actor.setPickUpItems(replay.actorPickup.get());
                }
            }
            else if (baseValue.getId().equals("form") && baseValue.getParent() instanceof Character replay)
            {
                /* A costume change, not a change of cast: the body already standing there takes the
                 * new form. Rebuilding the cast over it would hand every actor in the film a fresh
                 * entity id, and until now nothing happened at all - the actor kept its old form
                 * until something else forced a restart. */
                if (this.actors.get(replay.getId()) instanceof ActorEntity actor)
                {
                    actor.setForm(FormUtils.copy(replay.form.get()));
                    applyEffectiveMaxHealth(actor, replay, true);
                }
            }
            else if (baseValue.getId().equals("hp") || baseValue.getId().equals("hotbar_health") || baseValue.getId().equals("hotbar_health_container"))
            {
                Character replay = findEnclosingReplay(baseValue);

                if (replay != null && this.actors.get(replay.getId()) instanceof ActorEntity actor && !actor.isDead())
                {
                    applyEffectiveMaxHealth(actor, replay, true);
                }
            }
            else if ((baseValue.getId().equals("name_tag") || baseValue.getId().equals("label")) && baseValue.getParent() instanceof Character replay)
            {
                if (this.actors.get(replay.getId()) instanceof ActorEntity actor)
                {
                    actor.setReplayName(resolveActorName(replay));
                }
            }
        }
        else if (!this.pendingResync && this.serverPlayer != null)
        {
            /* The client edited a path we don't have (e.g. a keyframe it just
             * inserted but hasn't structurally synced yet). Ask it to re-send the
             * whole film so we catch up; debounced until that full data arrives. */
            this.pendingResync = true;

            ServerNetwork.requestFilmResync(this.serverPlayer, this.film.getId());
        }
    }

    public void goTo(int tick)
    {
        this.goTo(this.tick, tick);
    }

    public void goTo(int from, int tick)
    {
        int target = Math.max(0, tick);
        SeekPlan plan = computeSeekPlan(from, target, this.type);

        if (plan.rewind())
        {
            BBSLog.info("ACTION", "REWIND_SEEK", "film", this.film != null ? this.film.getId() : "", "from", from, "to", target);
            this.rewindForSeek();
        }

        if (plan.replayStart() < plan.replayEnd())
        {
            this.tick = plan.replayStart();

            while (this.tick < plan.replayEnd())
            {
                this.tick += 1;

                for (LivingEntity actor : this.actors.values())
                {
                    if (actor.timeUntilRegen > 0)
                    {
                        actor.timeUntilRegen -= 1;
                    }

                    if (actor.hurtTime > 0)
                    {
                        actor.hurtTime -= 1;
                    }
                }

                this.applyAction();
            }
        }
        else
        {
            /* Nothing to replay, but the destination is still the destination: a rewind to the
             * very frame the walk would have started from has to land there all the same. */
            this.tick = target;
        }

        /* Poses after the actions and at the destination, not before: replaying the actions walks
         * the tick counter, and an actor placed before that walk stands on the frame it is leaving
         * rather than the one it was asked for. A restart jumps from 0, so that stale frame was
         * the very beginning - the actor appeared at the origin for a tick before catching up. */
        for (Map.Entry<String, LivingEntity> entry : this.actors.entrySet())
        {
            Character replay = (Character) this.film.replays.get(entry.getKey());

            if (replay != null)
            {
                this.apply(entry.getValue(), replay, this.tick, false);
            }
        }
    }

    private void rewindForSeek()
    {
        ActionManager actions = BBSMod.getActions();

        if (actions != null && this.world != null)
        {
            actions.restoreDamage(this.world);
        }

        this.resetActors();
    }

    public void stop()
    {
        SuperFakePlayer fakePlayer = SuperFakePlayer.getIfPresent(this.world);

        /* Nothing asks for a lid any more, so every one the film opened closes */
        if (fakePlayer != null)
        {
            fakePlayer.flushLids();
        }

        for (LivingEntity value : this.actors.values())
        {
            if (!value.isPlayer())
            {
                /* Before the body goes: what it swept up during the take is the world's, not the
                 * film's, and this is the last moment there is anywhere to put it back. */
                if (value instanceof ActorEntity actor)
                {
                    actor.dropPickedUp();
                }

                value.discard();
            }
        }

        /* Every way a playback ends comes through here - the film reaching its end, the editor
         * stopping it, the player disconnecting, the server shutting down - so this is the one
         * place that has to let damage control go. Releasing a hold that was already released
         * does nothing, which is what makes stopping twice harmless. */
        BBSMod.getActions().stopDamage(this.world, this);

        if (this.serverPlayer != null && (this.borrowedEquipment || this.type == PlayerType.RECORDING))
        {
            this.serverPlayer.clearStatusEffects();
        }

        this.appliedStatusEffects.clear();

        /* Whether the equipment was borrowed, not whether it would be borrowed now: the film's
         * first person replay can be toggled off mid-playback, and then there would be nothing
         * to give back. */
        if (this.borrowedEquipment)
        {
            this.refreshPlayer();

            this.returnEquipment();

            ServerNetwork.sendMorphToTracked(this.serverPlayer, this.cachedForm);

            this.serverPlayer.setHealth(this.cacheHp);
            this.serverPlayer.getHungerManager().setFoodLevel(this.cacheHunger);
            this.serverPlayer.experienceProgress = this.cacheXpProgress;
            this.serverPlayer.setExperienceLevel(this.cacheXpLevel);
        }
    }

    public void toggle()
    {
        this.playing = !this.playing;
    }

    /**
     * Execution plan returned by {@link #computeSeekPlan(int, int, PlayerType)}.
     */
    public record SeekPlan(boolean rewind, int replayStart, int replayEnd)
    {}
}
