package mchorse.bbs_mod.vfx.destruction;

import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.util.math.BlockPos;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.function.IntFunction;

/**
 * GPU path for DestructionBoxForm: bakes rest geometry and per-block shatter attributes into a VAO
 * once and evaluates displacement + tumble in the {@code destruction_box} vertex shader.
 */
public class DestructionVAO
{
    private int aPosition;
    private int aColor;
    private int aUv0;
    private int aUv1;
    private int aUv2;
    private int aNormal;
    private int aOrig;
    private int aRand;
    private int aAxis;
    private int aMag;

    private int vao;
    private int posBuffer;
    private int colorBuffer;
    private int uvBuffer;
    private int normalBuffer;
    private int origBuffer;
    private int randBuffer;
    private int axisBuffer;
    private int magBuffer;
    private int count;
    private boolean built;


    public void build(DestructionBoxForm form, List<DestructionBlock> blocks)
    {
        this.buildCore(blocks, form::bakedRandomUnit, form::bakedSpin);
    }


    private void buildCore(List<DestructionBlock> blocks, IntFunction<Vector3f> randFn, IntFunction<Vector4f> spinFn)
    {
        this.delete();

        ShaderProgram shader = DestructionShader.PROGRAM;

        if (shader == null)
        {
            return;
        }

        int pid = shader.getGlRef();

        this.aPosition = GL20.glGetAttribLocation(pid, "Position");
        this.aColor = GL20.glGetAttribLocation(pid, "Color");
        this.aUv0 = GL20.glGetAttribLocation(pid, "UV0");
        this.aUv1 = GL20.glGetAttribLocation(pid, "UV1");
        this.aUv2 = GL20.glGetAttribLocation(pid, "UV2");
        this.aNormal = GL20.glGetAttribLocation(pid, "Normal");
        this.aOrig = GL20.glGetAttribLocation(pid, "BlockOrig");
        this.aRand = GL20.glGetAttribLocation(pid, "BlockRand");
        this.aAxis = GL20.glGetAttribLocation(pid, "SpinAxis");
        this.aMag = GL20.glGetAttribLocation(pid, "SpinMag");

        int n = blocks.size();
        float[] boX = new float[n];
        float[] boY = new float[n];
        float[] boZ = new float[n];
        float[] brX = new float[n];
        float[] brY = new float[n];
        float[] brZ = new float[n];
        float[] saX = new float[n];
        float[] saY = new float[n];
        float[] saZ = new float[n];
        float[] sMag = new float[n];

        RecordingConsumer rec = new RecordingConsumer();
        Provider provider = new Provider(rec);
        MatrixStack ms = new MatrixStack();

        for (int i = 0; i < n; i++)
        {
            DestructionBlock block = blocks.get(i);

            boX[i] = block.x.get();
            boY[i] = block.y.get();
            boZ[i] = block.z.get();

            Vector3f rand = randFn.apply(i);

            brX[i] = rand.x;
            brY[i] = rand.y;
            brZ[i] = rand.z;

            Vector4f spin = spinFn.apply(i);

            saX[i] = spin.x;
            saY[i] = spin.y;
            saZ[i] = spin.z;
            sMag[i] = spin.w;

            rec.currentBlock = i;

            ms.push();
            ms.translate(block.x.get(), block.y.get(), block.z.get());
            DestructionBlockDraw.draw(block.blockState(), block.tint.get(),
                block.blockState().getRenderingSeed(new BlockPos(block.x.get(), block.y.get(), block.z.get())),
                ms.peek(), provider, 0x00F000F0, OverlayTexture.DEFAULT_UV);
            ms.pop();
        }

        rec.flush();

        int quads = rec.count / 4;

        this.count = quads * 6;

        float[] pos = new float[this.count * 3];
        float[] col = new float[this.count * 4];
        float[] uv = new float[this.count * 2];
        float[] norm = new float[this.count * 3];
        float[] orig = new float[this.count * 3];
        float[] rnd = new float[this.count * 3];
        float[] axis = new float[this.count * 3];
        float[] mag = new float[this.count];

        this.triangulate(quads, rec, boX, boY, boZ, brX, brY, brZ, saX, saY, saZ, sMag,
            pos, col, uv, norm, orig, rnd, axis, mag);
        this.upload(pos, col, uv, norm, orig, rnd, axis, mag);
        this.built = true;
    }


    private void triangulate(int quads, RecordingConsumer rec,
        float[] boX, float[] boY, float[] boZ, float[] brX, float[] brY, float[] brZ,
        float[] saX, float[] saY, float[] saZ, float[] sMag,
        float[] pos, float[] col, float[] uv, float[] norm,
        float[] orig, float[] rnd, float[] axis, float[] mag)
    {
        int o = 0;

        for (int q = 0; q < quads; q++)
        {
            int base = q * 4;
            int b = rec.blockOf[base];
            int[] order = {base, base + 1, base + 2, base, base + 2, base + 3};

            for (int k = 0; k < 6; k++)
            {
                int v = order[k];

                pos[o * 3] = rec.px[v];
                pos[o * 3 + 1] = rec.py[v];
                pos[o * 3 + 2] = rec.pz[v];
                col[o * 4] = rec.cr[v];
                col[o * 4 + 1] = rec.cg[v];
                col[o * 4 + 2] = rec.cb[v];
                col[o * 4 + 3] = rec.ca[v];
                uv[o * 2] = rec.u[v];
                uv[o * 2 + 1] = rec.vv[v];
                norm[o * 3] = rec.nx[v];
                norm[o * 3 + 1] = rec.ny[v];
                norm[o * 3 + 2] = rec.nz[v];

                orig[o * 3] = boX[b];
                orig[o * 3 + 1] = boY[b];
                orig[o * 3 + 2] = boZ[b];
                rnd[o * 3] = brX[b];
                rnd[o * 3 + 1] = brY[b];
                rnd[o * 3 + 2] = brZ[b];
                axis[o * 3] = saX[b];
                axis[o * 3 + 1] = saY[b];
                axis[o * 3 + 2] = saZ[b];
                mag[o] = sMag[b];

                o++;
            }
        }
    }


    private void upload(float[] pos, float[] col, float[] uv, float[] norm,
        float[] orig, float[] rnd, float[] axis, float[] mag)
    {
        int prevVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(this.vao);

        this.posBuffer = attrib(this.aPosition, 3, pos);
        this.colorBuffer = attrib(this.aColor, 4, col);
        this.uvBuffer = attrib(this.aUv0, 2, uv);
        this.normalBuffer = attrib(this.aNormal, 3, norm);
        this.origBuffer = attrib(this.aOrig, 3, orig);
        this.randBuffer = attrib(this.aRand, 3, rnd);
        this.axisBuffer = attrib(this.aAxis, 3, axis);
        this.magBuffer = attrib(this.aMag, 1, mag);

        GL30.glBindVertexArray(prevVao);
        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    }


    private static int attrib(int location, int size, float[] data)
    {
        if (location < 0)
        {
            return -1;
        }

        int buffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(location, size, GL15.GL_FLOAT, false, 0, 0L);

        return buffer;
    }


    public boolean isBuilt()
    {
        return this.built;
    }


    public void render(DestructionBoxForm form, MatrixStack stack, int light, int overlay)
    {
        ShaderProgram shader = DestructionShader.PROGRAM;

        if (!this.built || this.count == 0 || shader == null)
        {
            return;
        }

        int prevVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevElem = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        RenderLayer layer = RenderLayer.getEntityCutout(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE);

        layer.startDrawing();

        ModelVAORenderer.setupUniforms(stack, shader);
        this.setShatterUniforms(form, shader);

        if (this.aUv1 >= 0)
        {
            GL30.glVertexAttribI2i(this.aUv1, overlay & 0xFFFF, overlay >> 16 & 0xFFFF);
        }

        if (this.aUv2 >= 0)
        {
            GL30.glVertexAttribI2i(this.aUv2, light & 0xFFFF, light >> 16 & 0xFFFF);
        }

        shader.bind();

        GL30.glBindVertexArray(this.vao);
        this.setArraysEnabled(true);
        GL30.glDrawArrays(GL30.GL_TRIANGLES, 0, this.count);
        this.setArraysEnabled(false);

        shader.unbind();

        GL30.glBindVertexArray(prevVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, prevElem);

        layer.endDrawing();
    }


    private void setArraysEnabled(boolean enabled)
    {
        int[] locs = {this.aPosition, this.aColor, this.aUv0, this.aNormal, this.aOrig, this.aRand, this.aAxis, this.aMag};

        for (int loc : locs)
        {
            if (loc >= 0)
            {
                if (enabled)
                {
                    GL30.glEnableVertexAttribArray(loc);
                }
                else
                {
                    GL30.glDisableVertexAttribArray(loc);
                }
            }
        }
    }


    private void setShatterUniforms(DestructionBoxForm form, ShaderProgram shader)
    {
        Vector3f point = form.point();
        Vector3f center = form.center();
        Vector3f dir = form.blastDir();
        float maxDist = form.maxDistanceToPoint(point);

        setF(shader, "uDestruction", form.destruction.get());
        setI(shader, "uPointMode", form.pointMode.get() ? 1 : 0);
        setF(shader, "uStagger", form.stagger.get());
        setI(shader, "uInvert", form.invertOrder.get() ? 1 : 0);
        setV3(shader, "uPoint", point);
        setF(shader, "uMaxDist", maxDist);
        setV3(shader, "uCenter", center);
        setV3(shader, "uDir", dir);
        setF(shader, "uDirStrength", form.dirStrength.get());
        setF(shader, "uRadialStrength", form.radialStrength.get());
        setF(shader, "uRandomAmount", form.randomAmount.get());
        setF(shader, "uRotationAmount", form.rotationAmount.get());
        setF(shader, "uPointStrength", form.pointStrength.get());
        setI(shader, "uPointAway", form.pointAway.get() ? 1 : 0);
    }


    private static void setF(ShaderProgram shader, String name, float value)
    {
        GlUniform u = shader.getUniform(name);

        if (u != null)
        {
            u.set(value);
        }
    }


    private static void setI(ShaderProgram shader, String name, int value)
    {
        GlUniform u = shader.getUniform(name);

        if (u != null)
        {
            u.set(value);
        }
    }


    private static void setV3(ShaderProgram shader, String name, Vector3f v)
    {
        GlUniform u = shader.getUniform(name);

        if (u != null)
        {
            u.set(v.x, v.y, v.z);
        }
    }


    public void delete()
    {
        if (!this.built)
        {
            return;
        }

        GL30.glDeleteVertexArrays(this.vao);
        deleteBuffer(this.posBuffer);
        deleteBuffer(this.colorBuffer);
        deleteBuffer(this.uvBuffer);
        deleteBuffer(this.normalBuffer);
        deleteBuffer(this.origBuffer);
        deleteBuffer(this.randBuffer);
        deleteBuffer(this.axisBuffer);
        deleteBuffer(this.magBuffer);
        this.built = false;
        this.count = 0;
    }


    private static void deleteBuffer(int buffer)
    {
        if (buffer > 0)
        {
            GL15.glDeleteBuffers(buffer);
        }
    }


    private static final class Provider implements VertexConsumerProvider
    {
        private final RecordingConsumer consumer;


        private Provider(RecordingConsumer consumer)
        {
            this.consumer = consumer;
        }


        @Override
        public VertexConsumer getBuffer(RenderLayer layer)
        {
            return this.consumer;
        }
    }


    private static final class RecordingConsumer implements VertexConsumer
    {
        private float[] px = new float[1024];
        private float[] py = new float[1024];
        private float[] pz = new float[1024];
        private float[] cr = new float[1024];
        private float[] cg = new float[1024];
        private float[] cb = new float[1024];
        private float[] ca = new float[1024];
        private float[] u = new float[1024];
        private float[] vv = new float[1024];
        private float[] nx = new float[1024];
        private float[] ny = new float[1024];
        private float[] nz = new float[1024];
        private int[] blockOf = new int[1024];
        private int count;
        private int currentBlock;

        private float tx;
        private float ty;
        private float tz;
        private float tcr;
        private float tcg;
        private float tcb;
        private float tca;
        private float tu;
        private float tv;
        private float tnx;
        private float tny;
        private float tnz;
        private boolean pendingVertex;
        private int stagedBlock;


        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            this.commit();
            this.tx = x;
            this.ty = y;
            this.tz = z;
            this.stagedBlock = this.currentBlock;
            this.pendingVertex = true;

            return this;
        }


        void flush()
        {
            this.commit();
        }


        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            this.tcr = red / 255F;
            this.tcg = green / 255F;
            this.tcb = blue / 255F;
            this.tca = alpha / 255F;

            return this;
        }


        @Override
        public VertexConsumer texture(float uu, float vvv)
        {
            this.tu = uu;
            this.tv = vvv;

            return this;
        }


        @Override
        public VertexConsumer overlay(int uu, int vvv)
        {
            return this;
        }


        @Override
        public VertexConsumer light(int uu, int vvv)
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

            if (this.count == this.px.length)
            {
                this.grow();
            }

            int i = this.count;

            this.px[i] = this.tx;
            this.py[i] = this.ty;
            this.pz[i] = this.tz;
            this.cr[i] = this.tcr;
            this.cg[i] = this.tcg;
            this.cb[i] = this.tcb;
            this.ca[i] = this.tca;
            this.u[i] = this.tu;
            this.vv[i] = this.tv;
            this.nx[i] = this.tnx;
            this.ny[i] = this.tny;
            this.nz[i] = this.tnz;
            this.blockOf[i] = this.stagedBlock;
            this.count++;
            this.pendingVertex = false;
        }


        private void grow()
        {
            int m = this.px.length * 2;

            this.px = grow(this.px, m);
            this.py = grow(this.py, m);
            this.pz = grow(this.pz, m);
            this.cr = grow(this.cr, m);
            this.cg = grow(this.cg, m);
            this.cb = grow(this.cb, m);
            this.ca = grow(this.ca, m);
            this.u = grow(this.u, m);
            this.vv = grow(this.vv, m);
            this.nx = grow(this.nx, m);
            this.ny = grow(this.ny, m);
            this.nz = grow(this.nz, m);

            int[] nb = new int[m];

            System.arraycopy(this.blockOf, 0, nb, 0, this.blockOf.length);
            this.blockOf = nb;
        }


        private static float[] grow(float[] a, int n)
        {
            float[] b = new float[n];

            System.arraycopy(a, 0, b, 0, a.length);

            return b;
        }
    }
}
