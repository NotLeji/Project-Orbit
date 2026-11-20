package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.data.types.MapType;

import java.util.Objects;

/**
 * Serializable status effect snapshot used inside {@link StatusEffectsPovActionClip}.
 */
public class StatusEffectEntry
{
    public String effectId = "minecraft:speed";
    public int amplifier;
    public int durationTicks = 200;
    public boolean ambient;
    public boolean showIcon = true;
    public boolean showParticles = true;


    public static StatusEffectEntry fromData(MapType map)
    {
        StatusEffectEntry entry = new StatusEffectEntry();

        if (map == null)
        {
            return entry;
        }

        entry.effectId = map.has("id") ? map.getString("id") : "minecraft:speed";
        entry.amplifier = map.getInt("amplifier");
        entry.durationTicks = map.has("duration") ? map.getInt("duration") : 200;
        entry.ambient = map.getBool("ambient");
        entry.showIcon = !map.has("show_icon") || map.getBool("show_icon");
        entry.showParticles = !map.has("show_particles") || map.getBool("show_particles");

        return entry;
    }


    public StatusEffectEntry()
    {}


    public StatusEffectEntry(String effectId, int amplifier, int durationTicks, boolean ambient, boolean showIcon, boolean showParticles)
    {
        this.effectId = effectId == null ? "minecraft:speed" : effectId;
        this.amplifier = Math.max(0, amplifier);
        this.durationTicks = durationTicks;
        this.ambient = ambient;
        this.showIcon = showIcon;
        this.showParticles = showParticles;
    }


    public MapType toData()
    {
        MapType map = new MapType();

        map.putString("id", this.effectId);
        map.putInt("amplifier", this.amplifier);
        map.putInt("duration", this.durationTicks);
        map.putBool("ambient", this.ambient);
        map.putBool("show_icon", this.showIcon);
        map.putBool("show_particles", this.showParticles);

        return map;
    }


    public StatusEffectEntry copy()
    {
        return new StatusEffectEntry(this.effectId, this.amplifier, this.durationTicks, this.ambient, this.showIcon, this.showParticles);
    }


    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof StatusEffectEntry other))
        {
            return false;
        }

        return this.amplifier == other.amplifier
            && this.durationTicks == other.durationTicks
            && this.ambient == other.ambient
            && this.showIcon == other.showIcon
            && this.showParticles == other.showParticles
            && Objects.equals(this.effectId, other.effectId);
    }


    @Override
    public int hashCode()
    {
        return Objects.hash(this.effectId, this.amplifier, this.durationTicks, this.ambient, this.showIcon, this.showParticles);
    }
}
