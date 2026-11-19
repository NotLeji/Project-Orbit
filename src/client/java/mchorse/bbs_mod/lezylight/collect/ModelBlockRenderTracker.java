package mchorse.bbs_mod.lezylight.collect;

import net.minecraft.util.math.BlockPos;

/**
 * Tracks the currently rendering model block position so collected lights and gizmos know their source block.
 */
public final class ModelBlockRenderTracker
{
    private static BlockPos current;


    /**
     * Sets the active model block position.
     */
    public static void set(BlockPos pos)
    {
        current = pos;
    }


    /**
     * Returns the currently rendering model block position, or {@code null}.
     */
    public static BlockPos get()
    {
        return current;
    }


    /**
     * Clears the active model block position.
     */
    public static void clear()
    {
        current = null;
    }


    private ModelBlockRenderTracker()
    {}
}
