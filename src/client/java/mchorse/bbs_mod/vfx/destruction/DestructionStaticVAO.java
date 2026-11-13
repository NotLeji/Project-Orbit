package mchorse.bbs_mod.vfx.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.renderers.vfx.DestructionBoxFormRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Static rest-culled VAO for tier-C debris under Iris and for DomeForm banded Iris shells.
 */
public class DestructionStaticVAO
{
    private static final int MAX_CACHED = 3;
    private static final LinkedHashMap<Long, DestructionStaticVAO> CACHE = new LinkedHashMap<>(8, 0.75F, true);

    private int vao = -1;
    private int posBuffer;
    private int colorBuffer;
    private int uvBuffer;
    private int normalBuffer;
    private int tangentBuffer;
    private int midUvBuffer;
    private int lightBuffer;
    private int vertexCount;


    public static DestructionStaticVAO create(List<DestructionBlock> allBlocks, int[] indices)
    {
        DestructionStaticVAO built = new DestructionStaticVAO();

        try
        {
            built.build(allBlocks, indices);
        }
        catch (Exception e)
        {
            System.err.println("[bbsvfx] Destruction static VAO build failed: " + e);
            built.delete();

            return null;
        }

        return built;
    }


    public static DestructionStaticVAO of(long key, List<DestructionBlock> allBlocks, int[] tierC)
    {
        DestructionStaticVAO cached = CACHE.get(key);

        if (cached != null)
        {
            return cached;
        }

        DestructionStaticVAO built = create(allBlocks, tierC);

        if (built == null)
        {
            return null;
        }

        CACHE.put(key, built);

        while (CACHE.size() > MAX_CACHED)
        {
            Map.Entry<Long, DestructionStaticVAO> eldest = CACHE.entrySet().iterator().next();

            eldest.getValue().delete();
            CACHE.remove(eldest.getKey());
        }

        return built;
    }


    private void build(List<DestructionBlock> allBlocks, int[] tierC)
    {
        LongOpenHashSet occluders = new LongOpenHashSet(allBlocks.size() * 2);

        for (DestructionBlock block : allBlocks)
        {
            if (DestructionBoxFormRenderer.isOccluder(block.blockState()))
            {
                occluders.add(BlockPos.asLong(block.x.get(), block.y.get(), block.z.get()));
            }
        }

        Recorder recorder = new Recorder();
        Provider provider = new Provider(recorder);
        MatrixStack ms = new MatrixStack();
        List<int[]> lightRanges = new ArrayList<>();

        for (int i : tierC)
        {
            DestructionBlock block = allBlocks.get(i);
            int bx = block.x.get();
            int by = block.y.get();
            int bz = block.z.get();
            int startVert = recorder.triCount();

            recorder.beginBlock(bx, by, bz, occluders);

            ms.push();
            ms.translate(bx, by, bz);
            DestructionBlockDraw.draw(block.blockState(), block.tint.get(),
                block.blockState().getRenderingSeed(new BlockPos(bx, by, bz)),
                ms.peek(), provider, 0x00F000F0, OverlayTexture.DEFAULT_UV);
            ms.pop();

            recorder.endBlock();
            lightRanges.add(new int[] {startVert, recorder.triCount(), block.light.get(),
                DestructionBlockDraw.unshadedPlant(block.blockState()) ? 1 : 0});
        }

        this.vertexCount = recorder.triCount();

        if (this.vertexCount == 0)
        {
            return;
        }

        this.uploadMesh(allBlocks, recorder, lightRanges);
    }


    private void uploadMesh(List<DestructionBlock> allBlocks, Recorder recorder, List<int[]> lightRanges)
    {
        float[] pos = recorder.positions();
        float[] normals = recorder.normals();
        float[] uvs = recorder.uvs();
        float[] tangents = new float[this.vertexCount * 4];

        for (int[] range : lightRanges)
        {
            if (range[3] == 0)
            {
                continue;
            }

            for (int v = range[0]; v < range[1]; v++)
            {
                normals[v * 3] = 0F;
                normals[v * 3 + 1] = 1F;
                normals[v * 3 + 2] = 0F;
            }
        }

        BBSRendering.calculateTangents(tangents, pos, normals, uvs);

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(this.vao);

        this.posBuffer = attrib(0, 3, pos);
        this.colorBuffer = attrib(1, 4, recorder.colors());
        this.uvBuffer = attrib(2, 2, uvs);
        this.normalBuffer = attrib(5, 3, normals);
        this.midUvBuffer = attrib(8, 2, uvs);
        this.tangentBuffer = attrib(9, 4, tangents);

        int[] lights = computeSmoothedLights(allBlocks, pos, lightRanges, this.vertexCount);

        this.lightBuffer = GL30.glGenBuffers();
        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.lightBuffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, lights, GL15.GL_STATIC_DRAW);
        GL30.glVertexAttribIPointer(4, 2, GL15.GL_INT, 0, 0L);

        GL30.glBindVertexArray(previousVao);
        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    }


    private static int[] computeSmoothedLights(List<DestructionBlock> allBlocks, float[] pos,
        List<int[]> lightRanges, int vertexCount)
    {
        Long2IntOpenHashMap lightMap = new Long2IntOpenHashMap(allBlocks.size() * 2);

        lightMap.defaultReturnValue(Integer.MIN_VALUE);

        for (DestructionBlock b : allBlocks)
        {
            if (b.light.get() >= 0)
            {
                lightMap.put(BlockPos.asLong(b.x.get(), b.y.get(), b.z.get()), b.light.get().intValue());
            }
        }

        int[] lights = new int[vertexCount * 2];

        for (int[] range : lightRanges)
        {
            int ownB = range[2] >= 0 ? range[2] & 0xFFFF : 0;
            int ownS = range[2] >= 0 ? (range[2] >> 16) & 0xFFFF : 0xF0;

            for (int v = range[0]; v < range[1]; v++)
            {
                float wx = pos[v * 3];
                float wy = pos[v * 3 + 1];
                float wz = pos[v * 3 + 2];
                int sumB = 0;
                int sumS = 0;

                for (int c = 0; c < 8; c++)
                {
                    int cx = (int) Math.floor(wx + ((c & 1) == 0 ? -0.5F : 0.5F) * 0.99F);
                    int cy = (int) Math.floor(wy + ((c & 2) == 0 ? -0.5F : 0.5F) * 0.99F);
                    int cz = (int) Math.floor(wz + ((c & 4) == 0 ? -0.5F : 0.5F) * 0.99F);
                    int l = lightMap.get(BlockPos.asLong(cx, cy, cz));

                    if (l == Integer.MIN_VALUE)
                    {
                        sumB += ownB;
                        sumS += ownS;
                    }
                    else
                    {
                        sumB += l & 0xFFFF;
                        sumS += (l >> 16) & 0xFFFF;
                    }
                }

                lights[v * 2] = sumB >> 3;
                lights[v * 2 + 1] = sumS >> 3;
            }
        }

        return lights;
    }


    private static int attrib(int location, int size, float[] data)
    {
        int buffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(location, size, GL15.GL_FLOAT, false, 0, 0L);

        return buffer;
    }


    public void render(MatrixStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        this.render(stack, r, g, b, a, light, overlay, true);
    }


    public void render(MatrixStack stack, float r, float g, float b, float a, int light, int overlay, boolean cull)
    {
        if (this.vao == -1 || this.vertexCount == 0)
        {
            return;
        }

        boolean iris = BBSRendering.isIrisShadersEnabled();
        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        MinecraftClient mc = MinecraftClient.getInstance();

        RenderSystem.setShaderTexture(0, PlayerScreenHandler.BLOCK_ATLAS_TEXTURE);
        mc.gameRenderer.getLightmapTextureManager().enable();
        mc.gameRenderer.getOverlayTexture().setupOverlayColor();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();

        if (cull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        ShaderProgram shader = GameRenderer.getRenderTypeEntityTranslucentCullProgram();

        ModelVAORenderer.setupUniforms(stack, shader);

        GlUniform colorModulator = shader.getUniform("ColorModulator");

        if (colorModulator != null)
        {
            colorModulator.set(r, g, b, a);
        }

        shader.bind();

        GL30.glBindVertexArray(this.vao);
        GL30.glVertexAttribI2i(3, overlay & 0xFFFF, (overlay >> 16) & 0xFFFF);
        GL30.glEnableVertexAttribArray(0);
        GL30.glEnableVertexAttribArray(1);
        GL30.glEnableVertexAttribArray(2);
        GL30.glEnableVertexAttribArray(4);
        GL30.glEnableVertexAttribArray(5);

        if (iris)
        {
            GL30.glEnableVertexAttribArray(8);
            GL30.glEnableVertexAttribArray(9);
        }

        GL30.glDrawArrays(GL15.GL_TRIANGLES, 0, this.vertexCount);

        GL30.glDisableVertexAttribArray(0);
        GL30.glDisableVertexAttribArray(1);
        GL30.glDisableVertexAttribArray(2);
        GL30.glDisableVertexAttribArray(4);
        GL30.glDisableVertexAttribArray(5);

        if (iris)
        {
            GL30.glDisableVertexAttribArray(8);
            GL30.glDisableVertexAttribArray(9);
        }

        shader.unbind();
        GL30.glBindVertexArray(previousVao);
        mc.gameRenderer.getLightmapTextureManager().disable();
        mc.gameRenderer.getOverlayTexture().teardownOverlayColor();
        RenderSystem.disableBlend();

        if (!cull)
        {
            RenderSystem.enableCull();
        }
    }


    public void delete()
    {
        if (this.vao != -1)
        {
            GL30.glDeleteVertexArrays(this.vao);
            GL15.glDeleteBuffers(this.posBuffer);
            GL15.glDeleteBuffers(this.colorBuffer);
            GL15.glDeleteBuffers(this.uvBuffer);
            GL15.glDeleteBuffers(this.normalBuffer);
            GL15.glDeleteBuffers(this.tangentBuffer);
            GL15.glDeleteBuffers(this.midUvBuffer);
            GL15.glDeleteBuffers(this.lightBuffer);
            this.vao = -1;
        }
    }


    private static final class Provider implements VertexConsumerProvider
    {
        private final Recorder recorder;


        private Provider(Recorder recorder)
        {
            this.recorder = recorder;
        }


        @Override
        public VertexConsumer getBuffer(RenderLayer layer)
        {
            return this.recorder;
        }
    }


    private static final class Recorder implements VertexConsumer
    {
        private final float[] qp = new float[4 * 3];
        private final float[] qc = new float[4 * 4];
        private final float[] qu = new float[4 * 2];
        private final float[] qn = new float[4 * 3];
        private int quadVerts;

        private float[] pos = new float[8192 * 3];
        private float[] col = new float[8192 * 4];
        private float[] uv = new float[8192 * 2];
        private float[] nrm = new float[8192 * 3];
        private int tris;

        private int bx;
        private int by;
        private int bz;
        private LongOpenHashSet occluders;

        private float tx;
        private float ty;
        private float tz;
        private float tr = 1F;
        private float tg = 1F;
        private float tb = 1F;
        private float ta = 1F;
        private float tu;
        private float tv;
        private float tnx;
        private float tny;
        private float tnz = 1F;
        private boolean pendingVertex;


        void beginBlock(int bx, int by, int bz, LongOpenHashSet occluders)
        {
            this.bx = bx;
            this.by = by;
            this.bz = bz;
            this.occluders = occluders;
            this.quadVerts = 0;
            this.pendingVertex = false;
        }


        void endBlock()
        {
            this.commit();
            this.quadVerts = 0;
        }


        int triCount()
        {
            return this.tris;
        }


        float[] positions()
        {
            return Arrays.copyOf(this.pos, this.tris * 3);
        }


        float[] colors()
        {
            return Arrays.copyOf(this.col, this.tris * 4);
        }


        float[] uvs()
        {
            return Arrays.copyOf(this.uv, this.tris * 2);
        }


        float[] normals()
        {
            return Arrays.copyOf(this.nrm, this.tris * 3);
        }


        private void flushQuad()
        {
            int dx = this.qn[0] > 0.5F ? 1 : this.qn[0] < -0.5F ? -1 : 0;
            int dy = this.qn[1] > 0.5F ? 1 : this.qn[1] < -0.5F ? -1 : 0;
            int dz = this.qn[2] > 0.5F ? 1 : this.qn[2] < -0.5F ? -1 : 0;

            boolean cull = false;

            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1
                && this.occluders.contains(BlockPos.asLong(this.bx + dx, this.by + dy, this.bz + dz)))
            {
                float plane = dx != 0 ? this.bx + (dx > 0 ? 1F : 0F)
                    : dy != 0 ? this.by + (dy > 0 ? 1F : 0F)
                    : this.bz + (dz > 0 ? 1F : 0F);
                int axis = dx != 0 ? 0 : dy != 0 ? 1 : 2;

                cull = true;

                for (int v = 0; v < 4; v++)
                {
                    if (Math.abs(this.qp[v * 3 + axis] - plane) > 1e-4F)
                    {
                        cull = false;

                        break;
                    }
                }
            }

            if (!cull)
            {
                int[] order = {0, 1, 2, 2, 3, 0};

                for (int k : order)
                {
                    this.ensureCapacity();

                    int o = this.tris;

                    this.pos[o * 3] = this.qp[k * 3];
                    this.pos[o * 3 + 1] = this.qp[k * 3 + 1];
                    this.pos[o * 3 + 2] = this.qp[k * 3 + 2];
                    this.col[o * 4] = this.qc[k * 4];
                    this.col[o * 4 + 1] = this.qc[k * 4 + 1];
                    this.col[o * 4 + 2] = this.qc[k * 4 + 2];
                    this.col[o * 4 + 3] = this.qc[k * 4 + 3];
                    this.uv[o * 2] = this.qu[k * 2];
                    this.uv[o * 2 + 1] = this.qu[k * 2 + 1];
                    this.nrm[o * 3] = this.qn[k * 3];
                    this.nrm[o * 3 + 1] = this.qn[k * 3 + 1];
                    this.nrm[o * 3 + 2] = this.qn[k * 3 + 2];
                    this.tris++;
                }
            }

            this.quadVerts = 0;
        }


        private void ensureCapacity()
        {
            if (this.tris * 3 == this.pos.length)
            {
                this.pos = grow(this.pos);
                this.col = grow(this.col);
                this.uv = grow(this.uv);
                this.nrm = grow(this.nrm);
            }
        }


        private static float[] grow(float[] a)
        {
            float[] b = new float[a.length * 2];

            System.arraycopy(a, 0, b, 0, a.length);

            return b;
        }


        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            this.commit();
            this.tx = x;
            this.ty = y;
            this.tz = z;
            this.pendingVertex = true;

            return this;
        }


        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            this.tr = red / 255F;
            this.tg = green / 255F;
            this.tb = blue / 255F;
            this.ta = alpha / 255F;

            return this;
        }


        @Override
        public VertexConsumer texture(float u, float v)
        {
            this.tu = u;
            this.tv = v;

            return this;
        }


        @Override
        public VertexConsumer overlay(int u, int v)
        {
            return this;
        }


        @Override
        public VertexConsumer light(int u, int v)
        {
            return this;
        }


        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            this.tnx = x;
            this.tny = y;
            this.tnz = z;

            return this;
        }


        private void commit()
        {
            if (!this.pendingVertex)
            {
                return;
            }

            int i = this.quadVerts;

            this.qp[i * 3] = this.tx;
            this.qp[i * 3 + 1] = this.ty;
            this.qp[i * 3 + 2] = this.tz;
            this.qc[i * 4] = this.tr;
            this.qc[i * 4 + 1] = this.tg;
            this.qc[i * 4 + 2] = this.tb;
            this.qc[i * 4 + 3] = this.ta;
            this.qu[i * 2] = this.tu;
            this.qu[i * 2 + 1] = this.tv;
            this.qn[i * 3] = this.tnx;
            this.qn[i * 3 + 1] = this.tny;
            this.qn[i * 3 + 2] = this.tnz;
            this.quadVerts++;
            this.pendingVertex = false;

            if (this.quadVerts == 4)
            {
                this.flushQuad();
            }
        }
    }
}
