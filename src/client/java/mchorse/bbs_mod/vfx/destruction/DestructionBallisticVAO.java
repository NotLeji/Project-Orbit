package mchorse.bbs_mod.vfx.destruction;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.joml.Vector3f;
import org.lwjgl.opengl.ARBDrawInstanced;
import org.lwjgl.opengl.ARBInstancedArrays;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Instanced tier-C ballistic debris evaluated in {@code destruction_ballistic} vertex shader.
 */
public class DestructionBallisticVAO
{
    private static final int MAX_CACHED = 3;
    private static final LinkedHashMap<Long, DestructionBallisticVAO> CACHE = new LinkedHashMap<>(8, 0.75F, true);
    private static Boolean supported;

    private int aPosition;
    private int aColor;
    private int aUv0;
    private int aUv1;
    private int aUv2;
    private int aNormal;
    private int aOrig;
    private int aVel;
    private int aSpin;
    private int aMisc;
    private int aUvRect;
    private int aTint;

    private int vao = -1;
    private int cubePos;
    private int cubeColor;
    private int cubeUv;
    private int cubeNormal;
    private int instOrig;
    private int instVel;
    private int instSpin;
    private int instMisc;
    private int instUvRect;
    private int instTint;
    private int instances;

    private int unloadedColumns;
    private long builtAt;

    private float wEx;
    private float wEy;
    private float wEz;
    private float wStr;
    private float wFront = 25F;
    private float wDecay = 0.8F;
    private float wAmbX;
    private float wAmbZ;

    private final Vector3f windScratch = new Vector3f();


    public static boolean isSupported()
    {
        if (supported == null)
        {
            GLCapabilities caps = GL.getCapabilities();

            supported = (caps.OpenGL33 || caps.GL_ARB_instanced_arrays)
                && (caps.OpenGL31 || caps.GL_ARB_draw_instanced);

            if (!supported)
            {
                System.err.println("[bbsvfx] Destruction ballistic path unavailable: no instancing (GL33/ARB_instanced_arrays + GL31/ARB_draw_instanced) — falling back to the static shell");
            }
        }

        return supported;
    }


    public static DestructionBallisticVAO of(long key, DestructionBoxForm form, List<DestructionBlock> allBlocks,
        int[] tierC, float groundY, World world, double ox, double oy, double oz)
    {
        if (!isSupported())
        {
            return null;
        }

        DestructionBallisticVAO cached = CACHE.get(key);

        if (cached != null)
        {
            if (cached.unloadedColumns > 0 && world != null && System.currentTimeMillis() - cached.builtAt > 4000L)
            {
                CACHE.remove(key);
                cached.delete();
            }
            else
            {
                return cached;
            }
        }

        DestructionBallisticVAO built = new DestructionBallisticVAO();

        try
        {
            built.build(form, allBlocks, tierC, groundY, world, ox, oy, oz);
        }
        catch (Exception e)
        {
            System.err.println("[bbsvfx] Destruction ballistic VAO build failed: " + e);
            built.delete();

            return null;
        }

        CACHE.put(key, built);

        while (CACHE.size() > MAX_CACHED)
        {
            Map.Entry<Long, DestructionBallisticVAO> eldest = CACHE.entrySet().iterator().next();

            eldest.getValue().delete();
            CACHE.remove(eldest.getKey());
        }

        return built;
    }


    private void build(DestructionBoxForm form, List<DestructionBlock> allBlocks, int[] tierC, float groundY,
        World world, double ox, double oy, double oz)
    {
        if (DestructionShader.BALLISTIC == null)
        {
            throw new IllegalStateException("destruction_ballistic shader not registered");
        }

        if (form instanceof ExplosionForm explosion)
        {
            Vector3f epic = form.point();

            this.wEx = epic.x;
            this.wEy = epic.y;
            this.wEz = epic.z;
            this.wStr = explosion.windStrength.get();
            this.wFront = Math.max(1e-4F, explosion.windFrontSpeed.get());
            this.wDecay = Math.max(0.05F, explosion.windDecay.get());
            this.wAmbX = explosion.windAmbientX();
            this.wAmbZ = explosion.windAmbientZ();
        }

        Long2IntOpenHashMap colFloor = buildColFloor(allBlocks);
        int n = tierC.length;
        float[] orig = new float[n * 3];
        float[] vel = new float[n * 3];
        float[] spin = new float[n * 4];
        float[] misc = new float[n * 2];
        float[] uvRect = new float[n * 4];
        float[] tint = new float[n * 4];

        this.fillInstances(form, allBlocks, tierC, groundY, world, ox, oy, oz, colFloor, orig, vel, spin, misc, uvRect, tint);
        this.instances = n;
        this.resolveAttributes();
        this.logStats(n, misc);
        this.uploadBuffers(orig, vel, spin, misc, uvRect, tint);
    }


    private static Long2IntOpenHashMap buildColFloor(List<DestructionBlock> allBlocks)
    {
        Long2IntOpenHashMap colFloor = new Long2IntOpenHashMap(Math.max(16, allBlocks.size() / 8));

        colFloor.defaultReturnValue(Integer.MIN_VALUE);

        for (DestructionBlock block : allBlocks)
        {
            long col = ((long) block.x.get() << 32) ^ (block.z.get() & 0xFFFFFFFFL);
            int floor = colFloor.get(col);
            int y = block.y.get();

            if (floor == Integer.MIN_VALUE || y < floor)
            {
                colFloor.put(col, y);
            }
        }

        return colFloor;
    }


    private void fillInstances(DestructionBoxForm form, List<DestructionBlock> allBlocks, int[] tierC, float groundY,
        World world, double ox, double oy, double oz, Long2IntOpenHashMap colFloor,
        float[] orig, float[] vel, float[] spin, float[] misc, float[] uvRect, float[] tint)
    {
        int n = tierC.length;
        float gravity = form.physGravity.get();
        Vector3f center = form.center();
        Vector3f scratch = new Vector3f();
        MinecraftClient mc = MinecraftClient.getInstance();

        for (int k = 0; k < n; k++)
        {
            int i = tierC[k];
            DestructionBlock block = allBlocks.get(i);
            float bx = block.x.get();
            float by = block.y.get();
            float bz = block.z.get();

            orig[k * 3] = bx;
            orig[k * 3 + 1] = by;
            orig[k * 3 + 2] = bz;

            scratch.set(bx, by, bz);

            Vector3f v = form.initialVelocity(i, scratch, center);

            vel[k * 3] = v.x;
            vel[k * 3 + 1] = v.y;
            vel[k * 3 + 2] = v.z;

            Vector3f ang = form.initialAngularVelocity(i);
            float rate = ang.length();

            if (rate > 1e-5F)
            {
                spin[k * 4] = ang.x / rate;
                spin[k * 4 + 1] = ang.y / rate;
                spin[k * 4 + 2] = ang.z / rate;
                spin[k * 4 + 3] = rate;
            }
            else
            {
                spin[k * 4 + 1] = 1F;
            }

            misc[k * 2] = this.findLandTime(bx, by, bz, v, gravity, colFloor, world, ox, oy, oz, groundY);

            int hh = (i ^ 0x9e3779b9) * 0x85ebca6b;

            hh ^= hh >>> 13;
            misc[k * 2 + 1] = (hh & 0xFFFF) / (float) 0xFFFF;

            Sprite sprite = mc.getBlockRenderManager().getModels().getModelParticleSprite(block.blockState());

            uvRect[k * 4] = sprite.getMinU();
            uvRect[k * 4 + 1] = sprite.getMinV();
            uvRect[k * 4 + 2] = sprite.getMaxU() - sprite.getMinU();
            uvRect[k * 4 + 3] = sprite.getMaxV() - sprite.getMinV();

            int t = block.tint.get();

            if (t >= 0)
            {
                tint[k * 4] = (t >> 16 & 255) / 255F;
                tint[k * 4 + 1] = (t >> 8 & 255) / 255F;
                tint[k * 4 + 2] = (t & 255) / 255F;
                tint[k * 4 + 3] = 1F;
            }
            else
            {
                tint[k * 4] = 1F;
                tint[k * 4 + 1] = 1F;
                tint[k * 4 + 2] = 1F;
                tint[k * 4 + 3] = 1F;
            }
        }
    }


    private float findLandTime(float bx, float by, float bz, Vector3f v, float gravity,
        Long2IntOpenHashMap colFloor, World world, double ox, double oy, double oz, float groundY)
    {
        if (gravity <= 1e-5F)
        {
            return 1e9F;
        }

        float tCap = Math.min(12F, landTime(by, v.y, gravity, groundY - 96F));
        float prev = 0F;

        for (float tt = 0.15F; tt <= tCap; tt += 0.15F)
        {
            if (this.trajectoryBelowGround(bx, by, bz, v, gravity, tt, colFloor, world, ox, oy, oz, groundY))
            {
                float lo = prev;
                float hi = tt;

                for (int r = 0; r < 3; r++)
                {
                    float mid = (lo + hi) * 0.5F;

                    if (this.trajectoryBelowGround(bx, by, bz, v, gravity, mid, colFloor, world, ox, oy, oz, groundY))
                    {
                        hi = mid;
                    }
                    else
                    {
                        lo = mid;
                    }
                }

                return hi;
            }

            prev = tt;
        }

        return 1e9F;
    }


    private void resolveAttributes()
    {
        int program = DestructionShader.BALLISTIC.getGlRef();

        this.aPosition = GL20.glGetAttribLocation(program, "Position");
        this.aColor = GL20.glGetAttribLocation(program, "Color");
        this.aUv0 = GL20.glGetAttribLocation(program, "UV0");
        this.aUv1 = GL20.glGetAttribLocation(program, "UV1");
        this.aUv2 = GL20.glGetAttribLocation(program, "UV2");
        this.aNormal = GL20.glGetAttribLocation(program, "Normal");
        this.aOrig = GL20.glGetAttribLocation(program, "IOrig");
        this.aVel = GL20.glGetAttribLocation(program, "IVel");
        this.aSpin = GL20.glGetAttribLocation(program, "ISpin");
        this.aMisc = GL20.glGetAttribLocation(program, "IMisc");
        this.aUvRect = GL20.glGetAttribLocation(program, "IUvRect");
        this.aTint = GL20.glGetAttribLocation(program, "ITint");

        if (this.aOrig < 0 || this.aVel < 0 || this.aSpin < 0 || this.aMisc < 0 || this.aUvRect < 0 || this.aTint < 0)
        {
            throw new IllegalStateException("instance attribute missing in destruction_ballistic (locations: "
                + this.aOrig + "," + this.aVel + "," + this.aSpin + "," + this.aMisc + "," + this.aUvRect + "," + this.aTint + ")");
        }
    }


    private void logStats(int n, float[] misc)
    {
        float tMin = Float.POSITIVE_INFINITY;
        float tMax = 0F;
        double tSum = 0D;
        int flyOff = 0;

        for (int k = 0; k < n; k++)
        {
            float tl = misc[k * 2];

            if (tl >= 1e8F)
            {
                flyOff++;

                continue;
            }

            tMin = Math.min(tMin, tl);
            tMax = Math.max(tMax, tl);
            tSum += tl;
        }

        this.builtAt = System.currentTimeMillis();

        System.out.println("[bbsvfx] ballistic VBO: " + n + " instances, tLand min/avg/max = "
            + String.format("%.2f/%.2f/%.2f", tMin, n > flyOff ? tSum / (n - flyOff) : 0D, tMax)
            + "s, flyOff = " + flyOff + ", unloaded cols = " + this.unloadedColumns
            + (this.unloadedColumns > 0 ? " (provisional, will rebuild)" : ""));
    }


    private void uploadBuffers(float[] orig, float[] vel, float[] spin, float[] misc, float[] uvRect, float[] tint)
    {
        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(this.vao);

        float[][] cube = unitCube();

        this.cubePos = attrib(this.aPosition, 3, cube[0], 0);
        this.cubeColor = attrib(this.aColor, 4, cube[1], 0);
        this.cubeUv = attrib(this.aUv0, 2, cube[2], 0);
        this.cubeNormal = attrib(this.aNormal, 3, cube[3], 0);

        this.instOrig = attrib(this.aOrig, 3, orig, 1);
        this.instVel = attrib(this.aVel, 3, vel, 1);
        this.instSpin = attrib(this.aSpin, 4, spin, 1);
        this.instMisc = attrib(this.aMisc, 2, misc, 1);
        this.instUvRect = attrib(this.aUvRect, 4, uvRect, 1);
        this.instTint = attrib(this.aTint, 4, tint, 1);

        GL30.glBindVertexArray(previousVao);
        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    }


    private Vector3f windDisp(float bx, float by, float bz, float t, Vector3f out)
    {
        float rx = bx + 0.5F - this.wEx;
        float ry = by + 0.5F - this.wEy;
        float rz = bz + 0.5F - this.wEz;
        float d = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        float tw = Math.max(t - d / this.wFront, 0F);
        float wmag = this.wStr * this.wDecay * (tw - this.wDecay * (1F - (float) Math.exp(-tw / this.wDecay)));

        if (d > 1e-4F)
        {
            out.set(rx / d * wmag, ry / d * wmag, rz / d * wmag);
        }
        else
        {
            out.set(0F, wmag, 0F);
        }

        out.x += 0.5F * this.wAmbX * t * t;
        out.z += 0.5F * this.wAmbZ * t * t;

        return out;
    }


    private boolean trajectoryBelowGround(float bx, float by, float bz, Vector3f v, float gravity, float t,
        Long2IntOpenHashMap colFloor, World world, double ox, double oy, double oz, float groundY)
    {
        Vector3f wd = this.wStr != 0F || this.wAmbX != 0F || this.wAmbZ != 0F
            ? this.windDisp(bx, by, bz, t, this.windScratch)
            : this.windScratch.set(0F, 0F, 0F);
        float y = by + v.y * t - 0.5F * gravity * t * t + wd.y;
        float lx = bx + 0.5F + v.x * t + wd.x;
        float lz = bz + 0.5F + v.z * t + wd.z;
        long col = ((long) (int) Math.floor(lx) << 32) ^ ((int) Math.floor(lz) & 0xFFFFFFFFL);
        int cut = colFloor.get(col);
        float ground;

        if (cut != Integer.MIN_VALUE)
        {
            ground = cut;
        }
        else if (world != null)
        {
            int wx = (int) Math.floor(ox + lx);
            int wz = (int) Math.floor(oz + lz);
            int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz);

            if (top <= world.getBottomY() + 1)
            {
                this.unloadedColumns++;
                ground = groundY;
            }
            else
            {
                ground = (float) (top - oy);
            }
        }
        else
        {
            ground = groundY;
        }

        return y <= ground;
    }


    static float landTime(float y0, float vy, float g, float groundY)
    {
        if (g <= 1e-5F)
        {
            return 1e9F;
        }

        float drop = Math.max(0F, y0 - groundY);
        float disc = vy * vy + 2F * g * drop;

        return (vy + (float) Math.sqrt(disc)) / g;
    }


    private static int attrib(int location, int size, float[] data, int divisor)
    {
        if (location < 0)
        {
            return -1;
        }

        int buffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(location, size, GL15.GL_FLOAT, false, 0, 0L);

        if (divisor > 0)
        {
            if (GL.getCapabilities().OpenGL33)
            {
                GL33.glVertexAttribDivisor(location, divisor);
            }
            else
            {
                ARBInstancedArrays.glVertexAttribDivisorARB(location, divisor);
            }
        }

        return buffer;
    }


    public void render(MatrixStack stack, float time, float gravity, float bounce, int light, int overlay)
    {
        ShaderProgram shader = DestructionShader.BALLISTIC;

        if (this.vao == -1 || this.instances == 0 || shader == null)
        {
            return;
        }

        int prevVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevElem = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        RenderLayer layer = RenderLayer.getEntityCutout(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE);

        layer.startDrawing();

        ModelVAORenderer.setupUniforms(stack, shader);
        setF(shader, "uTime", time);
        setF(shader, "uGravity", gravity);
        setF(shader, "uBounce", bounce);

        GlUniform epicenter = shader.getUniform("uEpicenter");

        if (epicenter != null)
        {
            epicenter.set(this.wEx, this.wEy, this.wEz);
        }

        setF(shader, "uWindStr", this.wStr);
        setF(shader, "uWindFront", this.wFront);
        setF(shader, "uWindDecay", this.wDecay);

        GlUniform ambient = shader.getUniform("uWindAmb");

        if (ambient != null)
        {
            ambient.set(this.wAmbX, this.wAmbZ);
        }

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

        if (GL.getCapabilities().OpenGL31)
        {
            GL31.glDrawArraysInstanced(GL30.GL_TRIANGLES, 0, 36, this.instances);
        }
        else
        {
            ARBDrawInstanced.glDrawArraysInstancedARB(GL30.GL_TRIANGLES, 0, 36, this.instances);
        }

        this.setArraysEnabled(false);

        shader.unbind();

        GL30.glBindVertexArray(prevVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, prevElem);

        layer.endDrawing();
    }


    private void setArraysEnabled(boolean enabled)
    {
        int[] locations = {this.aPosition, this.aColor, this.aUv0, this.aNormal,
            this.aOrig, this.aVel, this.aSpin, this.aMisc, this.aUvRect, this.aTint};

        for (int location : locations)
        {
            if (location >= 0)
            {
                if (enabled)
                {
                    GL30.glEnableVertexAttribArray(location);
                }
                else
                {
                    GL30.glDisableVertexAttribArray(location);
                }
            }
        }
    }


    private static void setF(ShaderProgram shader, String name, float value)
    {
        GlUniform u = shader.getUniform(name);

        if (u != null)
        {
            u.set(value);
        }
    }


    public void delete()
    {
        if (this.vao != -1)
        {
            GL30.glDeleteVertexArrays(this.vao);
            deleteBuffer(this.cubePos);
            deleteBuffer(this.cubeColor);
            deleteBuffer(this.cubeUv);
            deleteBuffer(this.cubeNormal);
            deleteBuffer(this.instOrig);
            deleteBuffer(this.instVel);
            deleteBuffer(this.instSpin);
            deleteBuffer(this.instMisc);
            deleteBuffer(this.instUvRect);
            deleteBuffer(this.instTint);
            this.vao = -1;
        }
    }


    private static void deleteBuffer(int buffer)
    {
        if (buffer > 0)
        {
            GL15.glDeleteBuffers(buffer);
        }
    }


    private static float[][] unitCube()
    {
        float[][] faces = {
            {0F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 1F, 0F, 0F, 1F, 0F, -1F, 0F, 0.5F},
            {0F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 1.0F},
            {1F, 1F, 0F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 0F, 0F, 0F, -1F, 0.8F},
            {0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 1F, 0.8F},
            {0F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, -1F, 0F, 0F, 0.6F},
            {1F, 1F, 1F, 1F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 1F, 0F, 0F, 0.6F}
        };
        float[][] uvs = {
            {0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F},
            {0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F},
            {0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F},
            {0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F},
            {0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F},
            {0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F}
        };

        int[] order = {0, 1, 2, 0, 2, 3};
        float[] pos = new float[36 * 3];
        float[] col = new float[36 * 4];
        float[] uv = new float[36 * 2];
        float[] nrm = new float[36 * 3];
        int o = 0;

        for (int f = 0; f < 6; f++)
        {
            float[] face = faces[f];
            float shade = face[15];

            for (int k : order)
            {
                pos[o * 3] = face[k * 3];
                pos[o * 3 + 1] = face[k * 3 + 1];
                pos[o * 3 + 2] = face[k * 3 + 2];
                col[o * 4] = shade;
                col[o * 4 + 1] = shade;
                col[o * 4 + 2] = shade;
                col[o * 4 + 3] = 1F;
                uv[o * 2] = uvs[f][k * 2];
                uv[o * 2 + 1] = uvs[f][k * 2 + 1];
                nrm[o * 3] = face[12];
                nrm[o * 3 + 1] = face[13];
                nrm[o * 3 + 2] = face[14];
                o++;
            }
        }

        return new float[][] {pos, col, uv, nrm};
    }
}
