package mchorse.bbs_mod.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.render.RenderPassHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/**
 * Client-side night vision: maximum world brightness without a status effect, its potion swirl
 * particles, its HUD icon or brightening the night sky/fog.
 *
 * <p>In vanilla rendering, only {@code LightmapTextureManager} receives the night vision boost so
 * world blocks and entities are bright while {@code BackgroundRenderer} keeps sky and fog dark.
 * When an Iris shaderpack is active, a depth-gated post-pass brightens world geometry
 * ({@code depth < 0.9999}) while leaving sky pixels untouched.</p>
 */
public final class NightVision
{
    private static final String VERT_SRC = "#version 150\n"
        + "out vec2 v_uv;\n"
        + "void main()\n"
        + "{\n"
        + "    vec2 pos = vec2((gl_VertexID == 1) ? 3.0 : -1.0, (gl_VertexID == 2) ? 3.0 : -1.0);\n"
        + "    v_uv = pos * 0.5 + 0.5;\n"
        + "    gl_Position = vec4(pos, 0.0, 1.0);\n"
        + "}\n";

    private static final String FRAG_SRC = "#version 150\n"
        + "uniform sampler2D u_color;\n"
        + "uniform sampler2D u_depth;\n"
        + "in vec2 v_uv;\n"
        + "out vec4 fragColor;\n"
        + "void main()\n"
        + "{\n"
        + "    vec4 src = texture(u_color, v_uv);\n"
        + "    float depth = texture(u_depth, v_uv).r;\n"
        + "    if (depth >= 0.9999)\n"
        + "    {\n"
        + "        fragColor = src;\n"
        + "        return;\n"
        + "    }\n"
        + "    vec3 c = max(src.rgb, vec3(0.0));\n"
        + "    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));\n"
        + "    float target = pow(max(luma, 0.001), 0.30);\n"
        + "    float gain = min(target / max(luma, 0.001), 18.0);\n"
        + "    float floorLift = 0.06 * (1.0 - smoothstep(0.0, 0.25, luma));\n"
        + "    vec3 lifted = c * gain + vec3(floorLift);\n"
        + "    float peak = max(lifted.r, max(lifted.g, lifted.b));\n"
        + "    if (peak > 1.0)\n"
        + "    {\n"
        + "        lifted /= peak;\n"
        + "    }\n"
        + "    fragColor = vec4(lifted, src.a);\n"
        + "}\n";

    private static SimpleFramebuffer depthCopy;
    private static SimpleFramebuffer colorCopy;
    private static boolean depthCaptured;
    private static boolean shaderInit;
    private static int program;
    private static int emptyVao;
    private static int uColor = -1;
    private static int uDepth = -1;


    /** Whether the fullbright setting is on. */
    public static boolean isEnabled()
    {
        return BBSSettings.editorNightVision != null && Boolean.TRUE.equals(BBSSettings.editorNightVision.get());
    }


    public static void setEnabled(boolean value)
    {
        if (BBSSettings.editorNightVision == null)
        {
            return;
        }

        BBSSettings.editorNightVision.set(value);

        MinecraftClient mc = MinecraftClient.getInstance();

        /* The lightmap only rebuilds on a tick; without this the scene stays dark until one passes. */
        if (mc != null && mc.gameRenderer != null)
        {
            mc.gameRenderer.getLightmapTextureManager().tick();
        }
    }


    public static void toggle()
    {
        setEnabled(!isEnabled());
    }


    /**
     * Snapshots the live world depth buffer before Iris finalizes post-processing so the
     * post-pass can distinguish world geometry from the sky.
     */
    public static void captureDepth()
    {
        depthCaptured = false;

        if (!isEnabled() || !isShaderActive())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer main = mc != null ? mc.getFramebuffer() : null;

        if (main == null || main.textureWidth <= 0 || main.textureHeight <= 0)
        {
            return;
        }

        depthCopy = RenderPassHelper.ensureFramebuffer(depthCopy, main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int source = prevDraw != 0 ? prevDraw : main.fbo;

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, depthCopy.fbo);
        GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
            0, 0, depthCopy.textureWidth, depthCopy.textureHeight,
            GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        depthCaptured = true;
    }


    /**
     * Brightens non-sky pixels in the finished main framebuffer when an Iris shaderpack is active.
     */
    public static void applyShaderPass()
    {
        if (!depthCaptured)
        {
            return;
        }

        depthCaptured = false;

        if (!isEnabled() || !isShaderActive() || depthCopy == null)
        {
            return;
        }

        ensureShader();

        if (program == 0 || emptyVao == 0)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer main = mc != null ? mc.getFramebuffer() : null;

        if (main == null || main.textureWidth <= 0 || main.textureHeight <= 0)
        {
            return;
        }

        colorCopy = RenderPassHelper.ensureFramebuffer(colorCopy, main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, colorCopy.fbo);
        GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
            0, 0, colorCopy.textureWidth, colorCopy.textureHeight,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.fbo);
        RenderSystem.viewport(0, 0, main.textureWidth, main.textureHeight);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL33.glBindSampler(0, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, colorCopy.getColorAttachment());

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL33.glBindSampler(1, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthCopy.getDepthAttachment());

        GL20.glUseProgram(program);
        GL20.glUniform1i(uColor, 0);
        GL20.glUniform1i(uDepth, 1);
        GL30.glBindVertexArray(emptyVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

        GL30.glBindVertexArray(prevVao);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(prevTex1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(prevTex0);
        GL13.glActiveTexture(prevActiveTex);
        GlStateManager._activeTexture(prevActiveTex);
        GL20.glUseProgram(prevProgram);
        GlStateManager._glUseProgram(prevProgram);

        GL11.glDepthMask(prevDepthMask);

        if (prevBlend) GL11.glEnable(GL11.GL_BLEND);
        if (prevDepth) GL11.glEnable(GL11.GL_DEPTH_TEST);
        if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE);
        if (prevScissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
    }


    private static boolean isShaderActive()
    {
        return IrisCompat.packInUse() || BBSRendering.isIrisShadersEnabled();
    }


    private static void ensureShader()
    {
        if (shaderInit)
        {
            return;
        }

        shaderInit = true;

        int vert = compile(GL20.GL_VERTEX_SHADER, VERT_SRC);
        int frag = compile(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);

        if (vert == 0 || frag == 0)
        {
            if (vert != 0) GL20.glDeleteShader(vert);
            if (frag != 0) GL20.glDeleteShader(frag);

            return;
        }

        int prog = GL20.glCreateProgram();

        GL20.glAttachShader(prog, vert);
        GL20.glAttachShader(prog, frag);
        GL20.glLinkProgram(prog);
        GL20.glDeleteShader(vert);
        GL20.glDeleteShader(frag);

        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            GL20.glDeleteProgram(prog);

            return;
        }

        program = prog;
        uColor = GL20.glGetUniformLocation(program, "u_color");
        uDepth = GL20.glGetUniformLocation(program, "u_depth");
        emptyVao = GL30.glGenVertexArrays();
    }


    private static int compile(int type, String src)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, src);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private NightVision()
    {}
}
