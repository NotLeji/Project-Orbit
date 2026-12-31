package mchorse.bbs_mod.film;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ItemUseEffects;
import mchorse.bbs_mod.client.renderer.LivePlayerItemUse;
import mchorse.bbs_mod.client.renderer.ThirdPersonItemUse;
import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import mchorse.bbs_mod.vfx.smear.SmearCharacterState;
import mchorse.bbs_mod.film.replays.CharacterItemUse;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.tracks.AnchorResolver;
import mchorse.bbs_mod.film.replays.tracks.TrackBehaviour;
import mchorse.bbs_mod.film.replays.tracks.TrackBehaviours;
import mchorse.bbs_mod.film.replays.tracks.TrackContext;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.film.perf.PerfPolicy;
import mchorse.bbs_mod.mixin.EntityInvoker;
import mchorse.bbs_mod.mixin.LivingEntityRollAccessor;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.pov.hand.PovHandDepthManager;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.api.client.events.ProjectEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

public abstract class BaseProjectController
{
    private static final int PARALLEL_EVAL_THRESHOLD = 16;

    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Vector3f TEMP_VECTOR = new Vector3f();

    public final Project film;

    /** The film's entities keyed by their replay's stable id, in replay-list order. */
    public final Map<String, IEntity> entities = new LinkedHashMap<>();

    public boolean paused;
    public int exception = -1;

    private final AnchorResolver anchors = this::resolveAnchor;
    private final Map<String, LiveActorState> liveActorStates = new LinkedHashMap<>();
    private final Set<IEntity> skippedTickEntities = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<IEntity> skippedFrameEntities = Collections.newSetFromMap(new IdentityHashMap<>());
    private Map<String, Character> currentReplayById;
    private int currentRenderIndex = -1;

    /* Rendering helpers */

    public BaseProjectController(Project film)
    {
        this.film = film;
    }

    /**
     * The film's replays, or nothing at all when no film is open — the editor keeps its controller
     * around while the panel shows no film (see {@link #createEntities()}, which returns early for
     * the same reason). These loops used to walk the entity map, which is simply empty then; walking
     * the replay list instead means the absent film has to be answered for here.
     */
    protected List<Character> replays()
    {
        return this.film == null ? Collections.emptyList() : this.film.replays.getList();
    }

    public Map<String, IEntity> getEntities()
    {
        return this.entities;
    }

    /**
     * Returns tracked live server {@link ActorEntity} combat and death state for {@code replay}.
     */
    public LiveActorState getLiveActorState(Character replay)
    {
        return replay == null ? null : this.liveActorStates.get(replay.getId());
    }


    public void clearLiveActorStates()
    {
        this.liveActorStates.clear();
    }

    protected void syncLiveActorStates(int ticks)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc == null ? null : mc.world;
        Map<String, Integer> actors = this.getActors();

        for (Character replay : this.replays())
        {
            if (replay == null)
            {
                continue;
            }

            ActorEntity liveActor = null;

            if (world != null && actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null && world.getEntityById(entityId) instanceof ActorEntity actor)
                {
                    liveActor = actor;
                }
            }

            if (liveActor != null)
            {
                LiveActorState state = this.liveActorStates.computeIfAbsent(replay.getId(), (k) -> new LiveActorState());

                state.updateFromActor(
                    liveActor.getId(),
                    ticks,
                    liveActor.getHealth(),
                    liveActor.getMaxHealth(),
                    liveActor.getAbsorptionAmount(),
                    liveActor.hurtTime,
                    liveActor.maxHurtTime,
                    liveActor.getDamageTiltYaw(),
                    liveActor.deathTime,
                    liveActor.isDead(),
                    liveActor.getDeathMessageText()
                );
            }
            else
            {
                LiveActorState existing = this.liveActorStates.get(replay.getId());

                if (existing != null)
                {
                    if (!replay.actor.get())
                    {
                        this.liveActorStates.remove(replay.getId());
                    }
                    else if (existing.dead)
                    {
                        existing.tickAfterRemoval(ticks);
                    }
                }
            }
        }
    }

    public void togglePause()
    {
        this.paused = !this.paused;
    }

    public void createEntities()
    {
        this.entities.clear();
        this.liveActorStates.clear();
        this.skippedTickEntities.clear();
        this.skippedFrameEntities.clear();

        if (this.film == null)
        {
            return;
        }

        int i = 0;

        for (Character replay : this.film.replays.getList())
        {
            if (replay.enabled.get())
            {
                World world = MinecraftClient.getInstance().world;
                IEntity entity = new StubEntity(world);
                int ticks = replay.getTick(this.getTick());

                entity.setForm(FormUtils.copy(replay.form.get()));
                replay.keyframes.apply(ticks, entity);
                LookTrack.applyLiveLookAt(replay, this.film.replays.getList(), this.getTick(), entity, null);
                entity.setPrevX(entity.getX());
                entity.setPrevY(entity.getY());
                entity.setPrevZ(entity.getZ());

                entity.setPrevYaw(entity.getYaw());
                entity.setPrevHeadYaw(entity.getHeadYaw());
                entity.setPrevPitch(entity.getPitch());
                entity.setPrevBodyYaw(entity.getBodyYaw());

                this.entities.put(replay.getId(), entity);
            }

            i += 1;
        }

        ProjectEvents.CREATED.invoker().onFilmCreated(this);
    }

    public abstract Map<String, Integer> getActors();

    public abstract int getTick();

    public boolean hasFinished()
    {
        return false;
    }

    public void update()
    {
        this.updateEntities(this.getTick());
    }

    protected void updateEntities(int ticks)
    {
        this.syncLiveActorStates(ticks);

        ProjectEvents.TICK_BEFORE.invoker().onFilmTick(this, ticks);
        BreakBlockActionClip.beginClientBreakFrame();


        List<Character> replays = this.replays();
        Map<String, Character> replayById = new HashMap<>(replays.size());

        for (Character candidate : replays)
        {
            if (candidate != null)
            {
                replayById.put(candidate.getId(), candidate);
            }
        }

        List<TickEntry> active = new ArrayList<>(replays.size());

        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);
            IEntity entity = this.entities.get(replay.getId());

            if (entity == null || !this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                /* Replay-local: a looping replay wraps the film tick to its own window, and that must not
                 * carry over to the next replay in the loop (which would then wrap an already wrapped tick). */
                int replayTicks = replay.getTick(ticks);

                if (PerfPolicy.shouldSkipTick(this, replay, entity, replayTicks))
                {
                    this.skippedTickEntities.add(entity);
                    PerfPolicy.holdPose(entity);

                    continue;
                }

                boolean resumedFromSkip = this.skippedTickEntities.remove(entity);

                this.updateEntityAndForm(entity, replayTicks);
                active.add(new TickEntry(replay, entity, replayTicks, resumedFromSkip));
            }
        }

        /* Pre-evaluate pure-CPU keyframe interpolation and live LookTrack angles in parallel for large casts. */
        this.preEvaluateActiveReplays(active, replayById);

        Map<String, Integer> actors = this.getActors();
        this.currentReplayById = replayById;

        try
        {
            for (TickEntry entry : active)
            {
                this.applyEvaluatedEntry(entry, actors);
            }
        }
        finally
        {
            this.currentReplayById = null;
        }

        BreakBlockActionClip.endClientBreakFrame(MinecraftClient.getInstance().world);


        ProjectEvents.TICK_AFTER.invoker().onFilmTick(this, ticks);
    }


    private void preEvaluateActiveReplays(List<TickEntry> active, Map<String, Character> replayById)
    {
        if (active.size() < PARALLEL_EVAL_THRESHOLD || BBSExecutors.cpuThreads() <= 1)
        {
            return;
        }

        int workers = Math.min(BBSExecutors.cpuThreads(), active.size());
        int chunk = (active.size() + workers - 1) / workers;
        List<CompletableFuture<Void>> futures = new ArrayList<>(workers);
        int filmTick = this.getTick();

        for (int start = 0; start < active.size(); start += chunk)
        {
            final int from = start;
            final int to = Math.min(active.size(), start + chunk);

            futures.add(CompletableFuture.runAsync(() ->
            {
                for (int k = from; k < to; k++)
                {
                    TickEntry entry = active.get(k);

                    try
                    {
                        StubEntity scratch = new StubEntity(null);

                        scratch.copy(entry.entity);
                        copyEquipment(entry.entity, scratch);
                        entry.replay.keyframes.apply(entry.replayTicks, scratch);
                        LookTrack.applyLiveLookAt(entry.replay, replayById, filmTick, scratch, null);
                        entry.scratch = scratch;
                    }
                    catch (Exception e)
                    {
                        BBSLog.warnOnce("perf:pareval:" + e.getClass().getSimpleName(), "PERF", "PARALLEL_EVAL_FAIL", "replay", entry.replay.getId(), "err", e.getMessage());
                    }
                }
            }, BBSExecutors.cpu()));
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
    }


    private void applyEvaluatedEntry(TickEntry entry, Map<String, Integer> actors)
    {
        Character replay = entry.replay;
        IEntity entity = entry.entity;
        int replayTicks = entry.replayTicks;

        if (entry.scratch != null)
        {
            copyEvaluatedState(entry.scratch, entity);

            if (DamageActionClip.hasHurtAt(replay, replayTicks))
            {
                entity.setHurtTimer(Math.max(entity.getHurtTimer(), DamageActionClip.HURT_FLASH_TICKS));
            }
        }
        else
        {
            this.applyReplay(replay, replayTicks, entity);
        }

        /* Snap previous pose on resume so interpolation never streaks from the frozen tick. */
        if (entry.resumedFromSkip)
        {
            PerfPolicy.holdPose(entity);
        }

        ItemUseEffects.tick(replay, entity, replayTicks);

        boolean clientActionsApplied = false;

        if (actors != null)
        {
            Integer entityId = actors.get(replay.getId());

            if (entityId != null)
            {
                Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                if (anEntity instanceof ActorEntity actor)
                {
                    float yaw = entity.getYaw();
                    float pitch = entity.getPitch();

                    actor.setYaw(yaw);
                    actor.setHeadYaw(entity.getHeadYaw());
                    actor.setBodyYaw(entity.getBodyYaw());
                    actor.setPitch(pitch);

                    double x = replay.keyframes.x.interpolate(replayTicks);
                    double y = replay.keyframes.y.interpolate(replayTicks);
                    double z = replay.keyframes.z.interpolate(replayTicks);

                    actor.updateTrackedPositionAndAngles(x, y, z, yaw, pitch, 0);
                    actor.setPosition(x, y, z);

                    entity.setHurtTimer(Math.max(entity.getHurtTimer(), actor.hurtTime));
                    replay.applyClientActions(replayTicks, new MCEntity(anEntity), this.film);
                    clientActionsApplied = true;
                }
                else if (anEntity instanceof PlayerEntity player)
                {
                    double x = replay.keyframes.x.interpolate(replayTicks);
                    double y = replay.keyframes.y.interpolate(replayTicks);
                    double z = replay.keyframes.z.interpolate(replayTicks);
                    double prevX = replay.keyframes.x.interpolate(replayTicks - 1);
                    double prevY = replay.keyframes.y.interpolate(replayTicks - 1);
                    double prevZ = replay.keyframes.z.interpolate(replayTicks - 1);

                    player.setVelocity(x - prevX, y - prevY, z - prevZ);
                }
            }
        }

        if (!clientActionsApplied)
        {
            replay.applyClientActions(replayTicks, entity, this.film);
        }
    }

    public void updateEndWorld()
    {
        int ticks = this.getTick();

        List<Character> replays = this.replays();

        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);
            IEntity entity = this.entities.get(replay.getId());

            if (entity == null || !this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                /* Replay-local, like in updateEntities: a looping replay wraps the film tick to its own
                 * window, and writing that back into the loop variable handed the wrapped tick to every
                 * replay after it — which then wrapped an already wrapped tick. */
                int replayTicks = replay.getTick(ticks);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                        if (anEntity instanceof PlayerEntity player)
                        {
                            double x = replay.keyframes.x.interpolate(replayTicks);
                            double y = replay.keyframes.y.interpolate(replayTicks);
                            double z = replay.keyframes.z.interpolate(replayTicks);
                            boolean sneaking = EntityState.isOn(replay.keyframes.state(EntityState.SNEAKING).interpolate(replayTicks));
                            boolean grounded = EntityState.isOn(replay.keyframes.state(EntityState.GROUNDED).interpolate(replayTicks));
                            boolean swimming = EntityState.isOn(replay.keyframes.state(EntityState.SWIMMING).interpolate(replayTicks));
                            boolean gliding = EntityState.isOn(replay.keyframes.state(EntityState.GLIDING).interpolate(replayTicks));

                            Vec3d pos = player.getPos();

                            /* Probe downwards so vanilla's collision registers the floor - see
                             * ReplayKeyframes#GRAVITY_PROBE. */
                            double dY = y - pos.y - (grounded ? CharacterKeyframes.GRAVITY_PROBE : 0D);

                            player.move(MovementType.SELF, new Vec3d(x - pos.x, dY, z - pos.z));
                            player.setPosition(x, y, z);

                            float yawHead = entity.getHeadYaw();
                            float yawBody = entity.getBodyYaw();
                            float pitch = entity.getPitch();

                            player.setYaw(yawHead);
                            player.setHeadYaw(yawHead);
                            player.setPitch(pitch);
                            player.setBodyYaw(yawBody);

                            player.setSneaking(sneaking);
                            player.setOnGround(grounded);

                            /* The player's own tick overwrites this from the input every tick, but
                             * baseTick (which spawns the sprinting particles) runs before it, so a
                             * value written at the end of the world tick is the one vanilla sees. */
                            player.setSprinting(EntityState.isOn(replay.keyframes.state(EntityState.SPRINTING).interpolate(replayTicks)));

                            /* Same window, same reason: written at the end of the world tick so
                             * the player's own tick doesn't get to overwrite them first. */
                            player.setSwimming(swimming);
                            ((EntityInvoker) player).bbs$setFlag(EntityState.FALL_FLYING_FLAG, gliding);
                            player.setPose(EntityState.pose(gliding, swimming, sneaking));
                            ((LivingEntityRollAccessor) player).bbs$setRoll(replay.keyframes.roll.interpolate(replayTicks).intValue());

                            /* First person teleports the player from keyframes instead of walking it, so vanilla's
                             * stride distance (the view-bobbing amplitude) is computed from a zero velocity and stays
                             * flat. Re-derive it from the actual per-tick displacement (the same source as the limb
                             * animation) with vanilla's own easing. prevStrideDistance already holds last tick's value
                             * (snapshotted by the player tick), so only the current one is advanced — keeping the bob
                             * smooth between frames. */
                            float dx = (float) (player.getX() - player.prevX);
                            float dz = (float) (player.getZ() - player.prevZ);
                            float stride = grounded ? Math.min(0.1F, (float) Math.sqrt(dx * dx + dz * dz)) : 0F;

                            player.strideDistance = player.prevStrideDistance + (stride - player.prevStrideDistance) * 0.4F;

                            if (player instanceof ClientPlayerEntityAccessor accessor)
                            {
                                accessor.bbs$setIsSneakingPose(sneaking);
                            }

                            if (player instanceof ClientPlayerEntity playerEntity)
                            {
                                playerEntity.input.sneaking = sneaking;
                            }

                            player.fallDistance = replay.keyframes.fall.interpolate(replayTicks).floatValue();
                        }
                    }
                }
            }
        }
    }

    protected void updateEntityAndForm(IEntity entity, int tick)
    {
        entity.update();

        if (entity.getForm() != null)
        {
            entity.getForm().update(entity);
        }
    }

    protected void applyReplay(Character replay, int ticks, IEntity entity)
    {
        replay.keyframes.apply(ticks, entity);

        if (this.currentReplayById != null)
        {
            LookTrack.applyLiveLookAt(replay, this.currentReplayById, this.getTick(), entity, null);
        }
        else
        {
            LookTrack.applyLiveLookAt(replay, this.replays(), this.getTick(), entity, null);
        }

        replay.applyClientActions(ticks, entity, this.film);

        if (DamageActionClip.hasHurtAt(replay, ticks))
        {
            entity.setHurtTimer(Math.max(entity.getHurtTimer(), DamageActionClip.HURT_FLASH_TICKS));
        }
    }


    private static void copyEvaluatedState(IEntity from, IEntity to)
    {
        to.copy(from);
        to.setLeaningPitch(from.getLeaningPitch(1F));
        to.setRoll(from.getRoll());
        copyEquipment(from, to);
    }


    private static void copyEquipment(IEntity from, IEntity to)
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            ItemStack stack = from.getEquipmentStack(slot);

            if (stack != null)
            {
                to.setEquipmentStack(slot, stack);
            }
        }

        for (int s = 0; s < CharacterKeyframes.HOTBAR_SIZE; s++)
        {
            ItemStack stack = from.getHotbarStack(s);

            if (stack != null)
            {
                to.setHotbarStack(s, stack);
            }
        }
    }


    private static class TickEntry
    {
        public final Character replay;
        public final IEntity entity;
        public final int replayTicks;
        public final boolean resumedFromSkip;
        public StubEntity scratch;

        public TickEntry(Character replay, IEntity entity, int replayTicks, boolean resumedFromSkip)
        {
            this.replay = replay;
            this.entity = entity;
            this.replayTicks = replayTicks;
            this.resumedFromSkip = resumedFromSkip;
        }
    }

    public void startRenderFrame(float transition)
    {
        List<Character> replays = this.replays();

        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);
            IEntity entity = this.entities.get(replay.getId());

            if (entity == null || !this.canUpdate(i, replay, entity, UpdateMode.PROPERTIES))
            {
                continue;
            }

            float delta = this.getTransition(entity, transition);
            int tick = replay.getTick(this.getTick());

            if (PerfPolicy.shouldSkipFrame(this, replay, entity, tick))
            {
                this.skippedFrameEntities.add(entity);

                continue;
            }

            this.skippedFrameEntities.remove(entity);

            /* Apply property */
            Form form1 = entity.getForm();

            this.applyTracks(replay, form1, tick + delta, delta);

            /* The item use of this take, published for everything that draws
             * its body: the procedural animator poses the arms with it, and the
             * model form renderer makes the vanilla item predicates fire on the
             * held items (a drawn bow bends and shows its arrow) */
            LivingEntity user = ItemUsePose.livingOf(entity);
            ItemUsePose.Use use = CharacterItemUse.compute(replay, tick + delta, true, user);
            ItemUsePose.Use offUse = CharacterItemUse.compute(replay, tick + delta, false, user);

            ThirdPersonItemUse.set(ThirdPersonItemUse.keyOf(entity), use, offUse);

            Map<String, Integer> actors = this.getActors();

            if (actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null)
                {
                    Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                    ThirdPersonItemUse.set(anEntity, use, offUse);

                    if (anEntity instanceof ActorEntity actor)
                    {
                        this.applyTracks(replay, actor.getForm(), tick + delta, delta);
                    }
                    else if (anEntity instanceof PlayerEntity player)
                    {
                        /* The first person hand is vanilla's, and it asks the
                         * live player what it is using - the film has to say */
                        LivePlayerItemUse.apply(player, use, offUse);

                        Morph morph = Morph.getMorph(player);

                        if (morph != null)
                        {
                            this.applyTracks(replay, morph.getForm(), tick + delta, delta);
                        }

                        float subTick = replay.getTick(Math.max(0F, this.getTick() - 1F + delta));
                        float yawHead = this.interpolatePlayerYawHead(replay, entity, subTick, delta);
                        float yawBody = this.interpolatePlayerYawBody(replay, entity, subTick, delta);
                        float pitch = this.interpolatePlayerPitch(replay, entity, subTick, delta);

                        player.prevYaw = yawHead;
                        player.setYaw(yawHead);
                        player.prevHeadYaw = yawHead;
                        player.setHeadYaw(yawHead);
                        player.prevPitch = pitch;
                        player.setPitch(pitch);
                        player.prevBodyYaw = yawBody;
                        player.setBodyYaw(yawBody);
                    }
                }
            }
        }

        this.applyFollowCurves(replays, transition);
    }


    private void applyFollowCurves(List<Character> replays, float transition)
    {
        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);
            IEntity entity = this.entities.get(replay.getId());

            if (entity == null || this.skippedFrameEntities.contains(entity))
            {
                continue;
            }

            Form form = entity.getForm();

            if (form == null
                || !(replay.get(CurveForm.FOLLOW_ENABLED) instanceof ValueBoolean enabled) || !enabled.get()
                || !(replay.get(CurveForm.FOLLOW_TARGET) instanceof ValueInt targetValue))
            {
                continue;
            }

            float[] outOffset = new float[1];
            IEntity curveEntity = this.resolveCurveChain(replays, i, outOffset);

            if (curveEntity == null || curveEntity == entity || !(curveEntity.getForm() instanceof CurveForm curve))
            {
                continue;
            }

            float off = outOffset[0];

            Vector3f localPos = new Vector3f();
            Vector3f localTangent = new Vector3f();

            curve.arcPoint(off, localPos, localTangent);

            Matrix4f world = ProjectMatrices.getMatrixForRenderWithRotation(curveEntity, 0D, 0D, 0D, transition);
            Vector3f worldPos = world.transformPosition(new Vector3f(localPos));

            entity.setPosition(worldPos.x, worldPos.y, worldPos.z);
            entity.setPrevX(worldPos.x);
            entity.setPrevY(worldPos.y);
            entity.setPrevZ(worldPos.z);

            boolean align = !(replay.get(CurveForm.FOLLOW_ALIGN) instanceof ValueBoolean alignValue) || alignValue.get();

            if (!align)
            {
                continue;
            }

            Vector3f worldTangent = world.transformDirection(new Vector3f(localTangent));

            if (worldTangent.lengthSquared() < 1e-9F)
            {
                continue;
            }

            worldTangent.normalize();

            float yaw = (float) Math.toDegrees(Math.atan2(-worldTangent.x, worldTangent.z));

            entity.setBodyYaw(yaw);
            entity.setYaw(yaw);
            entity.setHeadYaw(yaw);
            entity.setPrevBodyYaw(yaw);
            entity.setPrevYaw(yaw);
            entity.setPrevHeadYaw(yaw);

            float pitch = (float) Math.asin(Math.max(-1F, Math.min(1F, -worldTangent.y)));
            float roll = (float) Math.toRadians(curve.rotationAt(off).z);

            form.transform.get().rotate.x = pitch;
            form.transform.get().rotate.z = roll;
        }
    }


    private IEntity resolveCurveChain(List<Character> replays, int replayIndex, float[] outOffset)
    {
        boolean[] visited = new boolean[replays.size()];
        int cur = replayIndex;
        float sumOffset = 0F;

        visited[cur] = true;

        while (true)
        {
            Character r = replays.get(cur);
            IEntity e = this.entities.get(r.getId());

            if (e == null || e.getForm() == null)
            {
                return null;
            }

            if (cur != replayIndex && e.getForm() instanceof CurveForm)
            {
                outOffset[0] = Math.max(0F, Math.min(1F, sumOffset));

                return e;
            }

            if (!(r.get(CurveForm.FOLLOW_ENABLED) instanceof ValueBoolean en) || !en.get()
                || !(r.get(CurveForm.FOLLOW_TARGET) instanceof ValueInt tv))
            {
                return null;
            }

            int next = tv.get();

            if (next < 0 || next >= replays.size() || visited[next])
            {
                return null;
            }

            if (e.getForm().get(CurveForm.FOLLOW_OFFSET) instanceof ValueFloat vf)
            {
                sumOffset += vf.get();
            }

            visited[next] = true;
            cur = next;
        }
    }


    private boolean hasLookAtTarget(Character replay)
    {
        BaseValue lookAt = replay.keyframes.get(LookTrack.TRACK_LOOK_AT);

        return lookAt instanceof KeyframeChannel<?> channel && !channel.isEmpty();
    }


    private float getLookDelta(Character replay, String channelId, float subTick)
    {
        BaseValue value = replay.keyframes.get(channelId);

        if (value instanceof KeyframeChannel<?> channel && !channel.isEmpty())
        {
            return ((Number) channel.interpolate(subTick)).floatValue();
        }

        return 0F;
    }


    private float interpolatePlayerYaw(Character replay, KeyframeChannel<Double> channel, float prevYaw, float yaw, float subTick, float delta)
    {
        if (this.hasLookAtTarget(replay))
        {
            return (float) Lerps.lerpYaw(prevYaw, yaw, delta);
        }

        float base = channel.isEmpty()
            ? (float) Lerps.lerpYaw(prevYaw, yaw, delta)
            : channel.interpolate(subTick).floatValue();

        return base + this.getLookDelta(replay, LookTrack.TRACK_LOOK_YAW, subTick);
    }


    private float interpolatePlayerYawHead(Character replay, IEntity entity, float subTick, float delta)
    {
        return this.interpolatePlayerYaw(replay, replay.keyframes.headYaw, entity.getPrevHeadYaw(), entity.getHeadYaw(), subTick, delta);
    }


    private float interpolatePlayerYawBody(Character replay, IEntity entity, float subTick, float delta)
    {
        return this.interpolatePlayerYaw(replay, replay.keyframes.bodyYaw, entity.getPrevBodyYaw(), entity.getBodyYaw(), subTick, delta);
    }


    private float interpolatePlayerPitch(Character replay, IEntity entity, float subTick, float delta)
    {
        if (this.hasLookAtTarget(replay))
        {
            return Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), delta);
        }

        float base = replay.keyframes.pitch.isEmpty()
            ? Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), delta)
            : replay.keyframes.pitch.interpolate(subTick).floatValue();

        return base + this.getLookDelta(replay, LookTrack.TRACK_LOOK_PITCH, subTick);
    }

    /**
     * Lay one replay's tracks over a form for this frame: the per-frame overrides the track kinds
     * leave behind are dropped first, so a track that was deleted (or whose keyframes ran out) stops
     * driving the form, and then every track applies itself.
     *
     * <p>This used to be two passes written side by side — {@code FormProperties.applyProperties}
     * for properties, bones and materials, and a second dispatcher here for the IK, pole, physics
     * and wind tracks. Both walked the same map and matched the same ids; the kinds now say what
     * they do themselves (see {@link TrackBehaviour}).</p>
     */
    protected void applyTracks(Character replay, Form root, float tick, float transition)
    {
        if (replay == null || root == null)
        {
            return;
        }

        TrackBehaviours.clearOverrides(root);

        replay.properties.apply(TrackContext.frame(root, transition, this.anchors), tick, 1F);
    }

    /**
     * Resolving an anchor is the one thing a track cannot do on its own: it means composing the bone
     * matrices of another replay's live entity, which only the controller has.
     */
    private Vector3f resolveAnchor(Anchor anchor, float transition)
    {
        return resolveAnchor(this.entities, anchor, transition);
    }

    /**
     * The same resolution over any set of entities — the live ones above, or a headless sample's
     * (see {@link IKBake}). The position comes back in a shared holder, good until the next call.
     */
    public static Vector3f resolveAnchor(Map<String, IEntity> entities, Anchor anchor, float transition)
    {
        if (entities.get(anchor.replay) == null)
        {
            return null;
        }

        Pair<Matrix4f, Float> matrix = ProjectMatrices.getTotalMatrix(entities, anchor, IDENTITY, 0D, 0D, 0D, transition, 0, true);

        return (matrix.a != null ? matrix.a : IDENTITY).getTranslation(TEMP_VECTOR);
    }

    /**
     * The matrix-cache key of a bone path: the {@code pose.bones.} namespace drops out, leaving the
     * owning form's path and the bone ({@code 0/1/pose.bones.head} &rarr; {@code 0/1/head}), which is
     * how {@link MatrixCache} keys its entries. A path that is not a bone track passes through.
     */
    public float getRenderTransition(IEntity entity, float transition)
    {
        return this.getTransition(entity, transition);
    }


    protected float getTransition(IEntity entity, float transition)
    {
        return this.paused ? 0F : transition;
    }

    protected boolean canUpdate(int i, Character replay, IEntity entity, UpdateMode updateMode)
    {
        if (this.paused && (updateMode == UpdateMode.UPDATE))
        {
            return false;
        }

        return i != this.exception;
    }

    /**
     * Whether this replay must keep its full evaluation budget: a scene can drive a replay from
     * something other than its keyframes (the editor's controlled actor, a live recording), and a
     * skipped tick would drop that input instead of merely freezing a distant pose.
     */
    public boolean protectsFromEvaluationBudget(Character replay, IEntity entity)
    {
        return false;
    }

    /**
     * Half-extent of the box a replay is culled by, around its entity. Deliberately generous:
     * a form reaches past its hitbox (trails, particles, scaled models), and a box this large
     * still culls everything a big set keeps far outside the shot.
     */
    private static final double CULL_RADIUS = 32D;

    public void render(WorldRenderContext context)
    {
        boolean captureDepth = !BBSRendering.isIrisShadowPass()
            && !BBSRendering.isRenderingOffscreen()
            && PovHandRenderer.shouldCaptureDepth(context.tickCounter().getTickDelta(false));

        if (captureDepth)
        {
            PovHandDepthManager.captureWorldDepth();
        }

        RenderSystem.enableDepthTest();

        BBSProfiler.begin(BBSProfiler.Timer.WORLD_FORMS);

        List<Character> replays = this.replays();
        Frustum frustum = BBSSettings.frustumCulling.get() && !BBSRendering.isIrisShadowPass() ? context.frustum() : null;

        LodEngine.prepareFrame(this, context);

        try
        {
            for (int i = 0; i < replays.size(); i++)
            {
                Character replay = replays.get(i);
                IEntity entity = this.entities.get(replay.getId());

                if (entity == null || !this.canUpdate(i, replay, entity, UpdateMode.RENDER))
                {
                    continue;
                }

                /* Claimed before culling, not inside the draw: the film and the world cull by
                 * different boxes, and an actor this film skipped would otherwise be picked back up
                 * by the vanilla renderer and drawn at its networked position. */
                if (!this.claimActor(replay, entity))
                {
                    continue;
                }

                if (frustum != null && this.isCulled(frustum, replay, entity))
                {
                    continue;
                }

                Form form = entity.getForm();

                if (!BBSRendering.isIrisShadowPass()
                    && form != null
                    && !replay.processCpu.get()
                    && !this.protectsFromEvaluationBudget(replay, entity)
                    && LodEngine.isCulledForRender(form))
                {
                    continue;
                }

                this.currentRenderIndex = i;

                try
                {
                    this.renderEntity(context, replay, entity);
                }
                finally
                {
                    this.currentRenderIndex = -1;
                }
            }
        }
        finally
        {
            LodEngine.finishFrame();
        }

        if (captureDepth)
        {
            PovHandDepthManager.captureReplayDepth();
        }

        BBSProfiler.end(BBSProfiler.Timer.WORLD_FORMS);

        /* Outside the timer: what an addon draws is the addon's cost, not the forms'. */
        ProjectEvents.RENDER_AFTER.invoker().onFilmRender(this, context);
    }

    /**
     * Whether the replay's generous surroundings are entirely off screen. An anchored form
     * stands wherever its target does, not at its entity, so it is never culled by the entity's
     * position; culling a replay others hang off is fine — anchors read its matrices through
     * the pose pipeline, not through its draw.
     */
    private boolean isCulled(Frustum frustum, Character replay, IEntity entity)
    {
        Form form = entity.getForm();

        if (form == null || form.anchor.get().hasTarget())
        {
            return false;
        }

        Vector3d pos = new Vector3d(entity.getX(), entity.getY(), entity.getZ());

        if (replay != null)
        {
            replay.applyRelativeOrigin(pos);
        }

        double radius = computeCullingRadius(form);

        return !frustum.isVisible(new Box(
            pos.x - radius, pos.y - radius, pos.z - radius,
            pos.x + radius, pos.y + radius, pos.z + radius
        ));
    }


    public static double computeCullingRadius(Form form)
    {
        return computeCullingRadius(form, 0);
    }


    private static double computeCullingRadius(Form form, int depth)
    {
        double baseExtent = CULL_RADIUS;

        if (form == null || depth > 8)
        {
            return baseExtent;
        }

        if (form instanceof StructureForm || form instanceof DestructionBoxForm)
        {
            baseExtent = Math.max(baseExtent, 64D);
        }
        else if (form instanceof BillboardForm)
        {
            baseExtent = Math.max(baseExtent, 48D);
        }

        double maxScale = computeMaxTransformScale(form);
        double offset = computeTransformOffset(form);
        double radius = baseExtent * maxScale + offset;

        if (form.illusion.get().enabled && form.illusion.get().count > 0)
        {
            radius = Math.max(radius, (form.illusion.get().spread + 8D) * maxScale + offset);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            double partOffset = part.transform.get().translate.length();
            double childRadius = part.getForm() != null ? computeCullingRadius(part.getForm(), depth + 1) : 0D;

            radius = Math.max(radius, offset + (partOffset + childRadius) * maxScale);
        }

        return radius;
    }


    private static double computeMaxTransformScale(Form form)
    {
        double scale = maxAxisScale(form.transform.get()) * maxAxisScale(form.transformOverlay.get());

        for (ValueTransform extra : form.additionalTransforms)
        {
            Transform t = extra.get();

            if (t != null)
            {
                scale *= maxAxisScale(t);
            }
        }

        return Math.max(1D, scale);
    }


    private static double maxAxisScale(Transform t)
    {
        if (t == null)
        {
            return 1D;
        }

        double sx = Math.abs(t.scale.x);
        double sy = Math.abs(t.scale.y);
        double sz = Math.abs(t.scale.z);

        return Math.max(1D, Math.max(sx, Math.max(sy, sz)));
    }


    private static double computeTransformOffset(Form form)
    {
        double offset = form.transform.get().translate.length() + form.transformOverlay.get().translate.length();

        for (ValueTransform extra : form.additionalTransforms)
        {
            Transform t = extra.get();

            if (t != null)
            {
                offset += t.translate.length();
            }
        }

        return offset;
    }

    /**
     * Take responsibility for drawing this replay's actor body, so the entity renderer leaves it
     * alone. The actor flag gives a replay a body in the world &mdash; collisions, blows, pressure
     * plates &mdash; it does not change how the replay is drawn. Drawn from the keyframes like
     * every other replay, it moves without riding the network, and it keeps what belongs to a
     * replay rather than to an entity: its shadow, its relative origin, its onion skin, its tag.
     *
     * <p>What the shell is being put through travels the other way, because the shell is the thing
     * blows land on and the body drawn over it is the thing anyone looks at: the flash of a hit and
     * the 20 ticks of falling over went to a body nobody was watching, so hitting an actor did
     * nothing visible and killing one left the keyframed body standing.</p>
     *
     * @return whether there is still a body to draw. A shell that finished falling is taken out of
     *         the world, and the film lets its body go with it - the way a death looked when vanilla
     *         drew actors. A shell simply not here (never spawned, out of tracking range) is not a
     *         death, and the keyframes are the whole reason the film draws the body itself.
     */
    private boolean claimActor(Character replay, IEntity entity)
    {
        if (!replay.actor.get())
        {
            return true;
        }

        Map<String, Integer> actors = this.getActors();
        Integer entityId = actors == null ? null : actors.get(replay.getId());

        if (entityId != null)
        {
            BBSModClient.getFilms().markActorDrawn(entityId);

            if (MinecraftClient.getInstance().world.getEntityById(entityId) instanceof ActorEntity actor)
            {
                /* The higher of the recorded flash and the one being taken right now, so a replay
                 * that carries a damage track keeps it while its shell can still be hit. Read from
                 * the track rather than from the body, which holds the answer of the frame before:
                 * a paused editor stops refreshing it, and comparing against it would have latched
                 * the first blow on forever. */
                int recorded = replay.keyframes.damage.interpolate(replay.getTick(this.getTick())).intValue();

                entity.setHurtTimer(Math.max(recorded, actor.hurtTime));

                /* Taken as it stands, which is also what puts a body back on its feet: the actor
                 * spawned by the next restart is alive and counts zero. */
                entity.setDeathTime(actor.deathTime);

                return true;
            }
        }

        return entity.getDeathTime() <= 0;
    }

    protected void renderEntity(WorldRenderContext context, Character replay, IEntity entity)
    {
        ProjectControllerContext filmContext = getFilmControllerContext(context, replay, entity);

        filmContext.transition = getTransition(entity, context.tickCounter().getTickDelta(false));

        int baseTick = replay.getTick(this.getTick());
        float delta = this.getTransition(entity, context.tickCounter().getTickDelta(false));
        int index = this.currentRenderIndex >= 0 ? this.currentRenderIndex : (this.film != null ? this.film.replays.getList().indexOf(replay) : -1);

        /* Catch up FormProperties and item-use state if LodEngine un-culled this entity after startRenderFrame ran. */
        if (!LodEngine.isCulledForRender(entity.getForm()) && this.skippedFrameEntities.remove(entity))
        {
            this.applyTracks(replay, entity.getForm(), baseTick + delta, delta);

            LivingEntity user = ItemUsePose.livingOf(entity);
            ItemUsePose.Use use = CharacterItemUse.compute(replay, baseTick + delta, true, user);
            ItemUsePose.Use offUse = CharacterItemUse.compute(replay, baseTick + delta, false, user);

            ThirdPersonItemUse.set(ThirdPersonItemUse.keyOf(entity), use, offUse);
        }

        SmearCharacterState.begin(replay, entity, baseTick, delta, index);
        ImpactSilhouette.setCurrentReplayIndex(index);

        try
        {
            ProjectEntityRenderer.renderEntity(filmContext);
        }
        finally
        {
            ImpactSilhouette.setCurrentReplayIndex(-1);
            SmearCharacterState.end();
        }
    }

    protected ProjectControllerContext getFilmControllerContext(WorldRenderContext context, Character replay, IEntity entity)
    {
        return ProjectControllerContext.instance
            .setup(this.entities, entity, replay, context)
            .shadow(replay.shadow.get(), replay.shadowSize.get())
            .nameTag(replay.nameTag.get())
            .relative(replay.relative.get());
    }

    public void shutdown()
    {
        ProjectEvents.SHUTDOWN.invoker().onFilmShutdown(this);

        /* A live morphed player outlives the film - without this its bow would
         * stay drawn forever after the playback stops */
        ThirdPersonItemUse.clear();
        ItemUseEffects.clear();
        LivePlayerItemUse.clear();
        BreakBlockActionClip.clearClientBreaks(MinecraftClient.getInstance().world);
        this.skippedTickEntities.clear();
        this.skippedFrameEntities.clear();
    }

    public static enum UpdateMode
    {
        UPDATE, RENDER, PROPERTIES;
    }
}
