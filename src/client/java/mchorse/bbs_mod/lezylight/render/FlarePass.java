package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.lezylight.Light;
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
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL33;

import java.util.List;

/**
 * Procedural depth-occluded lens flares drawn additively over the final frame.
 */
public final class FlarePass
{
    private static final int MAX_FLARES = 8;

    private static ShaderProgram shader;


    /**
     * Registers the loaded flare shader program.
     */
    public static void setShader(ShaderProgram program)
    {
        shader = program;
    }


    /**
     * Returns whether {@code light} carries an enabled lens flare.
     */
    public static boolean eligible(Light light)
    {
        return light.flare > 0.005F && light.type != Light.Type.AMBIENT;
    }


    /**
     * Returns whether any light in {@code lights} carries an enabled lens flare.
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
     * Renders depth-occluded lens flares for eligible lights in the frame.
     */
    public static void draw(List<Light> lights, Matrix4f viewProj, Vec3d cameraPos,
        int depthTexture, int width, int height)
    {
        if (!hasEligible(lights))
        {
            return;
        }

        if (shader == null)
        {
            shader = BBSShaders.getLightFlareProgram();
        }

        if (shader == null)
        {
            return;
        }

        int budget = MAX_FLARES;
        float aspect = height > 0 ? (float) width / (float) height : 1.777F;
        boolean bound = false;

        for (Light light : lights)
        {
            if (!eligible(light) || budget <= 0)
            {
                continue;
            }

            Vector4f clip = new Vector4f(
                (float) (light.x - cameraPos.x),
                (float) (light.y - cameraPos.y),
                (float) (light.z - cameraPos.z),
                1F);

            viewProj.transform(clip);

            if (clip.w <= 0.05F)
            {
                continue;
            }

            float u = clip.x / clip.w * 0.5F + 0.5F;
            float v = clip.y / clip.w * 0.5F + 0.5F;
            float depth01 = clip.z / clip.w * 0.5F + 0.5F;

            if (u < -0.35F || u > 1.35F || v < -0.35F || v > 1.35F)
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
                bound = true;
            }

            budget--;
            setVec4("FlareScreen", u, v, depth01, aspect);
            setVec4("FlareParams", light.flare, light.flareStyle, Light.effectClock(), 0F);
            setVec3("FlareColor", light.r, light.g, light.b);
            RenderSystem.setShader(() -> shader);
            drawQuad();
        }
    }


    private static void drawQuad()
    {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder buffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);

        buffer.vertex(-1F, -1F, 0F);
        buffer.vertex(1F, -1F, 0F);
        buffer.vertex(1F, 1F, 0F);
        buffer.vertex(-1F, 1F, 0F);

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


    private FlarePass()
    {}
}
