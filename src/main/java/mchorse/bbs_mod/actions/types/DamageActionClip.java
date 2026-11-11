package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.entity.LivingEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

public class DamageActionClip extends ActionClip
{
    public final ValueFloat damage = new ValueFloat("damage", 1F);

    public DamageActionClip()
    {
        super();

        this.add(this.damage);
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

        if (entity.getWorld() != null && entity.getWorld().isClient())
        {
            entity.getWorld().playSound(
                entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.ENTITY_PLAYER_HURT,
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
            actor.damage(player.getWorld().getDamageSources().mobAttack(player), damage);
        }
    }

    @Override
    protected Clip create()
    {
        return new DamageActionClip();
    }
}