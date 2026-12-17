package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * 5-level Dual-Kawase bloom pass (Deep Glow) ported from BBS FX Toolkit (MIT License, Copyright 2026 ZCode)
 * and adapted for fullscreen post-processing in BBS Orbit.
 */
public final class DeepGlowPass
{
    private static final int LEVELS = 5;

    private static final String EXTRACT_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform float u_threshold;
            uniform float u_knee;

            void main()
            {
                vec3 c = texture(u_sampler, v_uv).rgb;
                float brightness = max(c.r, max(c.g, c.b));
                float knee = max(u_knee, 0.001);
                float soft = clamp(brightness - u_threshold + knee, 0.0, 2.0 * knee);
                soft = (soft * soft) / (4.0 * knee + 1e-5);
                float contrib = max(soft, brightness - u_threshold) / max(brightness, 1e-5);
                fragColor = vec4(c * max(contrib, 0.0), 1.0);
            }
            """;

    private static final String DOWN_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_texel;

            void main()
            {
                vec4 sum = texture(u_sampler, v_uv) * 4.0;
                sum += texture(u_sampler, v_uv - u_texel);
                sum += texture(u_sampler, v_uv + u_texel);
                sum += texture(u_sampler, v_uv + vec2(u_texel.x, -u_texel.y));
                sum += texture(u_sampler, v_uv + vec2(-u_texel.x, u_texel.y));
                fragColor = sum / 8.0;
            }
            """;

    private static final String UP_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_texel;
            uniform float u_intensity;

            void main()
            {
                vec4 sum = texture(u_sampler, v_uv + vec2(-2.0 * u_texel.x, 0.0));
                sum += texture(u_sampler, v_uv + vec2(2.0 * u_texel.x, 0.0));
                sum += texture(u_sampler, v_uv + vec2(0.0, -2.0 * u_texel.y));
                sum += texture(u_sampler, v_uv + vec2(0.0, 2.0 * u_texel.y));
                sum += texture(u_sampler, v_uv + vec2(-u_texel.x, u_texel.y)) * 2.0;
                sum += texture(u_sampler, v_uv + vec2(u_texel.x, u_texel.y)) * 2.0;
                sum += texture(u_sampler, v_uv + vec2(u_texel.x, -u_texel.y)) * 2.0;
                sum += texture(u_sampler, v_uv + vec2(-u_texel.x, -u_texel.y)) * 2.0;
                fragColor = (sum / 12.0) * u_intensity;
            }
            """;

    private static final String COMPOSITE_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform sampler2D u_glowTex;
            uniform vec3 u_tint;
            uniform float u_exposure;
            uniform float u_intensity;

            float ditherNoise(vec2 co)
            {
                return fract(sin(dot(co, vec2(12.9898, 78.233))) * 43758.5453);
            }

            void main()
            {
                vec3 base = texture(u_sampler, v_uv).rgb;
                vec3 energy = texture(u_glowTex, v_uv).rgb * u_tint * u_exposure;
                vec3 glow = vec3(1.0) - exp(-energy);
                glow += (ditherNoise(gl_FragCoord.xy) - 0.5) / 255.0;
                vec3 combined = clamp(base + max(glow, vec3(0.0)) * u_intensity, 0.0, 1.0);
                fragColor = vec4(combined, 1.0);
            }
            """;

    private static int extractProg;
    private static int downProg;
    private static int upProg;
    private static int compositeProg;
    private static boolean initialized;
    private static boolean failed;

    private static final Texture[] levelTex = new Texture[LEVELS];
    private static final int[] levelFbo = new int[LEVELS];
    private static final int[] levelW = new int[LEVELS];
    private static final int[] levelH = new int[LEVELS];
    private static int cachedW;
    private static int cachedH;


    private DeepGlowPass()
    {}


    public static void apply(Framebuffer fb, int fbW, int fbH, Texture sourceTex, int quadVao, ShaderEffect effect)
    {
        if (!ensureReady())
        {
            return;
        }

        ensureTargets(fbW, fbH);

        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();

        float threshold = Math.max(0F, effect.param1);
        float radius = Math.max(0.1F, effect.param2);
        float exposure = Math.max(0F, effect.param3);
        float knee = Math.max(0.01F, effect.param4);

        /* Pass 0: Bright-pass extract into level 0 */
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[0]);
        RenderSystem.viewport(0, 0, levelW[0], levelH[0]);
        GL20.glUseProgram(extractProg);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        sourceTex.bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(extractProg, "u_sampler"), 0);
        GL20.glUniform1f(GL20.glGetUniformLocation(extractProg, "u_threshold"), threshold);
        GL20.glUniform1f(GL20.glGetUniformLocation(extractProg, "u_knee"), knee);
        drawQuad(quadVao);

        /* Downsample chain: 0 -> 1 -> 2 -> 3 -> 4 */
        GL20.glUseProgram(downProg);
        GL20.glUniform1i(GL20.glGetUniformLocation(downProg, "u_sampler"), 0);
        int uDownTexel = GL20.glGetUniformLocation(downProg, "u_texel");

        for (int i = 1; i < LEVELS; i++)
        {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[i]);
            RenderSystem.viewport(0, 0, levelW[i], levelH[i]);
            levelTex[i - 1].bind();
            GL20.glUniform2f(uDownTexel, radius / levelW[i - 1], radius / levelH[i - 1]);
            drawQuad(quadVao);
        }

        /* Additive tent upsample chain: 4 -> 3 -> 2 -> 1 -> 0 */
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL20.glUseProgram(upProg);
        GL20.glUniform1i(GL20.glGetUniformLocation(upProg, "u_sampler"), 0);
        int uUpTexel = GL20.glGetUniformLocation(upProg, "u_texel");
        int uUpInt = GL20.glGetUniformLocation(upProg, "u_intensity");

        for (int i = LEVELS - 1; i > 0; i--)
        {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[i - 1]);
            RenderSystem.viewport(0, 0, levelW[i - 1], levelH[i - 1]);
            levelTex[i].bind();
            GL20.glUniform2f(uUpTexel, radius / levelW[i], radius / levelH[i]);
            GL20.glUniform1f(uUpInt, 0.85F);
            drawQuad(quadVao);
        }

        /* Composite onto main framebuffer */
        RenderSystem.disableBlend();
        fb.beginWrite(false);
        RenderSystem.viewport(0, 0, fbW, fbH);
        GL20.glUseProgram(compositeProg);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        sourceTex.bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(compositeProg, "u_sampler"), 0);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        levelTex[0].bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(compositeProg, "u_glowTex"), 1);

        int tint = effect.color1;
        GL20.glUniform3f(
            GL20.glGetUniformLocation(compositeProg, "u_tint"),
            ((tint >> 16) & 0xFF) / 255F,
            ((tint >> 8) & 0xFF) / 255F,
            (tint & 0xFF) / 255F
        );
        GL20.glUniform1f(GL20.glGetUniformLocation(compositeProg, "u_exposure"), exposure);
        GL20.glUniform1f(GL20.glGetUniformLocation(compositeProg, "u_intensity"), effect.intensity);

        drawQuad(quadVao);

        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        sourceTex.unbind();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        fb.beginWrite(false);
    }


    private static void drawQuad(int quadVao)
    {
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }


    private static boolean ensureReady()
    {
        if (!initialized)
        {
            initialized = true;
            extractProg = CustomShaderRenderer.compileProgram(EXTRACT_FRAG, "DeepGlowExtract");
            downProg = CustomShaderRenderer.compileProgram(DOWN_FRAG, "DeepGlowDown");
            upProg = CustomShaderRenderer.compileProgram(UP_FRAG, "DeepGlowUp");
            compositeProg = CustomShaderRenderer.compileProgram(COMPOSITE_FRAG, "DeepGlowComposite");
            failed = extractProg == 0 || downProg == 0 || upProg == 0 || compositeProg == 0;
        }

        return !failed;
    }


    private static void ensureTargets(int fbW, int fbH)
    {
        if (cachedW == fbW && cachedH == fbH && levelTex[0] != null)
        {
            return;
        }

        cachedW = fbW;
        cachedH = fbH;

        int w = Math.max(1, fbW / 2);
        int h = Math.max(1, fbH / 2);

        for (int i = 0; i < LEVELS; i++)
        {
            if (levelTex[i] != null)
            {
                levelTex[i].delete();
            }

            if (levelFbo[i] != 0)
            {
                GL30.glDeleteFramebuffers(levelFbo[i]);
            }

            levelW[i] = Math.max(1, w);
            levelH[i] = Math.max(1, h);

            Texture tex = new Texture();
            tex.setFormat(TextureFormat.RGBA_U8);
            tex.setFilter(GL11.GL_LINEAR);
            tex.setWrap(GL12.GL_CLAMP_TO_EDGE);
            tex.setSize(levelW[i], levelH[i]);

            int fbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex.id, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);

            levelTex[i] = tex;
            levelFbo[i] = fbo;

            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
    }
}
