package mchorse.bbs_mod.vfx.destruction;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Draws one 2x2x2 octant sector of a full-cube block with UV-cropped exterior and cut faces.
 */
public final class DestructionSectorDraw
{
    private static final Map<BlockState, Optional<Faces>> FACES = new HashMap<>();
    private static final int[][] FACE_AXES = new int[6][];

    static
    {
        FACE_AXES[Direction.WEST.ordinal()] = new int[] {2, 1};
        FACE_AXES[Direction.EAST.ordinal()] = new int[] {1, 2};
        FACE_AXES[Direction.DOWN.ordinal()] = new int[] {0, 2};
        FACE_AXES[Direction.UP.ordinal()] = new int[] {2, 0};
        FACE_AXES[Direction.NORTH.ordinal()] = new int[] {1, 0};
        FACE_AXES[Direction.SOUTH.ordinal()] = new int[] {0, 1};
    }

    private record Faces(float[][] uv, boolean[] tinted)
    {}


    private DestructionSectorDraw()
    {}


    public static boolean canDraw(BlockState state)
    {
        return faces(state).isPresent();
    }


    public static boolean draw(BlockState state, int tint, int octant, MatrixStack.Entry entry, VertexConsumerProvider provider,
        int light, int overlay)
    {
        Optional<Faces> maybe = faces(state);

        if (maybe.isEmpty())
        {
            return false;
        }

        Faces faces = maybe.get();
        VertexConsumer vc = provider.getBuffer(RenderLayers.getEntityBlockLayer(state, false));
        float tr = ((tint >> 16) & 0xFF) / 255F;
        float tg = ((tint >> 8) & 0xFF) / 255F;
        float tb = (tint & 0xFF) / 255F;

        for (Direction dir : Direction.values())
        {
            int normalAxis = dir.getAxis().ordinal();
            boolean positive = dir.getDirection() == Direction.AxisDirection.POSITIVE;
            boolean high = (octant & (1 << normalAxis)) != 0;
            boolean exterior = high == positive;
            float plane = exterior ? (positive ? 1F : 0F) : 0.5F;

            int[] axes = FACE_AXES[dir.ordinal()];
            float a0 = (octant & (1 << axes[0])) != 0 ? 0.5F : 0F;
            float b0 = (octant & (1 << axes[1])) != 0 ? 0.5F : 0F;
            float[] uv = faces.uv[dir.ordinal()];
            boolean tinted = faces.tinted[dir.ordinal()];
            float r = tinted ? tr : 1F;
            float g = tinted ? tg : 1F;
            float b = tinted ? tb : 1F;

            emitVertex(vc, entry, dir, plane, a0, b0, uv, r, g, b, light, overlay);
            emitVertex(vc, entry, dir, plane, a0 + 0.5F, b0, uv, r, g, b, light, overlay);
            emitVertex(vc, entry, dir, plane, a0 + 0.5F, b0 + 0.5F, uv, r, g, b, light, overlay);
            emitVertex(vc, entry, dir, plane, a0, b0 + 0.5F, uv, r, g, b, light, overlay);
        }

        return true;
    }


    private static void emitVertex(VertexConsumer vc, MatrixStack.Entry entry, Direction dir, float plane,
        float a, float b, float[] uv, float r, float g, float bl, int light, int overlay)
    {
        int[] axes = FACE_AXES[dir.ordinal()];
        float[] pos = new float[3];

        pos[dir.getAxis().ordinal()] = plane;
        pos[axes[0]] = a;
        pos[axes[1]] = b;

        float u = lerp(lerp(uv[0], uv[2], a), lerp(uv[4], uv[6], a), b);
        float v = lerp(lerp(uv[1], uv[3], a), lerp(uv[5], uv[7], a), b);
        Vector3f n = new Vector3f(dir.getOffsetX(), dir.getOffsetY(), dir.getOffsetZ());

        entry.getNormalMatrix().transform(n);
        vc.vertex(entry.getPositionMatrix(), pos[0], pos[1], pos[2])
            .color(r, g, bl, 1F)
            .texture(u, v)
            .overlay(overlay)
            .light(light)
            .normal(n.x, n.y, n.z);
    }


    private static float lerp(float from, float to, float t)
    {
        return from + (to - from) * t;
    }


    private static Optional<Faces> faces(BlockState state)
    {
        Optional<Faces> cached = FACES.get(state);

        if (cached != null)
        {
            return cached;
        }

        Optional<Faces> built = Optional.ofNullable(build(state));

        FACES.put(state, built);

        return built;
    }


    private static Faces build(BlockState state)
    {
        if (!DestructionBlockDraw.isRenderable(state))
        {
            return null;
        }

        BakedModel model = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        Random random = Random.create(42L);
        float[][] uv = new float[6][];
        boolean[] tinted = new boolean[6];

        for (Direction dir : Direction.values())
        {
            List<BakedQuad> quads = model.getQuads(state, dir, random);

            if (quads.size() != 1)
            {
                return null;
            }

            BakedQuad quad = quads.get(0);
            int[] data = quad.getVertexData();

            if (data.length < 32)
            {
                return null;
            }

            int[] axes = FACE_AXES[dir.ordinal()];
            float[] corners = new float[8];
            int seen = 0;

            for (int i = 0; i < 4; i++)
            {
                float x = Float.intBitsToFloat(data[i * 8]);
                float y = Float.intBitsToFloat(data[i * 8 + 1]);
                float z = Float.intBitsToFloat(data[i * 8 + 2]);
                float qu = Float.intBitsToFloat(data[i * 8 + 4]);
                float qv = Float.intBitsToFloat(data[i * 8 + 5]);
                float[] pos = {x, y, z};
                float a = pos[axes[0]];
                float b = pos[axes[1]];

                if (a > 0.01F && a < 0.99F || b > 0.01F && b < 0.99F)
                {
                    return null;
                }

                int corner = (a > 0.5F ? 1 : 0) | (b > 0.5F ? 2 : 0);

                corners[corner * 2] = qu;
                corners[corner * 2 + 1] = qv;
                seen |= 1 << corner;
            }

            if (seen != 0b1111)
            {
                return null;
            }

            uv[dir.ordinal()] = corners;
            tinted[dir.ordinal()] = quad.hasColor();
        }

        return new Faces(uv, tinted);
    }
}
