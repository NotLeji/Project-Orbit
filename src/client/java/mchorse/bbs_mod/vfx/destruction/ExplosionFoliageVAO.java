package mchorse.bbs_mod.vfx.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.wind.WindField;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.math.BlockPos;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Foliage proxy VAO supporting height-weighted ambient wind sway and blast bend.
 */
public class ExplosionFoliageVAO
{
    private static final int MAX_CACHED = 2;
    private static final int BANDS = 12;

    private static final LinkedHashMap<Long, ExplosionFoliageVAO> CACHE = new LinkedHashMap<>(4, 0.75F, true);

    private int vao = -1;
    private int posBuffer;
    private int colorBuffer;
    private int uvBuffer;
    private int normalBuffer;
    private int tangentBuffer;
    private int midUvBuffer;
    private int lightBuffer;
    private int vertexCount;

    private float[] unitPivot;
    private byte[] unitType;
    private int[] unitStart;
    private float[] unitTopY;

    private final float[] bendLut = new float[BANDS * 9];
    private int units;

    private int treeCount;
    private float[] treeLeafTint;

    private float[] localPos;
    private float[] localNormal;
    private float[] localTangent;
    private float[] tmpPos;
    private float[] tmpNormal;
    private float[] tmpTangents;
    private float[] lastAngle;
    private boolean restUploaded;
    private int frame;


    private static float hash(int i, int salt)
    {
        int x = (i ^ 0x9e3779b9) * 0x85ebca6b + salt * 0x165667b1;

        x ^= x >>> 13;
        x *= 0x27d4eb2d;
        x ^= x >>> 15;

        return (x & 0xFFFF) / (float) 0xFFFF;
    }


    private static long stampOf(List<DestructionBlock> foliage)
    {
        int n = foliage.size();
        long s = n;

        for (int k = 0; k < 8; k++)
        {
            DestructionBlock block = foliage.get((int) ((long) n * k / 8));

            s = s * 31 + BlockPos.asLong(block.x.get(), block.y.get(), block.z.get());
        }

        DestructionBlock last = foliage.get(n - 1);

        return s * 31 + BlockPos.asLong(last.x.get(), last.y.get(), last.z.get());
    }


    public static ExplosionFoliageVAO of(ExplosionForm form)
    {
        return of(form.foliage.getAllTyped());
    }


    public static ExplosionFoliageVAO of(List<DestructionBlock> foliage)
    {
        if (foliage.isEmpty())
        {
            return null;
        }

        long stamp = stampOf(foliage);
        ExplosionFoliageVAO cached = CACHE.get(stamp);

        if (cached != null)
        {
            return cached;
        }

        ExplosionFoliageVAO built = new ExplosionFoliageVAO();

        try
        {
            built.build(foliage);
        }
        catch (Exception e)
        {
            System.err.println("[bbs] Explosion foliage VAO build failed: " + e);
            built.delete();

            return null;
        }

        CACHE.put(stamp, built);

        while (CACHE.size() > MAX_CACHED)
        {
            Map.Entry<Long, ExplosionFoliageVAO> eldest = CACHE.entrySet().iterator().next();

            eldest.getValue().delete();
            CACHE.remove(eldest.getKey());
        }

        return built;
    }


    private void build(List<DestructionBlock> foliage)
    {
        int n = foliage.size();
        boolean[] isLog = new boolean[n];
        boolean[] isLeaves = new boolean[n];
        Long2IntOpenHashMap posToIdx = new Long2IntOpenHashMap(n * 2);

        posToIdx.defaultReturnValue(-1);

        for (int i = 0; i < n; i++)
        {
            DestructionBlock block = foliage.get(i);

            isLog[i] = block.blockState().isIn(BlockTags.LOGS);
            isLeaves[i] = block.blockState().isIn(BlockTags.LEAVES);
            posToIdx.put(BlockPos.asLong(block.x.get(), block.y.get(), block.z.get()), i);
        }

        int[] unitOf = new int[n];

        Arrays.fill(unitOf, -1);

        List<int[]> roots = this.groupTrees(foliage, isLog, isLeaves, posToIdx, unitOf);
        List<float[]> pivots = new ArrayList<>();
        List<Byte> types = new ArrayList<>();
        List<List<Integer>> members = new ArrayList<>();

        this.populateUnits(foliage, unitOf, roots, pivots, types, members);
        this.computeTreeTints(foliage, isLeaves, members);
        this.captureUnits(foliage, isLog, isLeaves, posToIdx, unitOf, pivots, types, members);
    }


    private List<int[]> groupTrees(List<DestructionBlock> foliage, boolean[] isLog, boolean[] isLeaves,
        Long2IntOpenHashMap posToIdx, int[] unitOf)
    {
        int n = foliage.size();
        List<int[]> roots = new ArrayList<>();
        int trees = 0;
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int seed = 0; seed < n; seed++)
        {
            if (!isLog[seed] || unitOf[seed] != -1)
            {
                continue;
            }

            int comp = trees++;
            int minY = Integer.MAX_VALUE;
            int baseSumX = 0;
            int baseSumZ = 0;
            int baseCount = 0;

            unitOf[seed] = comp;
            queue.add(seed);

            while (!queue.isEmpty())
            {
                int c = queue.poll();
                DestructionBlock cb = foliage.get(c);
                int cx = cb.x.get();
                int cy = cb.y.get();
                int cz = cb.z.get();

                if (cy < minY)
                {
                    minY = cy;
                    baseSumX = 0;
                    baseSumZ = 0;
                    baseCount = 0;
                }

                if (cy == minY)
                {
                    baseSumX += cx;
                    baseSumZ += cz;
                    baseCount++;
                }

                for (int dy = -1; dy <= 1; dy++)
                {
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        for (int dz = -1; dz <= 1; dz++)
                        {
                            if ((dx | dy | dz) == 0)
                            {
                                continue;
                            }

                            int nb = posToIdx.get(BlockPos.asLong(cx + dx, cy + dy, cz + dz));

                            if (nb >= 0 && isLog[nb] && unitOf[nb] == -1)
                            {
                                unitOf[nb] = comp;
                                queue.add(nb);
                            }
                        }
                    }
                }
            }

            roots.add(new int[] {Math.round((float) baseSumX / baseCount), minY, Math.round((float) baseSumZ / baseCount)});
        }

        for (int i = 0; i < n; i++)
        {
            if (isLog[i])
            {
                queue.add(i);
            }
        }

        while (!queue.isEmpty())
        {
            int c = queue.poll();
            DestructionBlock cb = foliage.get(c);
            int cx = cb.x.get();
            int cy = cb.y.get();
            int cz = cb.z.get();

            for (int dy = -1; dy <= 1; dy++)
            {
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        if ((dx | dy | dz) == 0)
                        {
                            continue;
                        }

                        int nb = posToIdx.get(BlockPos.asLong(cx + dx, cy + dy, cz + dz));

                        if (nb >= 0 && isLeaves[nb] && unitOf[nb] == -1)
                        {
                            unitOf[nb] = unitOf[c];
                            queue.add(nb);
                        }
                    }
                }
            }
        }

        this.treeCount = trees;

        return roots;
    }


    private void populateUnits(List<DestructionBlock> foliage, int[] unitOf, List<int[]> roots,
        List<float[]> pivots, List<Byte> types, List<List<Integer>> members)
    {
        for (int r = 0; r < this.treeCount; r++)
        {
            int[] root = roots.get(r);

            pivots.add(new float[] {root[0] + 0.5F, root[1], root[2] + 0.5F});
            types.add((byte) 0);
            members.add(new ArrayList<>());
        }

        for (int i = 0; i < foliage.size(); i++)
        {
            if (unitOf[i] >= 0)
            {
                members.get(unitOf[i]).add(i);
            }
            else
            {
                DestructionBlock block = foliage.get(i);

                pivots.add(new float[] {block.x.get() + 0.5F, block.y.get(), block.z.get() + 0.5F});
                types.add((byte) 1);

                List<Integer> own = new ArrayList<>(1);

                own.add(i);
                members.add(own);
                unitOf[i] = members.size() - 1;
            }
        }
    }


    private void computeTreeTints(List<DestructionBlock> foliage, boolean[] isLeaves, List<List<Integer>> members)
    {
        this.treeLeafTint = new float[Math.max(1, this.treeCount) * 3];

        for (int r = 0; r < this.treeCount; r++)
        {
            float sr = 0F;
            float sg = 0F;
            float sb = 0F;
            int leaves = 0;

            for (int i : members.get(r))
            {
                if (!isLeaves[i])
                {
                    continue;
                }

                int tint = foliage.get(i).tint.get();

                if (tint == -1)
                {
                    continue;
                }

                sr += ((tint >> 16) & 0xFF) / 255F;
                sg += ((tint >> 8) & 0xFF) / 255F;
                sb += (tint & 0xFF) / 255F;
                leaves++;
            }

            if (leaves > 0)
            {
                this.treeLeafTint[r * 3] = sr / leaves;
                this.treeLeafTint[r * 3 + 1] = sg / leaves;
                this.treeLeafTint[r * 3 + 2] = sb / leaves;
            }
            else
            {
                this.treeLeafTint[r * 3] = 0.35F;
                this.treeLeafTint[r * 3 + 1] = 0.55F;
                this.treeLeafTint[r * 3 + 2] = 0.22F;
            }
        }
    }


    private void captureUnits(List<DestructionBlock> foliage, boolean[] isLog, boolean[] isLeaves,
        Long2IntOpenHashMap posToIdx, int[] unitOf, List<float[]> pivots, List<Byte> types, List<List<Integer>> members)
    {
        Recorder recorder = new Recorder();
        Provider provider = new Provider(recorder);
        MatrixStack ms = new MatrixStack();

        this.units = pivots.size();
        this.unitPivot = new float[this.units * 3];
        this.unitType = new byte[this.units];
        this.unitStart = new int[this.units + 1];
        this.lastAngle = new float[this.units];

        for (int u = 0; u < this.units; u++)
        {
            float[] pivot = pivots.get(u);
            final int unit = u;

            this.unitPivot[u * 3] = pivot[0];
            this.unitPivot[u * 3 + 1] = pivot[1];
            this.unitPivot[u * 3 + 2] = pivot[2];
            this.unitType[u] = types.get(u);
            this.unitStart[u] = recorder.triCount();

            recorder.beginUnit();

            for (int i : members.get(u))
            {
                DestructionBlock block = foliage.get(i);

                recorder.setLight(block.light.get());
                recorder.markBlock();
                ms.push();
                ms.translate(block.x.get(), block.y.get(), block.z.get());
                DestructionBlockDraw.draw(block.blockState(), block.tint.get(),
                    block.blockState().getRenderingSeed(new BlockPos(block.x.get(), block.y.get(), block.z.get())),
                    ms.peek(), provider, 0x00F000F0, OverlayTexture.DEFAULT_UV);
                ms.pop();

                boolean leaf = isLeaves[i];

                if (leaf || isLog[i])
                {
                    final int bx = block.x.get();
                    final int by = block.y.get();
                    final int bz = block.z.get();
                    final boolean asLeaf = leaf;

                    recorder.filterBlock((dx, dy, dz) ->
                    {
                        int nb = posToIdx.get(BlockPos.asLong(bx + dx, by + dy, bz + dz));

                        return nb < 0 || unitOf[nb] != unit || (asLeaf ? !isLeaves[nb] : !isLog[nb]);
                    });
                }
            }

            recorder.endUnit(pivot[0], pivot[1], pivot[2]);
        }

        this.unitStart[this.units] = recorder.triCount();
        this.vertexCount = recorder.triCount();
        this.localPos = recorder.positions();
        this.localNormal = recorder.normals();
        this.finalizeMesh(recorder);
    }


    private void finalizeMesh(Recorder recorder)
    {
        for (int u = 0; u < this.units; u++)
        {
            if (this.unitType[u] != 1)
            {
                continue;
            }

            for (int v = this.unitStart[u], end = this.unitStart[u + 1]; v < end; v++)
            {
                this.localNormal[v * 3] = 0F;
                this.localNormal[v * 3 + 1] = 1F;
                this.localNormal[v * 3 + 2] = 0F;
            }
        }

        this.unitTopY = new float[this.units];

        for (int u = 0; u < this.units; u++)
        {
            float top = 0F;

            for (int v = this.unitStart[u], end = this.unitStart[u + 1]; v < end; v++)
            {
                top = Math.max(top, this.localPos[v * 3 + 1]);
            }

            this.unitTopY[u] = Math.max(0.001F, top);
        }

        this.tmpPos = this.localPos.clone();
        this.tmpNormal = this.localNormal.clone();
        this.localTangent = new float[this.vertexCount * 4];
        this.tmpTangents = new float[this.vertexCount * 4];

        float[] uvs = recorder.uvs();

        BBSRendering.calculateTangents(this.localTangent, this.localPos, this.localNormal, uvs);
        System.arraycopy(this.localTangent, 0, this.tmpTangents, 0, this.localTangent.length);

        for (int u = 0; u < this.units; u++)
        {
            this.restoreUnit(u);
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(this.vao);

        this.posBuffer = attrib(0, 3, this.tmpPos, GL15.GL_DYNAMIC_DRAW);
        this.colorBuffer = attrib(1, 4, recorder.colors(), GL15.GL_STATIC_DRAW);
        this.uvBuffer = attrib(2, 2, uvs, GL15.GL_STATIC_DRAW);
        this.lightBuffer = attribI(4, 2, recorder.lights());
        this.normalBuffer = attrib(5, 3, this.tmpNormal, GL15.GL_DYNAMIC_DRAW);
        this.midUvBuffer = attrib(8, 2, uvs, GL15.GL_STATIC_DRAW);
        this.tangentBuffer = attrib(9, 4, this.tmpTangents, GL15.GL_DYNAMIC_DRAW);

        GL30.glBindVertexArray(previousVao);
        this.restUploaded = true;
    }


    private static int attrib(int location, int size, float[] data, int usage)
    {
        int buffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, usage);
        GL30.glVertexAttribPointer(location, size, GL15.GL_FLOAT, false, 0, 0);

        return buffer;
    }


    private static int attribI(int location, int size, int[] data)
    {
        int buffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL30.glVertexAttribIPointer(location, size, GL15.GL_INT, 0, 0);

        return buffer;
    }


    private void restoreUnit(int u)
    {
        float px = this.unitPivot[u * 3];
        float py = this.unitPivot[u * 3 + 1];
        float pz = this.unitPivot[u * 3 + 2];

        for (int v = this.unitStart[u], end = this.unitStart[u + 1]; v < end; v++)
        {
            int i = v * 3;

            this.tmpPos[i] = this.localPos[i] + px;
            this.tmpPos[i + 1] = this.localPos[i + 1] + py;
            this.tmpPos[i + 2] = this.localPos[i + 2] + pz;
        }
    }

    public void render(ExplosionForm form, float simTime, MatrixStack stack,
        float r, float g, float b, float a, int light, int overlay)
    {
        if (this.vao == -1 || this.vertexCount == 0)
        {
            return;
        }

        boolean anyDirty = this.updateBlastUnits(form, simTime);

        this.drawFoliageVao(stack, r, g, b, a, overlay, anyDirty);
    }


    private boolean updateBlastUnits(ExplosionForm form, float simTime)
    {
        Vector3f epic = form.point();
        float front = Math.max(1F, form.windFrontSpeed.get());
        float reach = Math.max(1F, form.bendRadius.get());
        float amount = (float) Math.toRadians(form.bendAmount.get());
        float fell = form.bendFell.get();
        float gusts = form.bendGusts.get();
        float hold = form.windHold.get();
        boolean anyDirty = false;

        this.frame++;

        for (int u = 0; u < this.units; u++)
        {
            if (((u + this.frame) & 1) != 0 && this.lastAngle[u] != 0F)
            {
                continue;
            }

            float px = this.unitPivot[u * 3];
            float py = this.unitPivot[u * 3 + 1];
            float pz = this.unitPivot[u * 3 + 2];
            float dx = px - epic.x;
            float dz = pz - epic.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            float angle = this.computeBlastAngle(u, simTime - dist / front, dist, reach, amount, fell, gusts, hold);

            if (Math.abs(angle - this.lastAngle[u]) < 2e-3F)
            {
                continue;
            }

            this.lastAngle[u] = angle;
            anyDirty = true;

            if (angle == 0F)
            {
                this.restoreUnit(u);

                continue;
            }

            this.rotateBlastUnit(u, px, py, pz, dx, dz, dist, angle);
        }

        return anyDirty;
    }


    private float computeBlastAngle(int u, float tau, float dist, float reach,
        float amount, float fell, float gusts, float hold)
    {
        if (tau <= 0F || amount <= 0F)
        {
            return 0F;
        }

        boolean plant = this.unitType[u] == 1;
        float damp = plant ? 1.1F : 0.55F;
        float omega = plant ? 5.5F : 2.3F;
        float gT = (float) (Math.exp(-damp * tau) * Math.sin(omega * tau)) / 0.78F;
        float falloff = (float) Math.pow(Math.min(Math.max(0F, 1.15F - dist / reach), 1F), 0.6D);
        float pressure = hold > 0.05F
            ? (1F - (float) Math.exp(-tau / 0.4F)) * (float) Math.exp(-tau / hold)
            : 0F;
        float punch = hold > 0.05F ? 0.45F : 1F;
        float angle = amount * (plant ? 2.5F : 1F) * falloff * (0.9F * pressure + punch * gT);

        if (gusts > 0F)
        {
            float env = (float) Math.exp(-tau / (5F + hold));
            float p1 = hash(u, 96) * 6.2832F;
            float p2 = hash(u, 97) * 6.2832F;
            float freq = plant ? 3.4F : 1.9F;
            float turb = (float) (Math.sin(tau * freq + p1) * (0.55F + 0.45F * Math.sin(tau * freq * 0.37F + p2)));

            angle += amount * (plant ? 2F : 1F) * falloff * gusts * 0.16F * (0.6F + 1.2F * pressure) * env * turb;
        }

        if (fell > 0F)
        {
            angle = this.applyFellAngle(u, plant, tau, dist, reach, amount, fell, falloff, angle);
        }

        return Math.abs(angle) < 3e-3F ? 0F : angle;
    }


    private float applyFellAngle(int u, boolean plant, float tau, float dist, float reach,
        float amount, float fell, float falloff, float angle)
    {
        float fellFalloff = (float) Math.pow(Math.max(0F, 1.05F - dist / reach), 1.2D);

        if (!plant && hash(u, 91) < fell * fellFalloff)
        {
            float delay = 0.15F + 1.1F * hash(u, 92);
            float tf = tau - delay;

            if (tf > 0F)
            {
                float fallTime = 1.1F + 0.9F * hash(u, 93);
                float p = Math.min(1F, tf / fallTime);
                float topple = 1.536F * (float) Math.pow(p, 1.7D);

                if (p >= 1F)
                {
                    float tb = tf - fallTime;

                    topple = 1.536F - 0.11F * (float) (Math.exp(-2.6D * tb) * Math.abs(Math.sin(8.5D * tb)));
                }

                angle = Math.max(angle, topple);
            }
        }
        else if (plant && hash(u, 94) < fell * fellFalloff * 1.3F)
        {
            float target = amount * 2.5F * falloff * 0.75F;
            float settle = 1F - (float) Math.exp(-1.4F * tau);

            angle = Math.max(angle, target * settle);
        }

        return angle;
    }


    private void rotateBlastUnit(int u, float px, float py, float pz, float dx, float dz, float dist, float angle)
    {
        float inv = dist > 1e-3F ? 1F / dist : 0F;
        float ax = dz * inv;
        float az = -dx * inv;
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        float ic = 1F - cos;

        float m00 = cos + ax * ax * ic;
        float m01 = az * sin;
        float m02 = ax * az * ic;
        float m10 = -az * sin;
        float m11 = cos;
        float m12 = ax * sin;
        float m20 = ax * az * ic;
        float m21 = -ax * sin;
        float m22 = cos + az * az * ic;

        for (int v = this.unitStart[u], end = this.unitStart[u + 1]; v < end; v++)
        {
            int i = v * 3;
            float x = this.localPos[i];
            float y = this.localPos[i + 1];
            float z = this.localPos[i + 2];

            this.tmpPos[i] = m00 * x + m10 * y + m20 * z + px;
            this.tmpPos[i + 1] = m01 * x + m11 * y + m21 * z + py;
            this.tmpPos[i + 2] = m02 * x + m12 * y + m22 * z + pz;
        }
    }


    private void drawFoliageVao(MatrixStack stack, float r, float g, float b, float a, int overlay, boolean anyDirty)
    {
        boolean iris = BBSRendering.isIrisShadersEnabled();
        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        GL30.glBindVertexArray(this.vao);

        if (anyDirty || !this.restUploaded)
        {
            GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.posBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.tmpPos, GL15.GL_DYNAMIC_DRAW);
            GL30.glVertexAttribPointer(0, 3, GL15.GL_FLOAT, false, 0, 0L);

            this.restUploaded = true;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        RenderSystem.setShaderTexture(0, PlayerScreenHandler.BLOCK_ATLAS_TEXTURE);
        mc.gameRenderer.getLightmapTextureManager().enable();
        mc.gameRenderer.getOverlayTexture().setupOverlayColor();
        RenderSystem.enableDepthTest();

        ShaderProgram shader = GameRenderer.getRenderTypeEntityCutoutProgram();

        ModelVAORenderer.setupUniforms(stack, shader);

        GlUniform colorModulator = shader.getUniform("ColorModulator");

        if (colorModulator != null)
        {
            colorModulator.set(r, g, b, a);
        }

        shader.bind();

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
    }



    public void renderWind(MatrixStack stack, double tFlow, float windX, float windZ, float amountDeg,
        float r, float g, float b, float a, int light, int overlay)
    {
        this.renderWind(stack, tFlow, windX, windZ, amountDeg, r, g, b, a, light, overlay,
            false, 0F, 0F, 0F, 0F, 1F);
    }


    public void renderWind(MatrixStack stack, double tFlow, float windX, float windZ, float amountDeg,
        float r, float g, float b, float a, int light, int overlay,
        boolean vortex, float coreR, float swirl, float suction, float updraft, float speedScale)
    {
        if (this.vao == -1 || this.vertexCount == 0)
        {
            return;
        }

        boolean iris = BBSRendering.isIrisShadersEnabled();
        boolean anyDirty = this.updateWindUnits(tFlow, windX, windZ, amountDeg,
            vortex, coreR, swirl, suction, updraft, speedScale);
        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        GL30.glBindVertexArray(this.vao);

        if (anyDirty || !this.restUploaded)
        {
            GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.posBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.tmpPos, GL15.GL_DYNAMIC_DRAW);
            GL30.glVertexAttribPointer(0, 3, GL15.GL_FLOAT, false, 0, 0);

            this.restUploaded = true;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        RenderSystem.setShaderTexture(0, PlayerScreenHandler.BLOCK_ATLAS_TEXTURE);
        mc.gameRenderer.getLightmapTextureManager().enable();
        mc.gameRenderer.getOverlayTexture().setupOverlayColor();
        RenderSystem.enableDepthTest();

        ShaderProgram shader = GameRenderer.getRenderTypeEntityCutoutProgram();

        ModelVAORenderer.setupUniforms(stack, shader);

        GlUniform viewRot = shader.getUniform("IViewRotMat");

        if (viewRot != null)
        {
            viewRot.set(new Matrix3f());
        }

        GlUniform colorModulator = shader.getUniform("ColorModulator");

        if (colorModulator != null)
        {
            colorModulator.set(r, g, b, a);
        }

        shader.bind();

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
    }


    private boolean updateWindUnits(double tFlow, float windX, float windZ, float amountDeg,
        boolean vortex, float coreR, float swirl, float suction, float updraft, float speedScale)
    {
        float amount = (float) Math.toRadians(amountDeg);
        boolean anyDirty = false;
        float ax = windZ;
        float az = -windX;
        WindField.Sample fs = vortex ? new WindField.Sample() : null;

        for (int u = 0; u < this.units; u++)
        {
            float angle = 0F;
            float uax = ax;
            float uaz = az;

            if (vortex)
            {
                WindField.sample(this.unitPivot[u * 3], this.unitPivot[u * 3 + 2], true,
                    windX, windZ, coreR, swirl, suction, updraft, fs);
                uax = fs.z;
                uaz = -fs.x;
            }

            if (amount > 0F)
            {
                boolean plant = this.unitType[u] == 1;
                float freq = (plant ? 2.6F : 1.05F) * speedScale;
                float phase = hash(u, 71) * 6.2832F;
                float bow = 0.55F + 0.45F * (float) Math.sin(tFlow * freq + phase);
                float flutter = 0.22F * (float) Math.sin(tFlow * freq * 2.3F + phase * 1.7F);

                angle = amount * (plant ? 1.8F : 1F) * Math.max(0F, bow + flutter);

                if (vortex)
                {
                    angle *= fs.mag;
                }
            }

            if (Math.abs(angle - this.lastAngle[u]) < 1e-3F)
            {
                continue;
            }

            this.lastAngle[u] = angle;
            anyDirty = true;

            if (angle == 0F)
            {
                this.restoreUnit(u);

                continue;
            }

            this.applyHeightBend(u, angle, uax, uaz);
        }

        return anyDirty;
    }


    private void applyHeightBend(int u, float angle, float uax, float uaz)
    {
        float px = this.unitPivot[u * 3];
        float py = this.unitPivot[u * 3 + 1];
        float pz = this.unitPivot[u * 3 + 2];
        float top = this.unitTopY[u];

        for (int k = 0; k < BANDS; k++)
        {
            float w = k / (float) (BANDS - 1);
            float wa = angle * w * w;
            float s = (float) Math.sin(wa);
            float c = (float) Math.cos(wa);
            float ic = 1F - c;
            int o = k * 9;

            this.bendLut[o] = c + uax * uax * ic;
            this.bendLut[o + 1] = uaz * s;
            this.bendLut[o + 2] = uax * uaz * ic;
            this.bendLut[o + 3] = -uaz * s;
            this.bendLut[o + 4] = c;
            this.bendLut[o + 5] = uax * s;
            this.bendLut[o + 6] = uax * uaz * ic;
            this.bendLut[o + 7] = -uax * s;
            this.bendLut[o + 8] = c + uaz * uaz * ic;
        }

        for (int v = this.unitStart[u], end = this.unitStart[u + 1]; v < end; v++)
        {
            int i = v * 3;
            float x = this.localPos[i];
            float y = this.localPos[i + 1];
            float z = this.localPos[i + 2];
            int band = (int) (Math.min(1F, Math.max(0F, y / top)) * (BANDS - 1) + 0.5F);
            int o = band * 9;

            this.tmpPos[i] = this.bendLut[o] * x + this.bendLut[o + 3] * y + this.bendLut[o + 6] * z + px;
            this.tmpPos[i + 1] = this.bendLut[o + 1] * x + this.bendLut[o + 4] * y + this.bendLut[o + 7] * z + py;
            this.tmpPos[i + 2] = this.bendLut[o + 2] * x + this.bendLut[o + 5] * y + this.bendLut[o + 8] * z + pz;
        }
    }


    public int treeCount()
    {
        return this.treeCount;
    }


    public float[] unitPivots()
    {
        return this.unitPivot;
    }


    public float[] treeLeafTints()
    {
        return this.treeLeafTint;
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
        private float[] qp = new float[1024 * 3];
        private float[] qc = new float[1024 * 4];
        private float[] qu = new float[1024 * 2];
        private float[] qn = new float[1024 * 3];
        private int[] ql = new int[1024 * 2];
        private int quadVerts;

        private float[] pos = new float[16384 * 3];
        private float[] col = new float[16384 * 4];
        private float[] uv = new float[16384 * 2];
        private float[] nrm = new float[16384 * 3];
        private int[] lit = new int[16384 * 2];
        private int tris;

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
        private int curLightBlock;
        private int curLightSky = 0xF0;
        private boolean pendingVertex;
        private int blockMark;


        void setLight(int packed)
        {
            if (packed < 0)
            {
                this.curLightBlock = 0;
                this.curLightSky = 0xF0;
            }
            else
            {
                this.curLightBlock = packed & 0xFFFF;
                this.curLightSky = (packed >> 16) & 0xFFFF;
            }
        }


        void beginUnit()
        {
            this.quadVerts = 0;
            this.blockMark = 0;
            this.pendingVertex = false;
        }


        void markBlock()
        {
            this.commit();
            this.blockMark = this.quadVerts;
        }


        interface FaceKeep
        {
            boolean keep(int dx, int dy, int dz);
        }


        void filterBlock(FaceKeep keep)
        {
            this.commit();

            int w = this.blockMark;

            for (int q = this.blockMark; q + 3 < this.quadVerts; q += 4)
            {
                float nx = this.qn[q * 3];
                float ny = this.qn[q * 3 + 1];
                float nz = this.qn[q * 3 + 2];
                float ax = Math.abs(nx);
                float ay = Math.abs(ny);
                float az = Math.abs(nz);
                int dx = 0;
                int dy = 0;
                int dz = 0;

                if (ax >= ay && ax >= az)
                {
                    dx = nx >= 0F ? 1 : -1;
                }
                else if (ay >= az)
                {
                    dy = ny >= 0F ? 1 : -1;
                }
                else
                {
                    dz = nz >= 0F ? 1 : -1;
                }

                if (!keep.keep(dx, dy, dz))
                {
                    continue;
                }

                if (w != q)
                {
                    System.arraycopy(this.qp, q * 3, this.qp, w * 3, 12);
                    System.arraycopy(this.qc, q * 4, this.qc, w * 4, 16);
                    System.arraycopy(this.qu, q * 2, this.qu, w * 2, 8);
                    System.arraycopy(this.qn, q * 3, this.qn, w * 3, 12);
                    System.arraycopy(this.ql, q * 2, this.ql, w * 2, 8);
                }

                w += 4;
            }

            this.quadVerts = w;
        }


        void endUnit(float cx, float cy, float cz)
        {
            this.commit();

            int[] order = {0, 1, 2, 2, 3, 0};

            for (int q = 0; q + 3 < this.quadVerts; q += 4)
            {
                for (int k : order)
                {
                    int i = q + k;

                    this.ensure();

                    int o = this.tris;

                    this.pos[o * 3] = this.qp[i * 3] - cx;
                    this.pos[o * 3 + 1] = this.qp[i * 3 + 1] - cy;
                    this.pos[o * 3 + 2] = this.qp[i * 3 + 2] - cz;
                    this.col[o * 4] = this.qc[i * 4];
                    this.col[o * 4 + 1] = this.qc[i * 4 + 1];
                    this.col[o * 4 + 2] = this.qc[i * 4 + 2];
                    this.col[o * 4 + 3] = this.qc[i * 4 + 3];
                    this.uv[o * 2] = this.qu[i * 2];
                    this.uv[o * 2 + 1] = this.qu[i * 2 + 1];
                    this.nrm[o * 3] = this.qn[i * 3];
                    this.nrm[o * 3 + 1] = this.qn[i * 3 + 1];
                    this.nrm[o * 3 + 2] = this.qn[i * 3 + 2];
                    this.lit[o * 2] = this.ql[i * 2];
                    this.lit[o * 2 + 1] = this.ql[i * 2 + 1];
                    this.tris++;
                }
            }

            this.quadVerts = 0;
        }


        private void ensure()
        {
            if (this.tris * 3 == this.pos.length)
            {
                this.pos = grow(this.pos);
                this.col = grow(this.col);
                this.uv = grow(this.uv);
                this.nrm = grow(this.nrm);
                this.lit = grow(this.lit);
            }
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


        int[] lights()
        {
            return Arrays.copyOf(this.lit, this.tris * 2);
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

            if (this.quadVerts * 3 >= this.qp.length)
            {
                this.qp = grow(this.qp);
                this.qc = grow(this.qc);
                this.qu = grow(this.qu);
                this.qn = grow(this.qn);
                this.ql = grow(this.ql);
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
            this.ql[i * 2] = this.curLightBlock;
            this.ql[i * 2 + 1] = this.curLightSky;
            this.quadVerts++;
            this.pendingVertex = false;
        }


        private static float[] grow(float[] a)
        {
            float[] b = new float[a.length * 2];

            System.arraycopy(a, 0, b, 0, a.length);

            return b;
        }


        private static int[] grow(int[] a)
        {
            int[] b = new int[a.length * 2];

            System.arraycopy(a, 0, b, 0, a.length);

            return b;
        }
    }
}
