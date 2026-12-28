package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameEffect;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.BBSLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.List;

/**
 * Raw OpenGL fullscreen post-processing renderer for anime/sakuga {@link ImpactFrameEffect} passes.
 */
public class ImpactFrameRenderer
{
    private static final String VERT = """
            #version 150

            in vec2 a_pos;
            in vec2 a_uv;
            out vec2 v_uv;

            void main()
            {
                v_uv = a_uv;
                gl_Position = vec4(a_pos, 0.0, 1.0);
            }
            """;

    private static final String FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform int u_mode;
            uniform float u_threshold;
            uniform float u_contrast;
            uniform float u_invert;
            uniform vec3 u_shadowColor;
            uniform vec3 u_highlightColor;
            uniform vec4 u_flashColor;
            uniform float u_radialLines;
            uniform float u_radialDensity;
            uniform float u_radialZoom;
            uniform vec2 u_center;
            uniform float u_edgeStrength;
            uniform float u_chromaticBurst;
            uniform float u_opacity;
            uniform float u_time;
            uniform float u_seed;

            float luma(vec3 c)
            {
                return dot(c, vec3(0.2126, 0.7152, 0.0722));
            }

            float hash11(float p)
            {
                p = fract(p * 0.1031);
                p *= p + 33.33;
                p *= p + p;
                return fract(p);
            }

            vec3 sampleBurst(vec2 uv)
            {
                vec2 toCenter = uv - u_center;
                float dist = length(toCenter);

                vec3 col = texture(u_sampler, uv).rgb;

                if (u_radialZoom > 0.0005)
                {
                    vec3 acc = vec3(0.0);
                    const int SAMPLES = 8;

                    for (int i = 0; i < SAMPLES; i++)
                    {
                        float f = float(i) / float(SAMPLES - 1);
                        vec2 sampleUv = clamp(uv - toCenter * (u_radialZoom * f), vec2(0.0), vec2(1.0));
                        acc += texture(u_sampler, sampleUv).rgb;
                    }

                    col = acc / float(SAMPLES);
                }

                if (u_chromaticBurst > 0.0005)
                {
                    vec2 dir = dist > 0.0001 ? normalize(toCenter) : vec2(0.0);
                    float shift = u_chromaticBurst * 0.025 * (0.25 + dist);
                    float r = texture(u_sampler, clamp(uv + dir * shift, vec2(0.0), vec2(1.0))).r;
                    float b = texture(u_sampler, clamp(uv - dir * shift, vec2(0.0), vec2(1.0))).b;
                    col = vec3(mix(col.r, r, 0.85), col.g, mix(col.b, b, 0.85));
                }

                return col;
            }

            float computeEdge(vec2 uv)
            {
                vec2 texel = 1.5 / max(u_resolution, vec2(1.0));
                float tl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, texel.y), vec2(0.0), vec2(1.0))).rgb);
                float tc = luma(texture(u_sampler, clamp(uv + vec2(0.0, texel.y), vec2(0.0), vec2(1.0))).rgb);
                float tr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, texel.y), vec2(0.0), vec2(1.0))).rgb);
                float ml = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, 0.0), vec2(0.0), vec2(1.0))).rgb);
                float mr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, 0.0), vec2(0.0), vec2(1.0))).rgb);
                float bl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, -texel.y), vec2(0.0), vec2(1.0))).rgb);
                float bc = luma(texture(u_sampler, clamp(uv + vec2(0.0, -texel.y), vec2(0.0), vec2(1.0))).rgb);
                float br = luma(texture(u_sampler, clamp(uv + vec2(texel.x, -texel.y), vec2(0.0), vec2(1.0))).rgb);

                float gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                return clamp(length(vec2(gx, gy)), 0.0, 1.0);
            }

            float computeSpeedlines(vec2 uv)
            {
                vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
                vec2 delta = (uv - u_center) * aspect;
                float dist = length(delta);
                float angle = atan(delta.y, delta.x);
                float stepTime = floor(u_time * 24.0);
                float sector = (angle / 6.2831853 + 0.5) * u_radialDensity;
                float id = floor(sector);
                float local = abs(fract(sector) - 0.5) * 2.0;

                float r1 = hash11(id * 17.31 + u_seed * 13.7 + stepTime * 3.17);
                float r2 = hash11(id * 43.17 + u_seed * 29.1 + stepTime * 7.31);
                float innerRadius = mix(0.18, 0.62, r1) * (1.15 - 0.45 * u_radialLines);
                float width = mix(0.08, 0.36, r2) * u_radialLines;

                float radialMask = smoothstep(innerRadius, innerRadius + 0.22, dist);
                float spike = 1.0 - smoothstep(width * 0.35, width, local);
                return radialMask * spike * u_radialLines;
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec3 base = sampleBurst(v_uv);
                float lum = luma(base);

                float edge = u_edgeStrength > 0.001 ? computeEdge(v_uv) : 0.0;
                float edgeMask = smoothstep(0.14, 0.48, edge * u_edgeStrength);

                vec3 result;

                if (u_mode == 1)
                {
                    /* Overlay mode: keep scene color with boosted contrast + ink outlines */
                    result = clamp((base - 0.5) * (1.0 + (u_contrast - 1.0) * 0.15) + 0.5, 0.0, 1.0);
                    result = mix(result, u_shadowColor, edgeMask * 0.85);
                }
                else if (u_mode == 2)
                {
                    /* Invert mode: negative contrast punch */
                    vec3 inv = vec3(1.0) - base;
                    inv = clamp((inv - 0.5) * (1.0 + (u_contrast - 1.0) * 0.22) + 0.5, 0.0, 1.0);
                    result = mix(inv, u_highlightColor, edgeMask * 0.65);
                }
                else
                {
                    /* Duotone / Classic B&W sakuga threshold */
                    float halfWidth = clamp(0.45 / max(u_contrast, 1.0), 0.005, 0.45);
                    float t = smoothstep(u_threshold - halfWidth, u_threshold + halfWidth, lum);
                    result = mix(u_shadowColor, u_highlightColor, t);
                    result = mix(result, u_shadowColor, edgeMask * 0.85);
                }

                if (u_invert > 0.001)
                {
                    result = mix(result, vec3(1.0) - result, u_invert);
                }

                if (u_radialLines > 0.001)
                {
                    float lines = computeSpeedlines(v_uv);
                    vec3 lineColor = u_invert > 0.5 ? u_shadowColor : u_highlightColor;
                    if (u_mode == 1)
                    {
                        lineColor = u_shadowColor;
                    }
                    result = mix(result, lineColor, clamp(lines, 0.0, 1.0));
                }

                if (u_flashColor.a > 0.001)
                {
                    result = mix(result, u_flashColor.rgb, u_flashColor.a);
                }

                fragColor = vec4(mix(orig, result, u_opacity), 1.0);
            }
            """;

    private static int program;
    private static int vao;
    private static int vbo;
    private static Texture tempTex;
    private static int tempFbo;
    private static int tempW;
    private static int tempH;
    private static boolean initialized;
    private static boolean failed;

    private static int uSampler;
    private static int uResolution;
    private static int uMode;
    private static int uThreshold;
    private static int uContrast;
    private static int uInvert;
    private static int uShadowColor;
    private static int uHighlightColor;
    private static int uFlashColor;
    private static int uRadialLines;
    private static int uRadialDensity;
    private static int uRadialZoom;
    private static int uCenter;
    private static int uEdgeStrength;
    private static int uChromaticBurst;
    private static int uOpacity;
    private static int uTime;
    private static int uSeed;


    public static void apply(List<ImpactFrameEffect> effects)
    {
        if (effects.isEmpty() || !ensureReady())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        int fbW = fb.textureWidth;
        int fbH = fb.textureHeight;

        if (fbW <= 0 || fbH <= 0)
        {
            return;
        }

        for (ImpactFrameEffect effect : effects)
        {
            if (effect.opacity > 0.0001F)
            {
                applySingle(fb, fbW, fbH, effect);
            }
        }
    }


    private static void applySingle(Framebuffer fb, int fbW, int fbH, ImpactFrameEffect effect)
    {
        copyFramebufferToTemp(fb, fbW, fbH);

        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        fb.beginWrite(false);
        RenderSystem.viewport(0, 0, fbW, fbH);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();

        GL20.glUseProgram(program);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        tempTex.bind();
        GL20.glUniform1i(uSampler, 0);
        GL20.glUniform2f(uResolution, fbW, fbH);

        uploadUniforms(effect);

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);

        GL20.glUseProgram(0);
        tempTex.unbind();

        RenderSystem.enableBlend();
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        fb.beginWrite(false);
    }


    private static void uploadUniforms(ImpactFrameEffect e)
    {
        GL20.glUniform1i(uMode, e.mode);
        GL20.glUniform1f(uThreshold, e.threshold);
        GL20.glUniform1f(uContrast, e.contrast);
        GL20.glUniform1f(uInvert, e.invert);
        uploadRgb(uShadowColor, e.shadowColor);
        uploadRgb(uHighlightColor, e.highlightColor);
        uploadRgba(uFlashColor, e.flashColor);
        GL20.glUniform1f(uRadialLines, e.radialLines);
        GL20.glUniform1f(uRadialDensity, e.radialDensity);
        GL20.glUniform1f(uRadialZoom, e.radialZoom);
        GL20.glUniform2f(uCenter, e.centerX, e.centerY);
        GL20.glUniform1f(uEdgeStrength, e.edgeStrength);
        GL20.glUniform1f(uChromaticBurst, e.chromaticBurst);
        GL20.glUniform1f(uOpacity, e.opacity);
        GL20.glUniform1f(uTime, e.time);
        GL20.glUniform1f(uSeed, e.seed);
    }


    private static void uploadRgb(int location, int argb)
    {
        GL20.glUniform3f(
            location,
            ((argb >> 16) & 0xFF) / 255F,
            ((argb >> 8) & 0xFF) / 255F,
            (argb & 0xFF) / 255F
        );
    }


    private static void uploadRgba(int location, int argb)
    {
        GL20.glUniform4f(
            location,
            ((argb >> 16) & 0xFF) / 255F,
            ((argb >> 8) & 0xFF) / 255F,
            (argb & 0xFF) / 255F,
            ((argb >> 24) & 0xFF) / 255F
        );
    }


    private static boolean ensureReady()
    {
        if (!initialized)
        {
            init();
        }

        return !failed && program != 0;
    }


    private static void init()
    {
        initialized = true;

        int vert = compileShader(GL20.GL_VERTEX_SHADER, VERT, "Vertex");

        if (vert == 0)
        {
            failed = true;

            return;
        }

        int frag = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG, "Fragment");

        if (frag == 0)
        {
            GL20.glDeleteShader(vert);
            failed = true;

            return;
        }

        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vert);
        GL20.glAttachShader(program, frag);
        GL20.glBindAttribLocation(program, 0, "a_pos");
        GL20.glBindAttribLocation(program, 1, "a_uv");
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vert);
        GL20.glDeleteShader(frag);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            BBSLog.error("SCREEN_SHADER", "LINK_FAIL",
                "shader", "ImpactFrame",
                "log", GL20.glGetProgramInfoLog(program));
            GL20.glDeleteProgram(program);
            program = 0;
            failed = true;

            return;
        }

        bindUniforms();
        initQuad();
    }


    private static int compileShader(int type, String source, String label)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            BBSLog.error("SCREEN_SHADER", "COMPILE_FAIL",
                "shader", "ImpactFrame",
                "stage", label,
                "log", GL20.glGetShaderInfoLog(shader));
            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private static void bindUniforms()
    {
        uSampler = GL20.glGetUniformLocation(program, "u_sampler");
        uResolution = GL20.glGetUniformLocation(program, "u_resolution");
        uMode = GL20.glGetUniformLocation(program, "u_mode");
        uThreshold = GL20.glGetUniformLocation(program, "u_threshold");
        uContrast = GL20.glGetUniformLocation(program, "u_contrast");
        uInvert = GL20.glGetUniformLocation(program, "u_invert");
        uShadowColor = GL20.glGetUniformLocation(program, "u_shadowColor");
        uHighlightColor = GL20.glGetUniformLocation(program, "u_highlightColor");
        uFlashColor = GL20.glGetUniformLocation(program, "u_flashColor");
        uRadialLines = GL20.glGetUniformLocation(program, "u_radialLines");
        uRadialDensity = GL20.glGetUniformLocation(program, "u_radialDensity");
        uRadialZoom = GL20.glGetUniformLocation(program, "u_radialZoom");
        uCenter = GL20.glGetUniformLocation(program, "u_center");
        uEdgeStrength = GL20.glGetUniformLocation(program, "u_edgeStrength");
        uChromaticBurst = GL20.glGetUniformLocation(program, "u_chromaticBurst");
        uOpacity = GL20.glGetUniformLocation(program, "u_opacity");
        uTime = GL20.glGetUniformLocation(program, "u_time");
        uSeed = GL20.glGetUniformLocation(program, "u_seed");
    }


    private static void initQuad()
    {
        float[] verts = new float[]
        {
            -1F, -1F, 0F, 0F,
             1F, -1F, 1F, 0F,
             1F,  1F, 1F, 1F,
            -1F, -1F, 0F, 0F,
             1F,  1F, 1F, 1F,
            -1F,  1F, 0F, 1F
        };

        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);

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


    private static void copyFramebufferToTemp(Framebuffer fb, int fbW, int fbH)
    {
        if (tempTex == null || tempW != fbW || tempH != fbH)
        {
            if (tempTex != null)
            {
                tempTex.delete();
            }

            if (tempFbo != 0)
            {
                GL30.glDeleteFramebuffers(tempFbo);
            }

            tempTex = new Texture();
            tempTex.setFormat(TextureFormat.RGBA_U8);
            tempTex.setFilter(GL11.GL_LINEAR);
            tempTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
            tempTex.setSize(fbW, fbH);

            tempFbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, tempFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tempTex.id, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);

            tempW = fbW;
            tempH = fbH;
        }

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, tempFbo);
        GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }
}
