package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class DamageActionClip extends ActionClip
{
    public final ValueFloat damage = new ValueFloat("damage", 1F);
    public final ValueBoolean fatal = new ValueBoolean("fatal", false);

    public static boolean isFatalDamage(float amount, float health, float absorption, boolean bypassesInvulnerability)
    {
        return bypassesInvulnerability || amount >= health + absorption;
    }

    public DamageActionClip()
    {
        super();

        this.add(this.damage);
        this.add(this.fatal);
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

        entity.setHurtTimer(10);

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
        }
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        float damage = this.damage.get();

        if (damage <= 0F)
        {
            return;
        }

        this.applyPositionRotation(player, replay, tick);

        if (actor != null)
        {
            if (this.fatal.get())
            {
                actor.damage(player.getWorld().getDamageSources().genericKill(), Float.MAX_VALUE);
            }
            else
            {
                actor.damage(player.getWorld().getDamageSources().mobAttack(player), damage);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new DamageActionClip();
    }
}