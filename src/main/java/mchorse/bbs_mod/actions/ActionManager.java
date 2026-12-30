package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.DataPath;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public class ActionManager
{
    private List<ActionPlayer> players = new ArrayList<>();
    private Map<UUID, ActionRecorder> recorders = new HashMap<>();
    private Map<UUID, ActionRecorder> externalRecorders = new HashMap<>();
    private Map<ServerWorld, DamageControl> dc = new HashMap<>();
    private long serverTick;


    /**
     * Returns whether {@code entity} should be recorded by action mixins: native {@link ServerPlayerEntity}
     * players or {@link SuperFakePlayer} agents explicitly registered via {@link #registerExternalRecorder}.
     */
    public static boolean isRecordablePlayer(Entity entity)
    {
        if (!(entity instanceof ServerPlayerEntity player))
        {
            return false;
        }

        if (player.getClass() == ServerPlayerEntity.class)
        {
            return true;
        }

        ActionManager manager = BBSMod.getActions();

        return manager != null && manager.externalRecorders.containsKey(player.getUuid());
    }


    /**
     * Returns whether {@code source} originated from a film replay attack ({@link ActorEntity} or playback {@link SuperFakePlayer}).
     */
    public static boolean isReplayAttackSource(DamageSource source)
    {
        if (source == null)
        {
            return false;
        }

        Entity attacker = source.getAttacker();

        return attacker instanceof ActorEntity
            || (attacker instanceof SuperFakePlayer && !(attacker instanceof McpAgentPlayer));
    }


    /**
     * Returns whether a {@code DamageActionClip} should be recorded onto the active recording replay.
     * Replays with {@code actor == true} take hits live from the attacker's {@code AttackActionClip},
     * whereas non-replay damage ({@code /kill}, fall, environment, mobs) or {@code actor == false}
     * replays record a {@code DamageActionClip} on the recording replay itself.
     */
    public static boolean shouldRecordPlayerDamage(boolean recordingReplayIsActor, boolean fromReplayAttack)
    {
        return !fromReplayAttack || !recordingReplayIsActor;
    }


    /**
     * Stopping, not just forgetting: playback borrows the first person player's equipment and
     * only gives it back on stop, so dropping the players on the floor here would leave them
     * dressed as the film - their own items gone with the server they left. Damage control is
     * held the same way, and stopping is what makes the world it was keeping get put back
     * rather than saved broken.
     */
    public void reset()
    {
        for (ActionPlayer player : this.players)
        {
            player.stop();
        }

        for (ActionRecorder recorder : this.recorders.values())
        {
            recorder.restoreInventory(recorder.resolvePlayer());
            this.stopDamage(recorder.getWorld(), recorder);
        }

        this.players.clear();
        this.recorders.clear();
        this.externalRecorders.clear();

        /* Whatever is left is held by hand (/bbs dc start). The server is going away, so this
         * is the last chance to put those worlds back - forgetting them here is what used to
         * save the damage into the world for good. */
        List<DamageControl> remaining = new ArrayList<>(this.dc.values());

        this.dc.clear();

        for (DamageControl control : remaining)
        {
            control.restore();
        }
    }

    /** Give a leaving player their equipment back and drop any playback that was dressing them. */
    public void stopFor(ServerPlayerEntity player)
    {
        this.players.removeIf((next) ->
        {
            if (next.isPlayedBy(player))
            {
                next.stop();

                return true;
            }

            return false;
        });

        ActionRecorder recorder = player == null ? null : this.recorders.remove(player.getUuid());

        if (player != null)
        {
            this.externalRecorders.remove(player.getUuid());
        }

        if (recorder != null)
        {
            recorder.restoreInventory(player);
            this.stopDamage(recorder.getWorld(), recorder);
        }
    }

    public void tick()
    {
        this.serverTick += 1L;

        this.players.removeIf((player) ->
        {
            boolean tick = player.tick();

            if (tick)
            {
                player.stop();
            }

            return tick;
        });

        for (ActionRecorder recorder : this.recorders.values())
        {
            ServerPlayerEntity player = recorder.resolvePlayer();

            if (player != null)
            {
                recorder.tick(player);
            }
        }

        for (DamageControl control : this.dc.values())
        {
            control.flushIfDirty(this.serverTick, false);
        }
    }

    /* Actions playback */

    public void syncData(String filmId, DataPath key, BaseType data)
    {
        for (ActionPlayer player : this.players)
        {
            if (player.film.getId().equals(filmId))
            {
                player.syncData(key, data);
            }
        }
    }

    public ActionPlayer getPlayer(String filmId)
    {
        for (ActionPlayer player : this.players)
        {
            if (player.film.getId().equals(filmId))
            {
                return player;
            }
        }

        return null;
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Project film, int tick)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, PlayerType.NORMAL);
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Project film, int tick, PlayerType type)
    {
        return this.play(serverPlayer, world, film, tick, 0, -1, type);
    }

    public ActionPlayer play(ServerPlayerEntity serverPlayer, ServerWorld world, Project film, int tick, int countdown, int exception, PlayerType type)
    {
        if (film != null)
        {
            /* One playback per film, and the one asked for last wins. Playing a film for several
             * players at once (/bbs film @a play) called this once per player, and each call put
             * its own full cast into the world - the scene was acted two, three, five times over,
             * on top of itself, while stopping and seeking only ever reached the first. */
            this.stop(film.getId());

            ActionPlayer player = new ActionPlayer(serverPlayer, world, film, tick, countdown, exception, type);

            this.players.add(player);

            /* The playback itself holds damage control, and lets go in ActionPlayer#stop - so
             * every way a playback can end, including ones added later, puts the world back
             * without having to remember to say so here. */
            this.trackDamage(world, player);

            BBSLog.info("ACTION", "PLAY_START", "film", film.getId(), "type", type == null ? "null" : type.name(), "tick", tick, "countdown", countdown, "exception", exception);

            return player;
        }

        return null;
    }

    public void stop(String filmId)
    {
        Iterator<ActionPlayer> it = this.players.iterator();

        while (it.hasNext())
        {
            ActionPlayer next = it.next();

            if (next.film.getId().equals(filmId))
            {
                BBSLog.info("ACTION", "PLAY_STOP", "film", filmId, "type", next.type == null ? "null" : next.type.name(), "tick", next.tick);
                next.stop();
                it.remove();
            }
        }
    }

    /* Actions recording */

    public void startRecording(Project film, ServerPlayerEntity entity, int tick, int countdown, int replayId)
    {
        /* Recorded action ticks remain relative to 0 because UIFilmPanel shifts copied clips by initialTick. */
        ActionRecorder recorder = new ActionRecorder(film, entity, 0, countdown, replayId);

        this.play(entity, entity.getServerWorld(), film, tick, countdown, replayId, PlayerType.RECORDING);

        /* The recording outlives the playback that drives it - the film can reach its end while
         * the take is still going - so the recorder holds damage control in its own right. */
        this.trackDamage(recorder.getWorld(), recorder);

        this.recorders.put(entity.getUuid(), recorder);

        BBSLog.info("ACTION", "REC_START", "film", film == null ? "null" : film.getId(), "tick", tick, "countdown", countdown, "replayId", replayId);
    }

    public void registerExternalRecorder(ServerPlayerEntity entity, ActionRecorder recorder)
    {
        if (entity != null && recorder != null)
        {
            this.externalRecorders.put(entity.getUuid(), recorder);
        }
    }


    public void unregisterExternalRecorder(ServerPlayerEntity entity)
    {
        if (entity != null)
        {
            this.externalRecorders.remove(entity.getUuid());
        }
    }


    public ActionRecorder getExternalRecorder(UUID uuid)
    {
        return uuid == null ? null : this.externalRecorders.get(uuid);
    }


    private ActionRecorder findRecorder(UUID uuid)
    {
        if (uuid == null)
        {
            return null;
        }

        ActionRecorder recorder = this.recorders.get(uuid);

        return recorder != null ? recorder : this.externalRecorders.get(uuid);
    }


    public void addAction(ServerPlayerEntity entity, Supplier<ActionClip> supplier)
    {
        ActionRecorder recorder = entity == null ? null : this.findRecorder(entity.getUuid());

        if (recorder != null && supplier != null)
        {
            ActionClip actionClip = supplier.get();

            if (actionClip != null)
            {
                recorder.add(actionClip);
            }
        }
    }

    public boolean shouldRecordPlayerDamage(ServerPlayerEntity player, DamageSource source)
    {
        ActionRecorder recorder = player == null ? null : this.findRecorder(player.getUuid());

        if (recorder == null || recorder.getFilm() == null)
        {
            return false;
        }

        Character replay = CollectionUtils.getSafe(recorder.getFilm().replays.getList(), recorder.getRecordingReplayId());
        boolean isActor = replay != null && replay.actor.get();

        return shouldRecordPlayerDamage(isActor, isReplayAttackSource(source));
    }


    public String resolveRecordingReplayName(ServerPlayerEntity player)
    {
        ActionRecorder recorder = player == null ? null : this.findRecorder(player.getUuid());

        if (recorder == null || recorder.getFilm() == null)
        {
            return "";
        }

        Character replay = CollectionUtils.getSafe(recorder.getFilm().replays.getList(), recorder.getRecordingReplayId());

        return ActionPlayer.resolveActorName(replay);
    }


    public ActionRecorder stopRecording(ServerPlayerEntity entity)
    {
        ActionRecorder remove = entity == null ? null : this.recorders.remove(entity.getUuid());

        if (remove == null)
        {
            return null;
        }

        this.stop(remove.getFilm().getId());
        remove.restoreInventory(entity);
        this.stopDamage(remove.getWorld(), remove);

        if (entity != null)
        {
            entity.clearStatusEffects();
        }

        BBSLog.info(
            "ACTION", "REC_STOP",
            "film", remove.getFilm() == null ? "null" : remove.getFilm().getId(),
            "replayId", remove.getRecordingReplayId(),
            "clips", remove.getClips().get().size()
        );

        return remove;
    }

    /* Damage control */

    /** Whether anything is being kept intact right now - the cheap check the block hook needs. */
    public boolean isTracking()
    {
        return !this.dc.isEmpty();
    }

    /** Take a hold on the world's snapshot by hand, for /bbs dc start. */
    public void trackDamage(ServerWorld world)
    {
        this.trackDamage(world, null);
    }

    public void trackDamage(ServerWorld world, Object owner)
    {
        this.dc.computeIfAbsent(world, DamageControl::new).acquire(owner);
    }

    /** Let go of a hold taken by hand, for /bbs dc stop. */
    public void stopDamage(ServerWorld world)
    {
        this.stopDamage(world, null);
    }

    public void stopDamage(ServerWorld world, Object owner)
    {
        DamageControl damageControl = this.dc.get(world);

        if (damageControl != null && damageControl.release(owner))
        {
            /* Dropped before restoring, not after: putting a block back is itself a block
             * change, and a door or a bed puts its other half back too - a snapshot still
             * reachable from here would be written to while it's being walked. */
            this.dc.remove(world);

            damageControl.restore();
        }
    }

    public void resetDamage(ServerWorld world)
    {
        DamageControl dc = this.dc.remove(world);

        if (dc != null)
        {
            dc.restore();
        }
    }

    /**
     * Put a world back the way its snapshot remembers it WITHOUT letting go of anyone's hold.
     * The film editor's restart rewinds a LIVING playback (stopping and starting again blinked
     * the whole cast), and the stop/start restart used to put the world back by dying — the
     * rewind keeps everything alive, so the world reset has to be asked for out loud.
     *
     * <p>The snapshot steps out of the registry for the walk — putting a block back is itself a
     * block change and would be captured into the very snapshot being restored — and steps back
     * in, emptied, to keep recording from here on with the same holders.
     */
    public void restoreDamage(ServerWorld world)
    {
        DamageControl damageControl = this.dc.remove(world);

        if (damageControl != null)
        {
            damageControl.restore();
            this.dc.put(world, damageControl);
        }
    }

    public void changedBlock(ServerWorld world, BlockPos pos, BlockState state, NbtCompound blockEntity)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.addBlock(pos, state, blockEntity);
        }
    }


    public void changedBlock(BlockPos pos, BlockState state, NbtCompound blockEntity)
    {
        for (DamageControl control : this.dc.values())
        {
            control.addBlock(pos, state, blockEntity);
        }
    }


    /**
     * Take a region out of the matching world's snapshot.
     */
    public void forgetBlocks(ServerWorld world, BlockPos min, BlockPos max)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.forget(min, max);
        }
    }


    /**
     * Take a region out of every snapshot. Kept for callers without a dimension reference.
     */
    public void forgetBlocks(BlockPos min, BlockPos max)
    {
        for (DamageControl control : this.dc.values())
        {
            control.forget(min, max);
        }
    }


    public void flushDamage(ServerWorld world)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.flushIfDirty(this.serverTick, true);
        }
    }


    public void recoverPersistedDamage(MinecraftServer server)
    {
        if (!this.dc.isEmpty())
        {
            return;
        }

        DamageControlStorage.recoverAll(server);
    }


    public Collection<DamageControl> getDamageControls()
    {
        return this.dc.values();
    }


    public void spawnedEntity(ServerWorld world, Entity entity)
    {
        DamageControl control = this.dc.get(world);

        if (control != null)
        {
            control.addEntity(entity);
        }
    }


    public void spawnedEntity(Entity entity)
    {
        if (entity != null && entity.getWorld() instanceof ServerWorld serverWorld)
        {
            this.spawnedEntity(serverWorld, entity);

            return;
        }

        for (DamageControl control : this.dc.values())
        {
            control.addEntity(entity);
        }
    }
}
