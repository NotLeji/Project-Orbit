package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class DamageActionClip extends ActionClip
{
    public static final int HURT_FLASH_TICKS = 10;

    public final ValueFloat damage = new ValueFloat("damage", 1F);
    public final ValueBoolean fatal = new ValueBoolean("fatal", false);
    public final ValueBoolean critical = new ValueBoolean("critical", false);

    public static boolean isFatalDamage(float amount, float health, float absorption, boolean bypassesInvulnerability)
    {
        return bypassesInvulnerability || amount >= health + absorption;
    }

    /**
     * Returns whether {@code replay} has an active damage flash window covering {@code exactTick}.
     */
    public static boolean hasHurtAt(Replay replay, float exactTick)
    {
        if (replay == null)
        {
            return false;
        }

        return hasHurtAt(replay.actions, replay.looping.get(), exactTick);
    }


    /**
     * Returns whether {@code actions} has an active damage flash window covering {@code exactTick}.
     */
    public static boolean hasHurtAt(Clips actions, int looping, float exactTick)
    {
        if (actions == null)
        {
            return false;
        }

        float wrapped = looping > 0 ? exactTick % looping : exactTick;

        if (wrapped < 0F && looping > 0)
        {
            wrapped += looping;
        }

        for (Clip clip : actions.get())
        {
            if (clip instanceof DamageActionClip damageClip && damageClip.enabled.get() && damageClip.damage.get() > 0F)
            {
                float start = damageClip.tick.get();

                if (wrapped >= start && wrapped < start + HURT_FLASH_TICKS)
                {
                    return true;
                }
            }
        }

        return false;
    }

    public DamageActionClip()
    {
        super();

        this.add(this.damage);
        this.add(this.fatal);
        this.add(this.critical);
    }

    @Override
    public boolean isClient()
    {
        return true;
    }

    /**
     * The client-side half of the hit: the red hurt flash and the sound, without the server's
     * damage bookkeeping — a replay is not a player, so nothing else can play them.
     */
    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        if (entity == null || this.damage.get() <= 0F)
        {
            return;
        }

        entity.setHurtTimer(HURT_FLASH_TICKS);

        /* Server ActorEntity playback already broadcasts player hurt/death sounds once per damage call. */
        if (entity instanceof MCEntity || (replay != null && replay.actor.get() && !replay.fp.get()))
        {
            return;
        }

        if (entity.getWorld() != null && entity.getWorld().isClient())
        {
            SoundEvent sound = this.fatal.get() ? SoundEvents.ENTITY_PLAYER_DEATH : SoundEvents.ENTITY_PLAYER_HURT;

            entity.getWorld().playSound(
                entity.getX(), entity.getY(), entity.getZ(),
                sound,
                SoundCategory.PLAYERS,
                1F, 1F, false
            );

            if (this.critical.get())
            {
                entity.getWorld().playSound(
                    entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
                    SoundCategory.PLAYERS,
                    1F, 1F, false
                );
            }
        }
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        float damage = this.damage.get();

        if (damage <= 0F || actor == null || !actor.isAlive())
        {
            return;
        }

        /* Skip redundant non-fatal damage when AttackActionClip already hit this actor on the same tick. */
        if (!this.fatal.get() && actor.timeUntilRegen > HURT_FLASH_TICKS)
        {
            return;
        }

        this.applyPositionRotation(player, replay, tick);

        boolean hit = this.fatal.get()
            ? actor.damage(player.getWorld().getDamageSources().genericKill(), Float.MAX_VALUE)
            : actor.damage(player.getWorld().getDamageSources().mobAttack(player), damage);

        if (hit && this.critical.get())
        {
            player.getWorld().playSound(
                null,
                actor.getX(), actor.getY(), actor.getZ(),
                SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
                SoundCategory.PLAYERS,
                1F, 1F
            );

            if (player.getWorld() instanceof ServerWorld serverWorld)
            {
                serverWorld.getChunkManager().sendToNearbyPlayers(actor, new EntityAnimationS2CPacket(actor, EntityAnimationS2CPacket.CRIT));
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new DamageActionClip();
    }
}