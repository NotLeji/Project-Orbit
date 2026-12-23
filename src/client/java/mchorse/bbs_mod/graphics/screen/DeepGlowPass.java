package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.vfx.quality.VfxQuality;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;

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

    private static Texture vfxSourceTex;
    private static int vfxSourceFbo;
    private static int vfxSourceW;
    private static int vfxSourceH;
    private static int vfxQuadVao;
    private static int vfxQuadVbo;
    private static float queuedVfxBloom;


    public static void queueVfxBloom(float intensity)
    {
        if (intensity > queuedVfxBloom)
        {
            queuedVfxBloom = Math.min(3F, intensity);
        }
    }


    public static void renderQueuedVfxBloom(Framebuffer fb)
    {
        float intensity = queuedVfxBloom;

        queuedVfxBloom = 0F;

        if (intensity <= 0.001F || fb == null || fb.textureWidth <= 0 || fb.textureHeight <= 0)
        {
            return;
        }

        if (!ensureReady())
        {
            return;
        }

        int fbW = fb.textureWidth;
        int fbH = fb.textureHeight;

        ensureTargets(fbW, fbH);
        ensureVfxSource(fbW, fbH);
        ensureVfxQuad();

        int levels = switch (VfxQuality.getEffectiveTier())
        {
            case VfxQuality.TIER_LOW -> 3;
            case VfxQuality.TIER_MEDIUM -> 4;
            default -> 5;
        };

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, vfxSourceFbo);
        GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        GlStateManager._disableScissorTest();

        /* Extract bright VFX pixels into level 0. */
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[0]);
        GlStateManager._viewport(0, 0, levelW[0], levelH[0]);
        GL20.glUseProgram(extractProg);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        vfxSourceTex.bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(extractProg, "u_sampler"), 0);
        GL20.glUniform1f(GL20.glGetUniformLocation(extractProg, "u_threshold"), 0.86F);
        GL20.glUniform1f(GL20.glGetUniformLocation(extractProg, "u_knee"), 0.20F);
        drawQuad(vfxQuadVao);

        /* Downsample pyramid capped by VFX quality tier. */
        GL20.glUseProgram(downProg);
        GL20.glUniform1i(GL20.glGetUniformLocation(downProg, "u_sampler"), 0);
        int uDownTexel = GL20.glGetUniformLocation(downProg, "u_texel");

        for (int i = 1; i < levels; i++)
        {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[i]);
            GlStateManager._viewport(0, 0, levelW[i], levelH[i]);
            levelTex[i - 1].bind();
            GL20.glUniform2f(uDownTexel, 1.35F / levelW[i - 1], 1.35F / levelH[i - 1]);
            drawQuad(vfxQuadVao);
        }

        /* Additive tent upsample back to level 0. */
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL20.glUseProgram(upProg);
        GL20.glUniform1i(GL20.glGetUniformLocation(upProg, "u_sampler"), 0);
        int uUpTexel = GL20.glGetUniformLocation(upProg, "u_texel");
        int uUpInt = GL20.glGetUniformLocation(upProg, "u_intensity");

        for (int i = levels - 1; i > 0; i--)
        {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, levelFbo[i - 1]);
            GlStateManager._viewport(0, 0, levelW[i - 1], levelH[i - 1]);
            levelTex[i].bind();
            GL20.glUniform2f(uUpTexel, 1.35F / levelW[i], 1.35F / levelH[i]);
            GL20.glUniform1f(uUpInt, 0.82F);
            drawQuad(vfxQuadVao);
        }

        /* Composite back onto main framebuffer. */
        RenderSystem.disableBlend();
        fb.beginWrite(false);
        GlStateManager._viewport(0, 0, fbW, fbH);
        GL20.glUseProgram(compositeProg);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        vfxSourceTex.bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(compositeProg, "u_sampler"), 0);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        levelTex[0].bind();
        GL20.glUniform1i(GL20.glGetUniformLocation(compositeProg, "u_glowTex"), 1);

        GL20.glUniform3f(GL20.glGetUniformLocation(compositeProg, "u_tint"), 1F, 1F, 1F);
        GL20.glUniform1f(GL20.glGetUniformLocation(compositeProg, "u_exposure"), 1.15F);
        GL20.glUniform1f(GL20.glGetUniformLocation(compositeProg, "u_intensity"), intensity * 0.65F);
        drawQuad(vfxQuadVao);

        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        vfxSourceTex.unbind();

        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        GlStateManager._viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        fb.beginWrite(false);
    }


    private static void ensureVfxSource(int fbW, int fbH)
    {
        if (vfxSourceTex != null && vfxSourceW == fbW && vfxSourceH == fbH)
        {
            return;
        }

        if (vfxSourceTex != null)
        {
            vfxSourceTex.delete();
        }

        if (vfxSourceFbo != 0)
        {
            GL30.glDeleteFramebuffers(vfxSourceFbo);
        }

        vfxSourceW = fbW;
        vfxSourceH = fbH;
        vfxSourceTex = new Texture();
        vfxSourceTex.setFormat(TextureFormat.RGBA_U8);
        vfxSourceTex.setFilter(GL11.GL_LINEAR);
        vfxSourceTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        vfxSourceTex.setSize(fbW, fbH);

        vfxSourceFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, vfxSourceFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, vfxSourceTex.id, 0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }


    private static void ensureVfxQuad()
    {
        if (vfxQuadVao != 0)
        {
            return;
        }

        float[] verts = new float[]
        {
            -1F, -1F, 0F, 0F,
             1F, -1F, 1F, 0F,
             1F,  1F, 1F, 1F,
            -1F, -1F, 0F, 0F,
             1F,  1F, 1F, 1F,
            -1F,  1F, 0F, 1F
        };

        vfxQuadVao = GL30.glGenVertexArrays();
        vfxQuadVbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(vfxQuadVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vfxQuadVbo);

        FloatBuffer buf = MemoryUtil.memAllocFloat(verts.length);

        buf.put(verts).flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(buf);

        int stride = 4 * Float.BYTES;

        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 2L * Float.BYTES);
        GL20.glEnableVertexAttribArray(1);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
    }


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
