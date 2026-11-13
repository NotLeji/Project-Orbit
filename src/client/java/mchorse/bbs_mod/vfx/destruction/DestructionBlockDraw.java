package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.SugarCaneBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

/**
 * Renders captured blocks with world biome tint and deterministic per-position rendering seeds.
 */
public final class DestructionBlockDraw
{
    private DestructionBlockDraw()
    {}


    public static boolean isRenderable(BlockState state)
    {
        return state.getRenderType() == BlockRenderType.MODEL;
    }


    public static boolean unshadedPlant(BlockState state)
    {
        Block block = state.getBlock();

        return block instanceof PlantBlock || block instanceof SugarCaneBlock;
    }


    public static void draw(BlockState state, int tint, MatrixStack.Entry entry, VertexConsumerProvider provider,
        int light, int overlay)
    {
        draw(state, tint, 42L, entry, provider, light, overlay);
    }


    public static void draw(BlockState state, int tint, long seed, MatrixStack.Entry entry,
        VertexConsumerProvider provider, int light, int overlay)
    {
        if (state.getRenderType() != BlockRenderType.MODEL)
        {
            return;
        }

        float r = ((tint >> 16) & 0xFF) / 255F;
        float g = ((tint >> 8) & 0xFF) / 255F;
        float b = (tint & 0xFF) / 255F;
        BlockRenderManager brm = MinecraftClient.getInstance().getBlockRenderManager();
        BakedModel model = brm.getModel(state);
        VertexConsumer vc = provider.getBuffer(RenderLayers.getEntityBlockLayer(state, false));
        Random random = Random.create();

        for (Direction dir : Direction.values())
        {
            random.setSeed(seed);

            for (BakedQuad quad : model.getQuads(state, dir, random))
            {
                emit(vc, entry, quad, r, g, b, light, overlay);
            }
        }

        random.setSeed(seed);

        for (BakedQuad quad : model.getQuads(state, null, random))
        {
            emit(vc, entry, quad, r, g, b, light, overlay);
        }
    }


    private static void emit(VertexConsumer vc, MatrixStack.Entry entry,
        BakedQuad quad, float r, float g, float b, int light, int overlay)
    {
        if (quad.hasColor())
        {
            vc.quad(entry, quad, r, g, b, 1F, light, overlay);
        }
        else
        {
            vc.quad(entry, quad, 1F, 1F, 1F, 1F, light, overlay);
        }
    }
}
