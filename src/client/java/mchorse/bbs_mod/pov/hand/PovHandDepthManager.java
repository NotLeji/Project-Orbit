package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * Manages pre-replay ({@code worldDepth}) and post-replay ({@code replayDepth}) depth buffers
 * and resolves all four {@code (worldInteraction, replayInteraction)} hand depth modes in both
 * standard OpenGL and Iris compressed {@code [0.4375, 0.5625]} depth space.
 */
public class PovHandDepthManager
{
    public static final float IRIS_DEPTH_MIN = 0.4375F;
    public static final float IRIS_DEPTH_RANGE = 0.125F;
    private static final float REPLAY_EPSILON = 1E-5F;

    private static DepthTarget worldDepth;
    private static DepthTarget replayDepth;
    private static DepthTarget savedDepth;
    private static DepthTarget preparedDepth;
    private static DepthTarget handDepth;
    private static DepthTarget solidHandDepth;

    private static long worldDepthEpoch = -1L;
    private static long replayDepthEpoch = -1L;
    private static long savedDepthEpoch = -1L;

    private static int prepareProgram;
    private static int mergeProgram;
    private static int quadVao;
    private static int quadVbo;
    private static boolean shadersFailed;


    /**
     * Computes the prepared depth buffer value before rendering the POV hand for any of the four
     * {@code (worldInteraction, replayInteraction)} combinations in standard or Iris space.
     */
    public static float computePreparedDepth(float dWorld, float dReplay, boolean worldInteraction, boolean replayInteraction, boolean irisCompressed)
    {
        float standard;

        if (!worldInteraction && !replayInteraction)
        {
            standard = 1F;
        }
        else if (worldInteraction && replayInteraction)
        {
            standard = dReplay;
        }
        else if (worldInteraction)
        {
            standard = dWorld;
        }
        else
        {
            standard = dReplay < dWorld - REPLAY_EPSILON ? dReplay : 1F;
        }

        if (!irisCompressed)
        {
            return MathUtils.clamp(standard, 0F, 1F);
        }

        return standard >= 1F ? 1F : IRIS_DEPTH_MIN + MathUtils.clamp(standard, 0F, 1F) * IRIS_DEPTH_RANGE;
    }


    /**
     * Merges saved scene depth, prepared reference depth, and post-hand depth via {@code min(dSaved, dHand)}
     * when the hand wrote to the pixel, preserving {@code dSaved} where the hand did not draw.
     */
    public static float mergeDepth(float dSaved, float dPrepared, float dHand)
    {
        if (Math.abs(dHand - dPrepared) < 1E-6F)
        {
            return dSaved;
        }

        return Math.min(dSaved, dHand);
    }


    /**
     * Captures the framebuffer depth buffer before film replay entities render (once per frame epoch).
     */
    public static void captureWorldDepth()
    {
        long epoch = RenderFrame.getEpoch();

        if (worldDepthEpoch == epoch)
        {
            return;
        }

        int[] size = queryActiveViewportSize();

        if (size == null)
        {
            return;
        }

        worldDepth = ensureTarget(worldDepth, size[0], size[1]);

        if (worldDepth != null && blitActiveDepthTo(worldDepth, size[0], size[1]))
        {
            worldDepthEpoch = epoch;
        }
    }


    /**
     * Captures the framebuffer depth buffer after film replay entities render.
     */
    public static void captureReplayDepth()
    {
        int[] size = queryActiveViewportSize();

        if (size == null)
        {
            return;
        }

        replayDepth = ensureTarget(replayDepth, size[0], size[1]);

        if (replayDepth != null && blitActiveDepthTo(replayDepth, size[0], size[1]))
        {
            replayDepthEpoch = RenderFrame.getEpoch();
        }
    }


    /**
     * Prepares the active framebuffer depth buffer before rendering the POV hand in standard GL mode.
     */
    public static void beginStandardHandDepth(boolean worldInteraction, boolean replayInteraction)
    {
        if (worldInteraction && replayInteraction)
        {
            return;
        }

        prepareActiveDepth(worldInteraction, replayInteraction, false, false);
    }


    /**
     * Restores and merges {@code min(dSaved, dHand)} after rendering the POV hand in standard GL mode.
     */
    public static void endStandardHandDepth(boolean worldInteraction, boolean replayInteraction)
    {
        if (worldInteraction && replayInteraction)
        {
            return;
        }

        mergeActiveDepth();
    }


    /**
     * Prepares the active Iris framebuffer depth buffer before the solid POV hand pass.
     */
    public static void beginIrisSolidDepth(boolean worldInteraction, boolean replayInteraction)
    {
        prepareActiveDepth(worldInteraction, replayInteraction, true, false);
    }


    /**
     * Captures solid hand depth and merges {@code min(dSaved, dHand)} after the solid Iris pass.
     */
    public static void endIrisSolidDepth()
    {
        int[] size = queryActiveViewportSize();

        if (size == null)
        {
            return;
        }

        solidHandDepth = ensureTarget(solidHandDepth, size[0], size[1]);

        if (solidHandDepth != null)
        {
            blitActiveDepthTo(solidHandDepth, size[0], size[1]);
        }

        mergeActiveDepth();
    }


    /**
     * Prepares the active Iris framebuffer depth buffer before the translucent POV hand pass,
     * preserving any solid hand depth written earlier in the same frame.
     */
    public static void beginIrisTranslucentDepth(boolean worldInteraction, boolean replayInteraction)
    {
        prepareActiveDepth(worldInteraction, replayInteraction, true, true);
    }


    /**
     * Merges {@code min(dSaved, dHand)} after the translucent Iris hand pass.
     */
    public static void endIrisTranslucentDepth()
    {
        mergeActiveDepth();
    }


    private static void prepareActiveDepth(boolean worldInteraction, boolean replayInteraction, boolean irisCompressed, boolean overlaySolidHand)
    {
        int[] size = queryActiveViewportSize();

        if (size == null)
        {
            return;
        }

        int width = size[0];
        int height = size[1];
        long epoch = RenderFrame.getEpoch();

        savedDepth = ensureTarget(savedDepth, width, height);
        preparedDepth = ensureTarget(preparedDepth, width, height);

        if (savedDepth == null || preparedDepth == null)
        {
            return;
        }

        if (!overlaySolidHand || savedDepthEpoch != epoch)
        {
            if (blitActiveDepthTo(savedDepth, width, height))
            {
                savedDepthEpoch = epoch;
            }
        }

        if (!worldInteraction && !replayInteraction && !overlaySolidHand)
        {
            GL11.glDepthMask(true);
            GL11.glClearDepth(1D);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            blitActiveDepthTo(preparedDepth, width, height);

            return;
        }

        if (!ensureShaders())
        {
            return;
        }

        DepthTarget worldTex = worldDepthEpoch == epoch && worldDepth != null ? worldDepth : savedDepth;
        DepthTarget replayTex = replayDepthEpoch == epoch && replayDepth != null ? replayDepth : savedDepth;
        boolean hasSolid = overlaySolidHand && solidHandDepth != null;

        runDepthPreparePass(worldTex, replayTex, hasSolid ? solidHandDepth : savedDepth, worldInteraction, replayInteraction, irisCompressed, hasSolid);
        blitActiveDepthTo(preparedDepth, width, height);
    }


    private static void mergeActiveDepth()
    {
        int[] size = queryActiveViewportSize();

        if (size == null || savedDepth == null || preparedDepth == null || !ensureShaders())
        {
            return;
        }

        handDepth = ensureTarget(handDepth, size[0], size[1]);

        if (handDepth == null || !blitActiveDepthTo(handDepth, size[0], size[1]))
        {
            return;
        }

        runDepthMergePass(savedDepth, preparedDepth, handDepth);
    }


    private static void runDepthPreparePass(DepthTarget worldTex, DepthTarget replayTex, DepthTarget solidTex, boolean worldInteraction, boolean replayInteraction, boolean irisCompressed, boolean hasSolid)
    {
        GlState state = captureGlState();

        try
        {
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GL20.glUseProgram(prepareProgram);
            bindTextureUnit(0, worldTex.texture);
            bindTextureUnit(1, replayTex.texture);
            bindTextureUnit(2, solidTex.texture);
            bindTextureUnit(3, preparedDepth.texture);

            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uWorldDepth"), 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uReplayDepth"), 1);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uSolidDepth"), 2);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uPreparedRef"), 3);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uWorldMode"), worldInteraction ? 1 : 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uReplayMode"), replayInteraction ? 1 : 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uIrisCompressed"), irisCompressed ? 1 : 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(prepareProgram, "uHasSolid"), hasSolid ? 1 : 0);

            drawFullscreenQuad();
        }
        finally
        {
            restoreGlState(state);
        }
    }


    private static void runDepthMergePass(DepthTarget savedTex, DepthTarget prepTex, DepthTarget postHandTex)
    {
        GlState state = captureGlState();

        try
        {
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GL20.glUseProgram(mergeProgram);
            bindTextureUnit(0, savedTex.texture);
            bindTextureUnit(1, prepTex.texture);
            bindTextureUnit(2, postHandTex.texture);

            GL20.glUniform1i(GL20.glGetUniformLocation(mergeProgram, "uSavedDepth"), 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(mergeProgram, "uPreparedDepth"), 1);
            GL20.glUniform1i(GL20.glGetUniformLocation(mergeProgram, "uHandDepth"), 2);

            drawFullscreenQuad();
        }
        finally
        {
            restoreGlState(state);
        }
    }


    private static int[] queryActiveViewportSize()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getFramebuffer() == null)
        {
            return null;
        }

        Framebuffer main = mc.getFramebuffer();
        int width = main.textureWidth;
        int height = main.textureHeight;

        return width > 0 && height > 0 ? new int[] {width, height} : null;
    }


    private static boolean blitActiveDepthTo(DepthTarget target, int width, int height)
    {
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        MinecraftClient mc = MinecraftClient.getInstance();
        int source = prevDraw != 0 ? prevDraw : (mc != null && mc.getFramebuffer() != null ? mc.getFramebuffer().fbo : 0);

        if (source == 0)
        {
            return false;
        }

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.fbo);
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, target.width, target.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        return true;
    }


    private static DepthTarget ensureTarget(DepthTarget target, int width, int height)
    {
        if (target != null && target.width == width && target.height == height)
        {
            return target;
        }

        if (target != null)
        {
            target.delete();
        }

        int fbo = GL30.glGenFramebuffers();
        int texture = GL11.glGenTextures();
        int prevFbo = GL30.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, width, height, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);

        return new DepthTarget(fbo, texture, width, height);
    }


    private static boolean ensureShaders()
    {
        if (prepareProgram != 0 && mergeProgram != 0)
        {
            return true;
        }

        if (shadersFailed)
        {
            return false;
        }

        String vertSource = "#version 150 core\n"
            + "in vec2 aPos;\n"
            + "out vec2 vUv;\n"
            + "void main()\n"
            + "{\n"
            + "    vUv = aPos * 0.5 + 0.5;\n"
            + "    gl_Position = vec4(aPos, 0.0, 1.0);\n"
            + "}\n";

        String prepareFrag = "#version 150 core\n"
            + "in vec2 vUv;\n"
            + "uniform sampler2D uWorldDepth;\n"
            + "uniform sampler2D uReplayDepth;\n"
            + "uniform sampler2D uSolidDepth;\n"
            + "uniform sampler2D uPreparedRef;\n"
            + "uniform int uWorldMode;\n"
            + "uniform int uReplayMode;\n"
            + "uniform int uIrisCompressed;\n"
            + "uniform int uHasSolid;\n"
            + "void main()\n"
            + "{\n"
            + "    float dw = texture(uWorldDepth, vUv).r;\n"
            + "    float dr = texture(uReplayDepth, vUv).r;\n"
            + "    float d = 1.0;\n"
            + "    if (uWorldMode != 0 && uReplayMode != 0)\n"
            + "    {\n"
            + "        d = dr;\n"
            + "    }\n"
            + "    else if (uWorldMode != 0)\n"
            + "    {\n"
            + "        d = dw;\n"
            + "    }\n"
            + "    else if (uReplayMode != 0)\n"
            + "    {\n"
            + "        d = (dr < dw - 0.00001) ? dr : 1.0;\n"
            + "    }\n"
            + "    if (uIrisCompressed != 0 && d < 1.0)\n"
            + "    {\n"
            + "        d = 0.4375 + clamp(d, 0.0, 1.0) * 0.125;\n"
            + "    }\n"
            + "    if (uHasSolid != 0)\n"
            + "    {\n"
            + "        float ds = texture(uSolidDepth, vUv).r;\n"
            + "        float dref = texture(uPreparedRef, vUv).r;\n"
            + "        if (abs(ds - dref) > 0.000001)\n"
            + "        {\n"
            + "            d = min(d, ds);\n"
            + "        }\n"
            + "    }\n"
            + "    gl_FragDepth = d;\n"
            + "}\n";

        String mergeFrag = "#version 150 core\n"
            + "in vec2 vUv;\n"
            + "uniform sampler2D uSavedDepth;\n"
            + "uniform sampler2D uPreparedDepth;\n"
            + "uniform sampler2D uHandDepth;\n"
            + "void main()\n"
            + "{\n"
            + "    float ds = texture(uSavedDepth, vUv).r;\n"
            + "    float dp = texture(uPreparedDepth, vUv).r;\n"
            + "    float dh = texture(uHandDepth, vUv).r;\n"
            + "    gl_FragDepth = abs(dh - dp) < 0.000001 ? ds : min(ds, dh);\n"
            + "}\n";

        prepareProgram = linkProgram(vertSource, prepareFrag);
        mergeProgram = linkProgram(vertSource, mergeFrag);

        if (prepareProgram == 0 || mergeProgram == 0)
        {
            shadersFailed = true;

            return false;
        }

        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL20.glGenBuffers();

        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL20.GL_ARRAY_BUFFER_BINDING);
        float[] vertices = {-1F, -1F, 1F, -1F, -1F, 1F, 1F, 1F};

        GL30.glBindVertexArray(quadVao);
        GL20.glBindBuffer(GL20.GL_ARRAY_BUFFER, quadVbo);
        GL20.glBufferData(GL20.GL_ARRAY_BUFFER, vertices, GL20.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 0, 0L);

        GL20.glBindBuffer(GL20.GL_ARRAY_BUFFER, prevVbo);
        GL30.glBindVertexArray(prevVao);

        return true;
    }


    private static int linkProgram(String vertSource, String fragSource)
    {
        int vert = compileShader(GL20.GL_VERTEX_SHADER, vertSource);
        int frag = compileShader(GL20.GL_FRAGMENT_SHADER, fragSource);

        if (vert == 0 || frag == 0)
        {
            if (vert != 0) GL20.glDeleteShader(vert);

            if (frag != 0) GL20.glDeleteShader(frag);

            return 0;
        }

        int program = GL20.glCreateProgram();

        GL20.glAttachShader(program, vert);
        GL20.glAttachShader(program, frag);
        GL20.glBindAttribLocation(program, 0, "aPos");
        GL20.glLinkProgram(program);

        GL20.glDeleteShader(vert);
        GL20.glDeleteShader(frag);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            GL20.glDeleteProgram(program);

            return 0;
        }

        return program;
    }


    private static int compileShader(int type, String source)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private static void bindTextureUnit(int unit, int texture)
    {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }


    private static void drawFullscreenQuad()
    {
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL30.glBindVertexArray(0);
    }


    private static GlState captureGlState()
    {
        GlState state = new GlState();

        state.program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        state.vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        state.activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        state.depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        state.cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        state.depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        state.depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        return state;
    }


    private static void restoreGlState(GlState state)
    {
        GL20.glUseProgram(state.program);
        GL30.glBindVertexArray(state.vao);
        GL13.glActiveTexture(state.activeTexture);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(state.depthMask);
        GL11.glDepthFunc(state.depthFunc);

        if (state.depthTest)
        {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
        else
        {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }

        if (state.cull)
        {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
        else
        {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }

        RenderSystem.applyModelViewMatrix();
    }


    private static final class DepthTarget
    {
        private final int fbo;
        private final int texture;
        private final int width;
        private final int height;


        private DepthTarget(int fbo, int texture, int width, int height)
        {
            this.fbo = fbo;
            this.texture = texture;
            this.width = width;
            this.height = height;
        }


        private void delete()
        {
            GL30.glDeleteFramebuffers(this.fbo);
            GL11.glDeleteTextures(this.texture);
        }
    }


    private static final class GlState
    {
        private int program;
        private int vao;
        private int activeTexture;
        private int depthFunc;
        private boolean depthTest;
        private boolean cull;
        private boolean depthMask;
    }
}
