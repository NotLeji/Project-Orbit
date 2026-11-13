package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.SugarCaneBlock;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

/**
 * Shared block-capture helpers for foliage classification, pre-cut lightmap sampling, and fluid-safe air fills.
 */
public final class VfxWorldCapture
{
    private VfxWorldCapture()
    {}


    public static int captureLight(World world, BlockPos pos)
    {
        int bestBlock = 0;
        int bestSky = 0;

        for (Direction dir : Direction.values())
        {
            int l = WorldRenderer.getLightmapCoordinates(world, pos.offset(dir));

            bestBlock = Math.max(bestBlock, l & 0xFFFF);
            bestSky = Math.max(bestSky, (l >> 16) & 0xFFFF);
        }

        if (bestBlock == 0 && bestSky == 0)
        {
            int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos.getX(), pos.getZ());
            int l = WorldRenderer.getLightmapCoordinates(world, new BlockPos(pos.getX(), top, pos.getZ()));

            bestBlock = l & 0xFFFF;
            bestSky = (l >> 16) & 0xFFFF;
        }

        return (bestSky << 16) | bestBlock;
    }


    public static BlockState fillFor(BlockState cut)
    {
        return cut.getFluidState().isEmpty()
            ? Blocks.AIR.getDefaultState()
            : Blocks.WATER.getDefaultState();
    }


    public static boolean isFoliage(BlockState state)
    {
        if (state.isIn(BlockTags.LOGS) || state.isIn(BlockTags.LEAVES))
        {
            return true;
        }

        Block block = state.getBlock();

        return block instanceof PlantBlock || block instanceof SugarCaneBlock;
    }
}
