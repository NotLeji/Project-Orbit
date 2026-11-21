package mchorse.bbs_mod.film;

/**
 * Tracks a replay's live server {@code ActorEntity} combat and death state on the client so
 * first-person POV HUDs, camera tilt, hands, and death screens react when the actor takes hits
 * or dies — even after vanilla removes the dead body from the world.
 */
public class LiveActorState
{
    public int actorEntityId = -1;
    public boolean hasActor;
    public float health = 20F;
    public float maxHealth = 20F;
    public float absorption;
    public int previousHealth = 20;
    public int lastDamageTick = -1000;
    public int hurtTime;
    public int maxHurtTime = 10;
    public float damageTiltYaw;
    public int deathTime;
    public boolean dead;
    public int deathTick = -1;
    public String deathMessage = "";


    /**
     * Synchronizes live state from an active world {@code ActorEntity} snapshot at {@code filmTick}.
     */
    public void updateFromActor(
        int entityId,
        int filmTick,
        float health,
        float maxHealth,
        float absorption,
        int hurtTime,
        int maxHurtTime,
        float damageTiltYaw,
        int deathTime,
        boolean isDead,
        String deathMessage
    )
    {
        boolean respawned = this.actorEntityId != entityId;

        if (respawned)
        {
            this.actorEntityId = entityId;
            this.dead = false;
            this.deathTick = -1;
            this.deathTime = 0;
            this.deathMessage = "";
            this.lastDamageTick = -1000;
            this.previousHealth = Math.max(0, Math.round(health));
        }
        else if (!isDead && health > 0F)
        {
            this.dead = false;
            this.deathTick = -1;
            this.deathTime = 0;
        }

        int prevRounded = Math.round(this.health);
        int nextRounded = Math.round(health);

        if (!respawned && nextRounded < prevRounded)
        {
            this.previousHealth = prevRounded;
            this.lastDamageTick = filmTick;
        }

        this.hasActor = true;
        this.maxHealth = Math.max(1F, maxHealth);
        this.absorption = Math.max(0F, absorption);
        this.hurtTime = Math.max(0, hurtTime);
        this.maxHurtTime = Math.max(1, maxHurtTime);
        this.damageTiltYaw = damageTiltYaw;

        if (isDead || health <= 0F)
        {
            if (!this.dead || this.deathTick < 0)
            {
                this.deathTick = filmTick;
            }

            this.dead = true;
            this.health = 0F;
            this.deathTime = Math.max(this.deathTime, Math.max(1, deathTime));

            if (deathMessage != null && !deathMessage.isEmpty())
            {
                this.deathMessage = deathMessage;
            }
        }
        else
        {
            this.health = health;
            this.deathTime = Math.max(0, deathTime);

            if (deathMessage != null && !deathMessage.isEmpty())
            {
                this.deathMessage = deathMessage;
            }
        }
    }


    /**
     * Advances death animation after vanilla removes a killed {@code ActorEntity}, or clears
     * death if the playhead scrubbed backward before {@link #deathTick}.
     */
    public void tickAfterRemoval(int filmTick)
    {
        if (!this.dead || this.deathTick < 0)
        {
            return;
        }

        if (filmTick < this.deathTick)
        {
            this.dead = false;
            this.deathTick = -1;
            this.deathTime = 0;
            this.hurtTime = 0;

            return;
        }

        this.dead = true;
        this.health = 0F;
        this.deathTime = Math.min(20, Math.max(this.deathTime, filmTick - this.deathTick));
        this.hurtTime = Math.max(0, this.hurtTime - 1);
    }


    /**
     * Returns whether this actor is dead at or after {@code filmTick}.
     */
    public boolean isDeadAt(float filmTick)
    {
        return this.dead && this.deathTick >= 0 && filmTick >= this.deathTick;
    }


    /**
     * Returns ticks elapsed since death began, or {@code 0} while alive.
     */
    public int getDeathAge(float filmTick)
    {
        if (!this.isDeadAt(filmTick))
        {
            return 0;
        }

        return Math.max(this.deathTime, (int) Math.floor(filmTick) - this.deathTick);
    }


    /**
     * Returns whether the 20-tick vanilla damage heart-blink cycle is currently in its lit phase.
     */
    public boolean isHeartFlashing(int filmTick)
    {
        int age = filmTick - this.lastDamageTick;

        return this.lastDamageTick >= 0 && age >= 0 && age < 20 && (age / 3) % 2 == 0;
    }
}
