package mchorse.bbs_mod.vfx.destruction;

import mchorse.bbs_mod.forms.structure.StructureSelection;
import net.minecraft.util.math.BlockPos;

/**
 * Adapter over Orbit's {@link StructureSelection}.
 * Uses the same selection box, so selecting with the Structure Wand works
 * seamlessly with all VFX captures.
 */
public final class DestructionSelection
{
    private DestructionSelection()
    {}


    public static boolean isComplete()
    {
        return StructureSelection.isReady();
    }


    public static void clear()
    {
        StructureSelection.clear();
    }


    public static BlockPos min()
    {
        return StructureSelection.getMin();
    }


    public static BlockPos max()
    {
        return StructureSelection.getMax();
    }
}
