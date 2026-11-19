package mchorse.bbs_mod.lezylight.shadow;

import java.util.HashMap;
import java.util.Map;

/**
 * Contiguous tile allocator and LRU eviction tracker for {@link ShadowAtlas}.
 */
final class ShadowTileAllocator
{
    private final Map<Long, Integer> leases = new HashMap<>();

    private long[] owner = new long[0];
    private int[] lastUsed = new int[0];
    private int tileCount;
    private int frame;
    private boolean lastLeaseExisting;


    void advanceFrame()
    {
        this.frame++;
    }


    boolean lastLeaseWasExisting()
    {
        return this.lastLeaseExisting;
    }


    void ensureCapacity(int count)
    {
        this.tileCount = count;

        if (this.owner.length < count)
        {
            this.owner = new long[count];
            this.lastUsed = new int[count];
        }
    }


    void clearOwners()
    {
        for (int i = 0; i < this.tileCount; i++)
        {
            this.owner[i] = Long.MIN_VALUE;
        }
    }


    void reset()
    {
        this.leases.clear();
        this.owner = new long[0];
        this.lastUsed = new int[0];
        this.tileCount = 0;
    }


    int lease(long lightId, int count, int staleFrames)
    {
        this.lastLeaseExisting = false;

        Integer existing = this.leases.get(lightId);

        if (existing != null)
        {
            boolean ownsAll = existing + count <= this.tileCount;

            if (ownsAll)
            {
                for (int i = existing; i < existing + count; i++)
                {
                    if (this.owner[i] != lightId)
                    {
                        ownsAll = false;

                        break;
                    }
                }
            }

            if (ownsAll)
            {
                this.touch(existing, count);
                this.lastLeaseExisting = true;

                return existing;
            }

            this.release(lightId);
        }

        int start = this.findRun(count, false, staleFrames);

        if (start < 0)
        {
            start = this.findRun(count, true, staleFrames);
        }

        if (start < 0)
        {
            return -1;
        }

        for (int i = start; i < start + count; i++)
        {
            long previous = this.owner[i];

            if (previous != Long.MIN_VALUE)
            {
                this.leases.remove(previous);
            }

            this.owner[i] = lightId;
            this.lastUsed[i] = this.frame;
        }

        this.leases.put(lightId, start);

        return start;
    }


    void release(long lightId)
    {
        Integer start = this.leases.remove(lightId);

        if (start == null)
        {
            return;
        }

        for (int i = 0; i < this.tileCount; i++)
        {
            if (this.owner[i] == lightId)
            {
                this.owner[i] = Long.MIN_VALUE;
            }
        }
    }


    int freeTileCount()
    {
        int free = 0;

        for (int i = 0; i < this.tileCount; i++)
        {
            if (this.owner[i] == Long.MIN_VALUE)
            {
                free++;
            }
        }

        return free;
    }


    int longestFreeRun()
    {
        int longest = 0;
        int current = 0;

        for (int i = 0; i < this.tileCount; i++)
        {
            if (this.owner[i] == Long.MIN_VALUE)
            {
                current++;
                longest = Math.max(longest, current);
            }
            else
            {
                current = 0;
            }
        }

        return longest;
    }


    private void touch(int start, int count)
    {
        for (int i = start; i < Math.min(start + count, this.tileCount); i++)
        {
            this.lastUsed[i] = this.frame;
        }
    }


    private int findRun(int count, boolean allowStale, int staleFrames)
    {
        for (int start = 0; start + count <= this.tileCount; start++)
        {
            boolean usable = true;

            for (int i = start; i < start + count; i++)
            {
                boolean free = this.owner[i] == Long.MIN_VALUE;
                boolean stale = allowStale && this.frame - this.lastUsed[i] >= staleFrames;

                if (!free && !stale)
                {
                    usable = false;

                    break;
                }
            }

            if (usable)
            {
                return start;
            }
        }

        return -1;
    }
}
