package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.Objects;

/**
 * Keyframeable target and blend state for non-destructive replay look-at orientation.
 */
public class LookAtTarget implements IMapSerializable
{
    public String replay = "";
    public double weight = 1D;
    public boolean pitch = true;

    public LookAtTarget previous;
    public float blend;


    public LookAtTarget()
    {}


    public LookAtTarget(String replay, double weight, boolean pitch)
    {
        this.replay = replay == null ? "" : replay;
        this.weight = MathUtils.clamp(weight, 0D, 1D);
        this.pitch = pitch;
    }


    public boolean hasTarget()
    {
        return this.replay != null && !this.replay.isEmpty();
    }


    public boolean hasSameTarget(LookAtTarget other)
    {
        return other != null && Objects.equals(this.replay, other.replay);
    }


    public LookAtTarget copy()
    {
        return new LookAtTarget(this.replay, this.weight, this.pitch);
    }


    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof LookAtTarget other)
        {
            return Objects.equals(this.replay, other.replay)
                && Double.compare(this.weight, other.weight) == 0
                && this.pitch == other.pitch;
        }

        return false;
    }


    @Override
    public int hashCode()
    {
        return Objects.hash(this.replay, this.weight, this.pitch);
    }


    @Override
    public void fromData(MapType data)
    {
        this.replay = data.getString("replay");
        this.weight = data.has("weight") ? MathUtils.clamp(data.getDouble("weight"), 0D, 1D) : 1D;
        this.pitch = !data.has("pitch") || data.getBool("pitch");
    }


    @Override
    public void toData(MapType data)
    {
        data.putString("replay", this.replay == null ? "" : this.replay);
        data.putDouble("weight", this.weight);
        data.putBool("pitch", this.pitch);
    }
}
