package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskData;
import mchorse.bbs_mod.camera.clips.screen.ColorMaskShape;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.BBSLog;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Arrays;
import java.util.List;

/**
 * GPU ping-pong mask accumulator for multi-mask boolean compositing (Add, Subtract, Intersect)
 * and exact signed-distance evaluation of tessellated Pen/Bezier path masks.
 */
public class ColorMaskRenderer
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

            uniform sampler2D u_prevMask;
            uniform int u_isFirst;
            uniform int u_blendMode;
            uniform int u_maskShape;
            uniform int u_maskInvert;
            uniform vec2 u_maskCenter;
            uniform vec2 u_maskSize;
            uniform float u_maskRotation;
            uniform float u_maskFeather;
            uniform float u_maskOpacity;
            uniform vec2 u_resolution;
            uniform int u_pathCount;
            uniform vec2 u_pathPts[128];

            float evaluateShapeMask(vec2 uv)
            {
                float aspect = u_resolution.x / max(1.0, u_resolution.y);
                float sd = 0.0;

                if (u_maskShape == 4)
                {
                    if (u_pathCount < 3)
                    {
                        return 0.0;
                    }

                    vec2 p = vec2(uv.x * aspect, 1.0 - uv.y);
                    float d = dot(p - u_pathPts[0], p - u_pathPts[0]);
                    float s = 1.0;
                    int j = u_pathCount - 1;

                    for (int i = 0; i < 128; i++)
                    {
                        if (i >= u_pathCount)
                        {
                            break;
                        }

                        vec2 vi = u_pathPts[i];
                        vec2 vj = u_pathPts[j];
                        vec2 e = vj - vi;
                        vec2 w = p - vi;
                        vec2 b = w - e * clamp(dot(w, e) / max(dot(e, e), 1.0e-8), 0.0, 1.0);
                        d = min(d, dot(b, b));
                        bvec3 cond = bvec3(p.y >= vi.y, p.y < vj.y, e.x * w.y > e.y * w.x);

                        if (all(cond) || all(not(cond)))
                        {
                            s = -s;
                        }

                        j = i;
                    }

                    sd = s * sqrt(d);
                }
                else
                {
                    vec2 d = uv - u_maskCenter;
                    vec2 p = vec2(d.x * aspect, -d.y);
                    float rad = radians(u_maskRotation);
                    float c = cos(rad);
                    float s = sin(rad);
                    vec2 lp = vec2(p.x * c + p.y * s, -p.x * s + p.y * c);
                    vec2 size = max(u_maskSize, vec2(1.0e-4));

                    if (u_maskShape == 1)
                    {
                        vec2 q = lp / size;
                        float k0 = length(q);
                        float k1 = length(lp / (size * size));
                        sd = k0 < 1.0e-5 ? -min(size.x, size.y) : k0 * (k0 - 1.0) / max(k1, 1.0e-5);
                    }
                    else if (u_maskShape == 2)
                    {
                        vec2 b = abs(lp) - size;
                        sd = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0);
                    }
                    else if (u_maskShape == 3)
                    {
                        sd = lp.y;
                    }
                }

                float maskAlpha = u_maskFeather <= 0.0001
                    ? step(sd, 0.0)
                    : 1.0 - smoothstep(0.0, u_maskFeather, sd);

                if (u_maskInvert == 1)
                {
                    maskAlpha = 1.0 - maskAlpha;
                }

                return clamp(maskAlpha * clamp(u_maskOpacity, 0.0, 1.0), 0.0, 1.0);
            }

            void main()
            {
                float m = evaluateShapeMask(v_uv);
                float acc;

                if (u_isFirst == 1)
                {
                    acc = u_blendMode == 1 ? clamp(1.0 - m, 0.0, 1.0) : m;
                }
                else
                {
                    float prev = texture(u_prevMask, v_uv).r;

                    if (u_blendMode == 1)
                    {
                        acc = clamp(prev - m, 0.0, 1.0);
                    }
                    else if (u_blendMode == 2)
                    {
                        acc = min(prev, m);
                    }
                    else
                    {
                        acc = clamp(prev + m, 0.0, 1.0);
                    }
                }

                fragColor = vec4(acc, acc, acc, 1.0);
            }
            """;

    private static boolean initialized;
    private static boolean failed;
    private static int program;
    private static int uPrevMask;
    private static int uIsFirst;
    private static int uBlendMode;
    private static int uMaskShape;
    private static int uMaskInvert;
    private static int uMaskCenter;
    private static int uMaskSize;
    private static int uMaskRotation;
    private static int uMaskFeather;
    private static int uMaskOpacity;
    private static int uResolution;
    private static int uPathCount;
    private static int uPathPts;

    private static Texture texA;
    private static Texture texB;
    private static int fboA;
    private static int fboB;
    private static int bufW;
    private static int bufH;
    private static final float[] pathUpload = new float[ColorMaskData.MAX_PATH_POINTS * 2];


    public static int renderMaskTexture(List<ColorMaskData.MaskEntry> masks, int quadVao, int fbW, int fbH)
    {
        if (masks == null || masks.isEmpty() || !ensureReady())
        {
            return 0;
        }

        ensureBuffers(fbW, fbH);

        if (fboA == 0 || fboB == 0)
        {
            return 0;
        }

        int prevDrawFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        float aspect = fbW / (float) Math.max(1, fbH);

        RenderSystem.viewport(0, 0, fbW, fbH);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();

        GL20.glUseProgram(program);
        GL20.glUniform2f(uResolution, fbW, fbH);
        GL20.glUniform1i(uPrevMask, 0);
        GL30.glBindVertexArray(quadVao);

        boolean writeA = true;
        boolean first = true;
        int lastTexId = 0;

        for (ColorMaskData.MaskEntry entry : masks)
        {
            if (!entry.isRenderable())
            {
                continue;
            }

            int dstFbo = writeA ? fboA : fboB;
            Texture dstTex = writeA ? texA : texB;
            Texture srcTex = writeA ? texB : texA;

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, dstFbo);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, first ? 0 : srcTex.id);

            GL20.glUniform1i(uIsFirst, first ? 1 : 0);
            GL20.glUniform1i(uBlendMode, entry.blendMode.getShaderId());
            GL20.glUniform1i(uMaskShape, entry.shape.getShaderId());
            GL20.glUniform1i(uMaskInvert, entry.invert ? 1 : 0);
            GL20.glUniform2f(uMaskCenter, entry.centerX, 1F - entry.centerY);
            GL20.glUniform2f(uMaskSize, Math.max(1.0e-4F, entry.sizeX), Math.max(1.0e-4F, entry.sizeY));
            GL20.glUniform1f(uMaskRotation, entry.rotation);
            GL20.glUniform1f(uMaskFeather, Math.max(0F, entry.feather));
            GL20.glUniform1f(uMaskOpacity, entry.opacity);

            if (entry.shape == ColorMaskShape.PATH)
            {
                float[] pts = entry.tessellatePath(ColorMaskData.MAX_PATH_POINTS);
                int count = Math.min(ColorMaskData.MAX_PATH_POINTS, pts.length / 2);

                for (int i = 0; i < count; i++)
                {
                    pathUpload[i * 2] = pts[i * 2] * aspect;
                    pathUpload[i * 2 + 1] = pts[i * 2 + 1];
                }

                GL20.glUniform1i(uPathCount, count);
                GL20.glUniform2fv(uPathPts, Arrays.copyOf(pathUpload, count * 2));
            }
            else
            {
                GL20.glUniform1i(uPathCount, 0);
            }

            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            lastTexId = dstTex.id;
            writeA = !writeA;
            first = false;
        }

        GL30.glBindVertexArray(0);
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);

        return lastTexId;
    }


    private static boolean ensureReady()
    {
        if (!initialized)
        {
            initialized = true;
            init();
        }

        return !failed;
    }


    private static void init()
    {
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
                "shader", "ColorMask",
                "log", GL20.glGetProgramInfoLog(program));
            GL20.glDeleteProgram(program);
            program = 0;
            failed = true;

            return;
        }

        uPrevMask = GL20.glGetUniformLocation(program, "u_prevMask");
        uIsFirst = GL20.glGetUniformLocation(program, "u_isFirst");
        uBlendMode = GL20.glGetUniformLocation(program, "u_blendMode");
        uMaskShape = GL20.glGetUniformLocation(program, "u_maskShape");
        uMaskInvert = GL20.glGetUniformLocation(program, "u_maskInvert");
        uMaskCenter = GL20.glGetUniformLocation(program, "u_maskCenter");
        uMaskSize = GL20.glGetUniformLocation(program, "u_maskSize");
        uMaskRotation = GL20.glGetUniformLocation(program, "u_maskRotation");
        uMaskFeather = GL20.glGetUniformLocation(program, "u_maskFeather");
        uMaskOpacity = GL20.glGetUniformLocation(program, "u_maskOpacity");
        uResolution = GL20.glGetUniformLocation(program, "u_resolution");
        uPathCount = GL20.glGetUniformLocation(program, "u_pathCount");
        uPathPts = GL20.glGetUniformLocation(program, "u_pathPts");
    }


    private static int compileShader(int type, String source, String label)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            BBSLog.error("SCREEN_SHADER", "COMPILE_FAIL",
                "shader", "ColorMask",
                "stage", label,
                "log", GL20.glGetShaderInfoLog(shader));
            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private static void ensureBuffers(int w, int h)
    {
        if (texA != null && texB != null && bufW == w && bufH == h)
        {
            return;
        }

        bufW = w;
        bufH = h;

        if (texA == null)
        {
            texA = createMaskTexture();
            texB = createMaskTexture();
            fboA = GL30.glGenFramebuffers();
            fboB = GL30.glGenFramebuffers();
        }

        texA.bind();
        texA.setSize(w, h);
        texA.unbind();

        texB.bind();
        texB.setSize(w, h);
        texB.unbind();

        int prevFbo = GL30.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboA);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texA.id, 0);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboB);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texB.id, 0);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
    }


    private static Texture createMaskTexture()
    {
        Texture t = new Texture();

        t.setFormat(TextureFormat.RGBA_U8);
        t.setFilter(GL11.GL_LINEAR);
        t.setWrap(GL12.GL_CLAMP_TO_EDGE);

        return t;
    }
}
