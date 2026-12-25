package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

public class BreakBlockActionClip extends BlockActionClip
{
    private static final Map<Integer, BlockPos> ACTIVE_CLIENT_BREAKS = new HashMap<>();
    private static final Set<Integer> TOUCHED_CLIENT_BREAKS = new HashSet<>();

    public final ValueInt progress = new ValueInt("progress", 0);


    public BreakBlockActionClip()
    {
        super();

        this.add(this.progress);
    }


    public static int computeBreakerId(int replayIndex, int x, int y, int z)
    {
        int hash = (replayIndex * 31) ^ (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);

        return -1000 - (hash & 0x0FFFFFFF);
    }


    public static int clampProgress(int progress)
    {
        if (progress < 0)
        {
            return -1;
        }

        if (progress > 9)
        {
            return 9;
        }

        return progress;
    }


    public static void beginClientBreakFrame()
    {
        TOUCHED_CLIENT_BREAKS.clear();
    }


    public static void endClientBreakFrame(World world)
    {
        if (ACTIVE_CLIENT_BREAKS.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<Integer, BlockPos>> iterator = ACTIVE_CLIENT_BREAKS.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Integer, BlockPos> entry = iterator.next();

            if (!TOUCHED_CLIENT_BREAKS.contains(entry.getKey()))
            {
                if (world != null)
                {
                    world.setBlockBreakingInfo(entry.getKey(), entry.getValue(), -1);
                }

                iterator.remove();
            }
        }
    }


    public static void clearClientBreaks(World world)
    {
        if (world != null)
        {
            for (Map.Entry<Integer, BlockPos> entry : ACTIVE_CLIENT_BREAKS.entrySet())
            {
                world.setBlockBreakingInfo(entry.getKey(), entry.getValue(), -1);
            }
        }

        ACTIVE_CLIENT_BREAKS.clear();
        TOUCHED_CLIENT_BREAKS.clear();
    }


    @Override
    public boolean isClient()
    {
        return true;
    }


    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Project film, Character replay, int tick)
    {
        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());
        int replayIndex = film != null && replay != null ? Math.max(0, film.replays.getList().indexOf(replay)) : 0;
        int breakerId = computeBreakerId(replayIndex, pos.getX(), pos.getY(), pos.getZ());

        player.getWorld().setBlockBreakingInfo(breakerId, pos, clampProgress(this.progress.get()));
    }


    @Override
    public void applyClientRange(IEntity entity, Project film, Character replay, int tick)
    {
        if (entity == null || entity.getWorld() == null || !entity.getWorld().isClient())
        {
            return;
        }

        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());
        int replayIndex = film != null && replay != null ? Math.max(0, film.replays.getList().indexOf(replay)) : 0;
        int breakerId = computeBreakerId(replayIndex, pos.getX(), pos.getY(), pos.getZ());
        int stage = clampProgress(this.progress.get());

        entity.getWorld().setBlockBreakingInfo(breakerId, pos, stage);

        if (stage >= 0)
        {
            ACTIVE_CLIENT_BREAKS.put(breakerId, pos);
            TOUCHED_CLIENT_BREAKS.add(breakerId);
        }
        else
        {
            ACTIVE_CLIENT_BREAKS.remove(breakerId);
        }
    }


    @Override
    protected Clip create()
    {
        return new BreakBlockActionClip();
    }
}
