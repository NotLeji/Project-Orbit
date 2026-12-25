package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Optional;

public class AttackActionClip extends ActionClip
{
    public static final double ACTOR_HIT_MARGIN = 0.35D;

    private static final ThreadLocal<Boolean> RECORDING_CRIT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public final ValueFloat damage = new ValueFloat("damage", 0F);
    public final ValueBoolean critical = new ValueBoolean("critical", false);

    public static void setRecordingCrit(boolean value)
    {
        RECORDING_CRIT.set(value);
    }

    public static boolean isRecordingCrit()
    {
        return Boolean.TRUE.equals(RECORDING_CRIT.get());
    }

    public static void clearRecordingCrit()
    {
        RECORDING_CRIT.remove();
    }


    public static AttackActionClip createRecorded(float amount)
    {
        AttackActionClip clip = new AttackActionClip();

        clip.damage.set(amount);
        clip.critical.set(isRecordingCrit());

        return clip;
    }

    public static boolean evaluateVanillaCrit(float cooldownProgress, float fallDistance, boolean onGround, boolean climbing, boolean touchingWater, boolean blind, boolean hasVehicle, boolean targetLiving, boolean sprinting)
    {
        return cooldownProgress > 0.9F
            && fallDistance > 0F
            && !onGround
            && !climbing
            && !touchingWater
            && !blind
            && !hasVehicle
            && targetLiving
            && !sprinting;
    }


    /**
     * Returns the squared distance from {@code origin} to the ray hit on {@code targetBox} expanded by {@code margin},
     * or {@code -1D} if the ray misses or lands beyond {@code maxDistanceSq}.
     */
    public static double raycastExpandedBox(Box targetBox, Vec3d origin, Vec3d end, double maxDistanceSq, double margin)
    {
        if (targetBox == null || origin == null || end == null)
        {
            return -1D;
        }

        Box expanded = targetBox.expand(margin);

        if (expanded.contains(origin))
        {
            return 0D;
        }

        Optional<Vec3d> hit = expanded.raycast(origin, end);

        if (hit.isEmpty())
        {
            return -1D;
        }

        double distSq = origin.squaredDistanceTo(hit.get());

        return distSq <= maxDistanceSq ? distSq : -1D;
    }


    private static Entity findForgivingActorHit(Entity shooter, Vec3d origin, Vec3d end, Box searchBox, double maxDistanceSq, double margin)
    {
        if (shooter == null || shooter.getWorld() == null)
        {
            return null;
        }

        List<Entity> candidates = shooter.getWorld().getOtherEntities(
            shooter,
            searchBox,
            (entity) -> entity instanceof ActorEntity && !entity.isSpectator() && entity.canHit()
        );
        Entity best = null;
        double bestDistSq = maxDistanceSq;

        for (Entity candidate : candidates)
        {
            double distSq = raycastExpandedBox(candidate.getBoundingBox(), origin, end, bestDistSq, margin);

            if (distSq >= 0D)
            {
                best = candidate;
                bestDistSq = distSq;
            }
        }

        return best;
    }

    public AttackActionClip()
    {
        super();

        this.add(this.damage);
        this.add(this.critical);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Project film, Character replay, int tick)
    {
        float damage = this.damage.get();

        if (damage <= 0F)
        {
            return;
        }

        this.applyPositionRotation(player, replay, tick);

        double distance = 6D;
        HitResult blockHit = player.raycast(distance, 1F, false);
        Vec3d origin = player.getCameraPosVec(1F);
        Vec3d rotation = player.getRotationVec(1F);
        Vec3d direction = origin.add(rotation.x * distance, rotation.y * distance, rotation.z * distance);

        double newDistance = blockHit != null ? blockHit.getPos().squaredDistanceTo(origin) : distance * distance;
        Box box = player.getBoundingBox().stretch(rotation.multiply(distance)).expand(1, 1, 1);
        Entity shooter = actor == null ? player : actor;
        EntityHitResult enittyHit = ProjectileUtil.raycast(shooter, origin, direction, box, entity -> !entity.isSpectator() && entity.canHit(), newDistance);
        Entity target = enittyHit != null ? enittyHit.getEntity() : findForgivingActorHit(shooter, origin, direction, box, newDistance, ACTOR_HIT_MARGIN);

        if (target != null)
        {
            LivingEntity attacker = actor != null ? actor : player;
            boolean crit = this.critical.get();
            boolean hit;

            setRecordingCrit(crit);
            player.setActorName(ActionPlayer.resolveActorName(replay));

            try
            {
                hit = target.damage(player.getWorld().getDamageSources().mobAttack(attacker), damage);
            }
            finally
            {
                player.setActorName("");
                clearRecordingCrit();
            }

            if (hit && crit)
            {
                player.getWorld().playSound(
                    null,
                    target.getX(), target.getY(), target.getZ(),
                    SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
                    SoundCategory.PLAYERS,
                    1F, 1F
                );

                if (player.getWorld() instanceof ServerWorld serverWorld)
                {
                    serverWorld.getChunkManager().sendToNearbyPlayers(target, new EntityAnimationS2CPacket(target, EntityAnimationS2CPacket.CRIT));
                }
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new AttackActionClip();
    }
}