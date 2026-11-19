package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL33;

import java.util.List;

/**
 * Billboarded dust motes drifting inside light cones and illuminated volumes.
 */
public final class DustPass
{
    private static final int ORBS_PER_LIGHT = 28;
    private static final int MAX_DUST_LIGHTS = 6;

    private static ShaderProgram shader;


    /**
     * Registers the loaded dust billboard shader program.
     */
    public static void setShader(ShaderProgram program)
    {
        shader = program;
    }


    /**
     * Returns whether {@code light} emits volumetric dust motes.
     */
    public static boolean eligible(Light light)
    {
        return light.dust > 0.005F
            && (light.type == Light.Type.POINT || light.type == Light.Type.SPOT || light.type == Light.Type.AREA);
    }


    /**
     * Returns whether any light in {@code lights} emits volumetric dust motes.
     */
    public static boolean hasEligible(List<Light> lights)
    {
        if (lights == null || lights.isEmpty())
        {
            return false;
        }

        for (Light light : lights)
        {
            if (eligible(light))
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Draws dust motes for eligible lights in post-world composition.
     */
    public static void draw(List<Light> lights, Matrix4f viewProj, Vec3d cameraPos,
        int depthTexture, int width, int height, float timeSec)
    {
        if (!hasEligible(lights))
        {
            return;
        }

        if (shader == null)
        {
            shader = BBSShaders.getLightDustProgram();
        }

        if (shader == null)
        {
            return;
        }

        boolean maskHand = !IrisCompat.packInUse() && !BBSRendering.isIrisShadersEnabled();

        if (maskHand)
        {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(false);
        }

        float aspect = height > 0 ? (float) width / (float) height : 1.777F;
        float projY = Math.abs(viewProj.m11());
        int budget = MAX_DUST_LIGHTS;
        boolean bound = false;

        for (Light light : lights)
        {
            if (!eligible(light) || budget <= 0)
            {
                continue;
            }

            if (!bound)
            {
                shader.addSampler("DepthSampler", depthTexture);
                shader.bind();

                int location = GlUniform.getUniformLocation(shader.getGlRef(), "DepthSampler");

                if (location >= 0)
                {
                    GlUniform.uniform1(location, 0);
                }

                GL33.glBindSampler(0, 0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTexture);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                GlStateManager._bindTexture(depthTexture);
                RenderSystem.setShader(() -> shader);
                bound = true;
            }

            budget--;
            drawLight(light, viewProj, cameraPos, timeSec, aspect, projY);
        }

        if (maskHand)
        {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
    }


    private static void drawLight(Light light, Matrix4f viewProj, Vec3d cameraPos,
        float timeSec, float aspect, float projY)
    {
        Vector3f fwd = new Vector3f(light.dirX, light.dirY, light.dirZ);

        if (fwd.lengthSquared() < 1e-6F)
        {
            fwd.set(0F, -1F, 0F);
        }
        else
        {
            fwd.normalize();
        }

        Vector3f up = new Vector3f(light.upX, light.upY, light.upZ);

        if (up.lengthSquared() < 1e-6F)
        {
            up = Math.abs(fwd.y) > 0.9F ? new Vector3f(1F, 0F, 0F) : new Vector3f(0F, 1F, 0F);
        }

        Vector3f right = new Vector3f(fwd).cross(up).normalize();

        up = new Vector3f(right).cross(fwd).normalize();

        float length = Math.min(light.range, 32F);

        for (int i = 0; i < ORBS_PER_LIGHT; i++)
        {
            float h1 = hash(i, 1);
            float h2 = hash(i, 2);
            float h3 = hash(i, 3);
            float h4 = hash(i, 4);
            float h5 = hash(i, 5);
            float sway = (float) Math.sin(timeSec * (0.3F + 0.4F * h3) + h1 * 40F);
            Vector3f pos;

            if (light.type == Light.Type.POINT)
            {
                float z = h2 * 2F - 1F;
                float a = h3 * 6.2832F;
                float rr = (float) Math.sqrt(Math.max(0F, 1F - z * z));
                float dist = (0.15F + 0.85F * h1 + sway * 0.05F) * Math.min(light.range, 12F);

                pos = new Vector3f(rr * (float) Math.cos(a), z, rr * (float) Math.sin(a)).mul(dist);
            }
            else
            {
                float dist = (0.05F + 0.95F * h1 + sway * 0.04F) * length;
                float coneR;

                if (light.type == Light.Type.SPOT)
                {
                    float sinOuter = (float) Math.sqrt(Math.max(0F, 1F - light.cosOuter * light.cosOuter));

                    coneR = sinOuter / Math.max(light.cosOuter, 0.05F) * dist * 0.85F;
                }
                else
                {
                    coneR = Math.max(light.width, 0.3F) * 0.6F;
                }

                float ang = h2 * 6.2832F;
                float lat = (float) Math.sqrt(h4) * coneR;

                pos = new Vector3f(fwd).mul(dist)
                    .add(new Vector3f(right).mul((float) Math.cos(ang) * lat))
                    .add(new Vector3f(up).mul((float) Math.sin(ang) * lat));
            }

            float wob = timeSec * (0.5F + h5) + h2 * 40F;

            pos.add(new Vector3f(right).mul((float) Math.sin(wob) * 0.05F))
                .add(new Vector3f(up).mul((float) Math.cos(wob * 0.83F) * 0.05F));

            Vector4f clip = new Vector4f(
                (float) (light.x + pos.x - cameraPos.x),
                (float) (light.y + pos.y - cameraPos.y),
                (float) (light.z + pos.z - cameraPos.z),
                1F);

            viewProj.transform(clip);

            if (clip.w <= 0.05F)
            {
                continue;
            }

            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            float u = ndcX * 0.5F + 0.5F;
            float v = ndcY * 0.5F + 0.5F;
            float depth01 = clip.z / clip.w * 0.5F + 0.5F;

            if (u < -0.1F || u > 1.1F || v < -0.1F || v > 1.1F)
            {
                continue;
            }

            float worldR = (0.035F + h5 * 0.05F) / 1.5F * light.dustSize;
            float sizeY = worldR * projY / clip.w;
            float sizeX = sizeY / aspect;

            if (sizeY < 0.0004F)
            {
                continue;
            }

            float s = (float) Math.sin(timeSec * 2D + h1 * 91D);
            float tw = 0.35F + 0.65F * s * s;
            float alpha = light.dust * tw * 0.85F;

            setVec4("OrbScreen", u, v, depth01, alpha);
            setVec3("OrbColor", light.r, light.g, light.b);
            drawQuad(ndcX, ndcY, sizeX, sizeY);
        }
    }


    private static void drawQuad(float cx, float cy, float sx, float sy)
    {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder buffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

        buffer.vertex(cx - sx, cy - sy, 0F).texture(0F, 0F);
        buffer.vertex(cx + sx, cy - sy, 0F).texture(1F, 0F);
        buffer.vertex(cx + sx, cy + sy, 0F).texture(1F, 1F);
        buffer.vertex(cx - sx, cy + sy, 0F).texture(0F, 1F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private static void setVec3(String name, float x, float y, float z)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z);
        }
    }


    private static void setVec4(String name, float x, float y, float z, float w)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }


    private static float hash(int i, int salt)
    {
        int h = (i * 73856093) ^ (salt * 19349663);

        h ^= h >>> 13;
        h *= 0x85ebca6b;
        h ^= h >>> 16;

        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }


    private DustPass()
    {}
}
