package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.screen.ShaderEffect;
import mchorse.bbs_mod.camera.clips.screen.ShaderPreset;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.resources.Link;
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

import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fullscreen post-processing shader runner for {@link ShaderEffect} passes:
 * dispatches {@link ShaderPreset#DEEP_GLOW} to {@link DeepGlowPass}, runs built-in GLSL presets,
 * and compiles/caches user-authored custom {@code .fsh} shaders loaded from BBS assets.
 */
public class CustomShaderRenderer
{
    public static final String VERT = """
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

    private static final String SOBEL_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;

            float luma(vec3 c)
            {
                return dot(c, vec3(0.2126, 0.7152, 0.0722));
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 texel = max(0.5, u_params.y) / max(u_resolution, vec2(1.0));
                float tl = luma(texture(u_sampler, clamp(v_uv + vec2(-texel.x, texel.y), 0.0, 1.0)).rgb);
                float tc = luma(texture(u_sampler, clamp(v_uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb);
                float tr = luma(texture(u_sampler, clamp(v_uv + vec2(texel.x, texel.y), 0.0, 1.0)).rgb);
                float ml = luma(texture(u_sampler, clamp(v_uv + vec2(-texel.x, 0.0), 0.0, 1.0)).rgb);
                float mr = luma(texture(u_sampler, clamp(v_uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb);
                float bl = luma(texture(u_sampler, clamp(v_uv + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb);
                float bc = luma(texture(u_sampler, clamp(v_uv + vec2(0.0, -texel.y), 0.0, 1.0)).rgb);
                float br = luma(texture(u_sampler, clamp(v_uv + vec2(texel.x, -texel.y), 0.0, 1.0)).rgb);
                float gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                float edge = length(vec2(gx, gy)) * max(0.1, u_params.w);
                float mask = smoothstep(u_params.x, u_params.x + 0.2, edge);
                vec3 bg = orig * clamp(1.0 - u_params.z, 0.0, 1.0);
                vec3 outCol = mix(bg, u_color1.rgb, mask);
                fragColor = vec4(mix(orig, outCol, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String GLITCH_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform float u_time;
            uniform float u_intensity;
            uniform vec4 u_params;

            float hash(vec2 p)
            {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                float blocks = max(4.0, u_params.x);
                float tStep = floor(u_time * max(1.0, u_params.z));
                float band = floor(v_uv.y * blocks);
                float rnd = hash(vec2(band, tStep));
                float disp = (rnd > 0.72 ? (rnd - 0.86) * 0.22 : 0.0) * u_intensity;
                vec2 uv = vec2(fract(v_uv.x + disp), v_uv.y);
                float split = u_params.y * 0.025 * u_intensity;
                float r = texture(u_sampler, clamp(uv + vec2(split, 0.0), 0.0, 1.0)).r;
                float g = texture(u_sampler, clamp(uv, 0.0, 1.0)).g;
                float b = texture(u_sampler, clamp(uv - vec2(split, 0.0), 0.0, 1.0)).b;
                vec3 col = vec3(r, g, b);
                float noise = (hash(vec2(v_uv.x * 180.0 + tStep, v_uv.y * 180.0)) - 0.5) * u_params.w;
                col = clamp(col + noise, 0.0, 1.0);
                fragColor = vec4(mix(orig, col, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String CRT_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform float u_intensity;
            uniform vec4 u_params;

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 centered = v_uv * 2.0 - 1.0;
                float r2 = dot(centered, centered);
                vec2 curved = centered * (1.0 + u_params.y * r2);
                vec2 uv = curved * 0.5 + 0.5;
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0)
                {
                    fragColor = vec4(mix(orig, vec3(0.0), clamp(u_intensity, 0.0, 1.0)), 1.0);
                    return;
                }
                vec3 col = texture(u_sampler, uv).rgb;
                float scan = 1.0 - (0.5 + 0.5 * sin(uv.y * max(20.0, u_params.x) * 3.14159)) * u_params.z;
                float vig = clamp(1.0 - r2 * u_params.w, 0.0, 1.0);
                col *= scan * vig;
                fragColor = vec4(mix(orig, col, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String THERMAL_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform float u_time;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;
            uniform vec4 u_color2;

            float hash(vec2 p)
            {
                return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
            }

            vec3 heatRamp(float t)
            {
                vec3 c0 = vec3(0.04, 0.02, 0.25);
                vec3 c1 = vec3(0.65, 0.05, 0.55);
                vec3 c2 = vec3(1.0, 0.35, 0.0);
                vec3 c3 = vec3(1.0, 0.98, 0.65);
                if (t < 0.33) return mix(c0, c1, t / 0.33);
                if (t < 0.66) return mix(c1, c2, (t - 0.33) / 0.33);
                return mix(c2, c3, (t - 0.66) / 0.34);
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                float lum = dot(orig, vec3(0.2126, 0.7152, 0.0722));
                float t = clamp((lum - 0.5) * max(0.1, u_params.x) + 0.5 + u_params.z, 0.0, 1.0);
                t = clamp(t + (hash(v_uv * 240.0 + floor(u_time * 24.0)) - 0.5) * u_params.y, 0.0, 1.0);
                vec3 heat = heatRamp(t) * mix(u_color1.rgb, vec3(1.0), 0.5);
                fragColor = vec4(mix(orig, heat, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String INVERT_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec3 inv = vec3(1.0) - orig;
                float lum = dot(inv, vec3(0.2126, 0.7152, 0.0722));
                inv = mix(vec3(lum), inv, max(0.0, u_params.y));
                inv = clamp((inv - 0.5) * max(0.1, u_params.z) + 0.5, 0.0, 1.0);
                inv = mix(inv, inv * u_color1.rgb, clamp(u_params.w, 0.0, 1.0));
                fragColor = vec4(mix(orig, inv, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String SHOCKWAVE_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec2 u_center;

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
                vec2 delta = (v_uv - u_center) * aspect;
                float dist = length(delta);
                float radius = max(0.001, u_params.x);
                float width = max(0.005, u_params.y);
                float diff = abs(dist - radius);
                float ring = 1.0 - smoothstep(0.0, width, diff);
                vec2 dir = dist > 0.0001 ? normalize(v_uv - u_center) : vec2(0.0);
                float offset = ring * u_params.z * u_intensity;
                float chroma = u_params.w * offset;
                float r = texture(u_sampler, clamp(v_uv - dir * (offset + chroma), 0.0, 1.0)).r;
                float g = texture(u_sampler, clamp(v_uv - dir * offset, 0.0, 1.0)).g;
                float b = texture(u_sampler, clamp(v_uv - dir * (offset - chroma), 0.0, 1.0)).b;
                vec3 col = vec3(r, g, b);
                fragColor = vec4(mix(orig, col, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String CRIMSON_FLASH_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform float u_time;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;
            uniform vec4 u_color2;
            uniform vec2 u_center;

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

            float computeEdge(vec2 uv)
            {
                vec2 texel = 1.5 / max(u_resolution, vec2(1.0));
                float tl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, texel.y), 0.0, 1.0)).rgb);
                float tc = luma(texture(u_sampler, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb);
                float tr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, texel.y), 0.0, 1.0)).rgb);
                float ml = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, 0.0), 0.0, 1.0)).rgb);
                float mr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb);
                float bl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb);
                float bc = luma(texture(u_sampler, clamp(uv + vec2(0.0, -texel.y), 0.0, 1.0)).rgb);
                float br = luma(texture(u_sampler, clamp(uv + vec2(texel.x, -texel.y), 0.0, 1.0)).rgb);
                float gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                return clamp(length(vec2(gx, gy)), 0.0, 1.0);
            }

            float computeSpeedlines(vec2 uv, float strength, float density)
            {
                vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
                vec2 delta = (uv - u_center) * aspect;
                float dist = length(delta);
                float angle = atan(delta.y, delta.x);
                float stepTime = floor(u_time * 24.0);
                float sector = (angle / 6.2831853 + 0.5) * density;
                float id = floor(sector);
                float local = abs(fract(sector) - 0.5) * 2.0;
                float r1 = hash11(id * 17.31 + 13.7 + stepTime * 3.17);
                float r2 = hash11(id * 43.17 + 29.1 + stepTime * 7.31);
                float innerRadius = mix(0.18, 0.62, r1) * (1.15 - 0.45 * strength);
                float width = mix(0.08, 0.36, r2) * strength;
                float radialMask = smoothstep(innerRadius, innerRadius + 0.22, dist);
                float spike = 1.0 - smoothstep(width * 0.35, width, local);
                return radialMask * spike * strength;
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 toCenter = v_uv - u_center;
                float dist = length(toCenter);
                vec3 acc = vec3(0.0);
                const int SAMPLES = 8;
                for (int i = 0; i < SAMPLES; i++)
                {
                    float f = float(i) / float(SAMPLES - 1);
                    acc += texture(u_sampler, clamp(v_uv - toCenter * (0.08 * f), 0.0, 1.0)).rgb;
                }
                vec3 base = acc / float(SAMPLES);
                vec2 dir = dist > 0.0001 ? normalize(toCenter) : vec2(0.0);
                float shift = 0.025 * 0.22 * (0.25 + dist);
                base.r = mix(base.r, texture(u_sampler, clamp(v_uv + dir * shift, 0.0, 1.0)).r, 0.85);
                base.b = mix(base.b, texture(u_sampler, clamp(v_uv - dir * shift, 0.0, 1.0)).b, 0.85);

                float edgeMask = smoothstep(0.14, 0.48, computeEdge(v_uv) * max(0.0, u_params.w));
                float halfW = clamp(0.45 / max(u_params.y, 1.0), 0.005, 0.45);
                float t = smoothstep(u_params.x - halfW, u_params.x + halfW, luma(base));
                vec3 result = mix(u_color2.rgb, u_color1.rgb, t);
                result = mix(result, u_color2.rgb, edgeMask * 0.85);
                float lines = computeSpeedlines(v_uv, 0.70, 84.0);
                result = mix(result, u_color1.rgb, clamp(lines, 0.0, 1.0));
                result = mix(result, vec3(1.0, 0.165, 0.25), clamp(u_params.z * 0.55, 0.0, 0.8));
                fragColor = vec4(mix(orig, result, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String ELECTRIC_CYAN_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform float u_time;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;
            uniform vec4 u_color2;
            uniform vec2 u_center;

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

            float computeEdge(vec2 uv)
            {
                vec2 texel = 1.5 / max(u_resolution, vec2(1.0));
                float tl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, texel.y), 0.0, 1.0)).rgb);
                float tc = luma(texture(u_sampler, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb);
                float tr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, texel.y), 0.0, 1.0)).rgb);
                float ml = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, 0.0), 0.0, 1.0)).rgb);
                float mr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb);
                float bl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb);
                float bc = luma(texture(u_sampler, clamp(uv + vec2(0.0, -texel.y), 0.0, 1.0)).rgb);
                float br = luma(texture(u_sampler, clamp(uv + vec2(texel.x, -texel.y), 0.0, 1.0)).rgb);
                float gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                return clamp(length(vec2(gx, gy)), 0.0, 1.0);
            }

            float computeSpeedlines(vec2 uv, float strength, float density)
            {
                vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
                vec2 delta = (uv - u_center) * aspect;
                float dist = length(delta);
                float angle = atan(delta.y, delta.x);
                float stepTime = floor(u_time * 24.0);
                float sector = (angle / 6.2831853 + 0.5) * density;
                float id = floor(sector);
                float local = abs(fract(sector) - 0.5) * 2.0;
                float r1 = hash11(id * 17.31 + 13.7 + stepTime * 3.17);
                float r2 = hash11(id * 43.17 + 29.1 + stepTime * 7.31);
                float innerRadius = mix(0.18, 0.62, r1) * (1.15 - 0.45 * strength);
                float width = mix(0.08, 0.36, r2) * strength;
                float radialMask = smoothstep(innerRadius, innerRadius + 0.22, dist);
                float spike = 1.0 - smoothstep(width * 0.35, width, local);
                return radialMask * spike * strength;
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 toCenter = v_uv - u_center;
                float dist = length(toCenter);
                vec3 acc = vec3(0.0);
                const int SAMPLES = 8;
                for (int i = 0; i < SAMPLES; i++)
                {
                    float f = float(i) / float(SAMPLES - 1);
                    acc += texture(u_sampler, clamp(v_uv - toCenter * (0.07 * f), 0.0, 1.0)).rgb;
                }
                vec3 base = acc / float(SAMPLES);
                vec2 dir = dist > 0.0001 ? normalize(toCenter) : vec2(0.0);
                float shift = max(0.0, u_params.z) * 0.025 * (0.25 + dist);
                base.r = mix(base.r, texture(u_sampler, clamp(v_uv + dir * shift, 0.0, 1.0)).r, 0.85);
                base.b = mix(base.b, texture(u_sampler, clamp(v_uv - dir * shift, 0.0, 1.0)).b, 0.85);

                float edgeMask = smoothstep(0.14, 0.48, computeEdge(v_uv) * max(0.0, u_params.w));
                float halfW = clamp(0.45 / max(u_params.y, 1.0), 0.005, 0.45);
                float t = smoothstep(u_params.x - halfW, u_params.x + halfW, luma(base));
                vec3 result = mix(u_color2.rgb, u_color1.rgb, t);
                result = mix(result, u_color2.rgb, edgeMask * 0.85);
                float lines = computeSpeedlines(v_uv, 0.65, 90.0);
                result = mix(result, u_color1.rgb, clamp(lines, 0.0, 1.0));
                result = mix(result, vec3(0.25, 0.957, 1.0), 0.16);
                fragColor = vec4(mix(orig, result, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final String SOLAR_BURN_FRAG = """
            #version 150

            in vec2 v_uv;
            out vec4 fragColor;

            uniform sampler2D u_sampler;
            uniform vec2 u_resolution;
            uniform float u_time;
            uniform float u_intensity;
            uniform vec4 u_params;
            uniform vec4 u_color1;
            uniform vec4 u_color2;
            uniform vec2 u_center;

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

            float computeEdge(vec2 uv)
            {
                vec2 texel = 1.5 / max(u_resolution, vec2(1.0));
                float tl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, texel.y), 0.0, 1.0)).rgb);
                float tc = luma(texture(u_sampler, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb);
                float tr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, texel.y), 0.0, 1.0)).rgb);
                float ml = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, 0.0), 0.0, 1.0)).rgb);
                float mr = luma(texture(u_sampler, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb);
                float bl = luma(texture(u_sampler, clamp(uv + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb);
                float bc = luma(texture(u_sampler, clamp(uv + vec2(0.0, -texel.y), 0.0, 1.0)).rgb);
                float br = luma(texture(u_sampler, clamp(uv + vec2(texel.x, -texel.y), 0.0, 1.0)).rgb);
                float gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                return clamp(length(vec2(gx, gy)), 0.0, 1.0);
            }

            float computeSpeedlines(vec2 uv, float strength, float density)
            {
                vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
                vec2 delta = (uv - u_center) * aspect;
                float dist = length(delta);
                float angle = atan(delta.y, delta.x);
                float stepTime = floor(u_time * 24.0);
                float sector = (angle / 6.2831853 + 0.5) * density;
                float id = floor(sector);
                float local = abs(fract(sector) - 0.5) * 2.0;
                float r1 = hash11(id * 17.31 + 13.7 + stepTime * 3.17);
                float r2 = hash11(id * 43.17 + 29.1 + stepTime * 7.31);
                float innerRadius = mix(0.18, 0.62, r1) * (1.15 - 0.45 * strength);
                float width = mix(0.08, 0.36, r2) * strength;
                float radialMask = smoothstep(innerRadius, innerRadius + 0.22, dist);
                float spike = 1.0 - smoothstep(width * 0.35, width, local);
                return radialMask * spike * strength;
            }

            void main()
            {
                vec3 orig = texture(u_sampler, v_uv).rgb;
                vec2 toCenter = v_uv - u_center;
                float dist = length(toCenter);
                float zoom = clamp(u_params.w, 0.0, 0.3);
                vec3 acc = vec3(0.0);
                const int SAMPLES = 8;
                for (int i = 0; i < SAMPLES; i++)
                {
                    float f = float(i) / float(SAMPLES - 1);
                    acc += texture(u_sampler, clamp(v_uv - toCenter * (zoom * f), 0.0, 1.0)).rgb;
                }
                vec3 base = acc / float(SAMPLES);
                vec2 dir = dist > 0.0001 ? normalize(toCenter) : vec2(0.0);
                float shift = 0.18 * 0.025 * (0.25 + dist);
                base.r = mix(base.r, texture(u_sampler, clamp(v_uv + dir * shift, 0.0, 1.0)).r, 0.85);
                base.b = mix(base.b, texture(u_sampler, clamp(v_uv - dir * shift, 0.0, 1.0)).b, 0.85);

                float edgeMask = smoothstep(0.14, 0.48, computeEdge(v_uv) * 0.50);
                float halfW = clamp(0.45 / max(u_params.y, 1.0), 0.005, 0.45);
                float t = smoothstep(u_params.x - halfW, u_params.x + halfW, luma(base));
                vec3 result = mix(u_color2.rgb, u_color1.rgb, t);
                result = mix(result, u_color2.rgb, edgeMask * 0.85);
                float lines = computeSpeedlines(v_uv, 0.60, 60.0);
                result = mix(result, u_color1.rgb, clamp(lines, 0.0, 1.0));
                result = mix(result, vec3(1.0, 0.95, 0.75), clamp(u_params.z * 0.74, 0.0, 0.85));
                fragColor = vec4(mix(orig, result, clamp(u_intensity, 0.0, 1.0)), 1.0);
            }
            """;

    private static final Map<ShaderPreset, Integer> BUILTIN_PROGRAMS = new EnumMap<>(ShaderPreset.class);
    private static final Map<Link, CustomProgram> CUSTOM_PROGRAMS = new HashMap<>();

    private static int vao;
    private static int vbo;
    private static Texture tempTex;
    private static int tempFbo;
    private static int tempW;
    private static int tempH;


    public static void apply(List<ShaderEffect> effects)
    {
        if (effects.isEmpty())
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

        ensureQuad();

        for (ShaderEffect effect : effects)
        {
            if (effect.intensity <= 0.0001F)
            {
                continue;
            }

            copyFramebufferToTemp(fb, fbW, fbH);

            if (effect.preset == ShaderPreset.DEEP_GLOW)
            {
                DeepGlowPass.apply(fb, fbW, fbH, tempTex, vao, effect);
            }
            else
            {
                int prog = resolveProgram(effect);

                if (prog != 0)
                {
                    applySingleProgram(fb, fbW, fbH, prog, effect);
                }
            }
        }
    }


    /**
     * Forces a cached custom {@code .fsh} shader to re-read and recompile on next frame.
     */
    public static void reload(Link link)
    {
        if (link == null)
        {
            return;
        }

        CustomProgram removed = CUSTOM_PROGRAMS.remove(link);

        if (removed != null && removed.program != 0)
        {
            GL20.glDeleteProgram(removed.program);
        }
    }


    /**
     * Returns the last compile or load error for the given custom shader {@link Link}, or {@code null} if OK.
     */
    public static String getLastError(Link link)
    {
        if (link == null)
        {
            return null;
        }

        CustomProgram entry = CUSTOM_PROGRAMS.get(link);

        return entry == null ? null : entry.error;
    }


    static int compileProgram(String fragSource, String label)
    {
        return compileProgramWithError(fragSource, label, null);
    }


    private static int compileProgramWithError(String fragSource, String label, StringBuilder errorOut)
    {
        int vert = compileShader(GL20.GL_VERTEX_SHADER, VERT, label + " Vertex", errorOut);

        if (vert == 0)
        {
            return 0;
        }

        int frag = compileShader(GL20.GL_FRAGMENT_SHADER, fragSource, label + " Fragment", errorOut);

        if (frag == 0)
        {
            GL20.glDeleteShader(vert);

            return 0;
        }

        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vert);
        GL20.glAttachShader(program, frag);
        GL20.glBindAttribLocation(program, 0, "a_pos");
        GL20.glBindAttribLocation(program, 1, "a_uv");
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vert);
        GL20.glDeleteShader(frag);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            String log = GL20.glGetProgramInfoLog(program);

            BBSLog.error("SCREEN_SHADER", "LINK_FAIL", "shader", label, "log", log);

            if (errorOut != null)
            {
                errorOut.append(log);
            }

            GL20.glDeleteProgram(program);

            return 0;
        }

        return program;
    }


    private static int compileShader(int type, String source, String label, StringBuilder errorOut)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            String log = GL20.glGetShaderInfoLog(shader);

            BBSLog.error("SCREEN_SHADER", "COMPILE_FAIL", "shader", label, "log", log);

            if (errorOut != null)
            {
                errorOut.append(log);
            }

            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private static int resolveProgram(ShaderEffect effect)
    {
        if (effect.preset == ShaderPreset.CUSTOM_FILE)
        {
            return resolveCustomProgram(effect.shaderLink);
        }

        return BUILTIN_PROGRAMS.computeIfAbsent(effect.preset, (p) ->
        {
            String src = getBuiltinSource(p);

            return src == null ? 0 : compileProgram(src, p.name());
        });
    }


    private static int resolveCustomProgram(Link link)
    {
        if (link == null)
        {
            return 0;
        }

        CustomProgram cached = CUSTOM_PROGRAMS.get(link);

        if (cached != null)
        {
            return cached.program;
        }

        StringBuilder err = new StringBuilder();
        int program = 0;

        try (InputStream stream = BBSMod.getProvider().getAsset(link))
        {
            String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            program = compileProgramWithError(source, link.toString(), err);
        }
        catch (Exception e)
        {
            err.append("Failed to load shader: ").append(e.getMessage());
        }

        CUSTOM_PROGRAMS.put(link, new CustomProgram(program, err.length() > 0 ? err.toString().trim() : null));

        return program;
    }


    private static String getBuiltinSource(ShaderPreset preset)
    {
        return switch (preset)
        {
            case SOBEL_OUTLINE -> SOBEL_FRAG;
            case GLITCH_RGB -> GLITCH_FRAG;
            case CRT_SCANLINE -> CRT_FRAG;
            case THERMAL_VISION -> THERMAL_FRAG;
            case NEGATIVE_INVERT -> INVERT_FRAG;
            case SHOCKWAVE_RIPPLE -> SHOCKWAVE_FRAG;
            case CRIMSON_FLASH -> CRIMSON_FLASH_FRAG;
            case ELECTRIC_CYAN -> ELECTRIC_CYAN_FRAG;
            case SOLAR_BURN -> SOLAR_BURN_FRAG;
            default -> null;
        };
    }


    private static void applySingleProgram(Framebuffer fb, int fbW, int fbH, int program, ShaderEffect e)
    {
        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        fb.beginWrite(false);
        RenderSystem.viewport(0, 0, fbW, fbH);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();

        GL20.glUseProgram(program);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        tempTex.bind();

        setUniform1i(program, "u_sampler", 0);
        setUniform2f(program, "u_resolution", fbW, fbH);
        setUniform1f(program, "u_time", e.time);
        setUniform1f(program, "u_intensity", e.intensity);
        setUniform4f(program, "u_params", e.param1, e.param2, e.param3, e.param4);
        setUniformColor(program, "u_color1", e.color1);
        setUniformColor(program, "u_color2", e.color2);
        setUniform2f(program, "u_center", e.centerX, e.centerY);

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);

        GL20.glUseProgram(0);
        tempTex.unbind();

        RenderSystem.enableBlend();
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        fb.beginWrite(false);
    }


    private static void setUniform1i(int program, String name, int val)
    {
        int loc = GL20.glGetUniformLocation(program, name);

        if (loc >= 0)
        {
            GL20.glUniform1i(loc, val);
        }
    }


    private static void setUniform1f(int program, String name, float val)
    {
        int loc = GL20.glGetUniformLocation(program, name);

        if (loc >= 0)
        {
            GL20.glUniform1f(loc, val);
        }
    }


    private static void setUniform2f(int program, String name, float x, float y)
    {
        int loc = GL20.glGetUniformLocation(program, name);

        if (loc >= 0)
        {
            GL20.glUniform2f(loc, x, y);
        }
    }


    private static void setUniform4f(int program, String name, float x, float y, float z, float w)
    {
        int loc = GL20.glGetUniformLocation(program, name);

        if (loc >= 0)
        {
            GL20.glUniform4f(loc, x, y, z, w);
        }
    }


    private static void setUniformColor(int program, String name, int argb)
    {
        setUniform4f(
            program,
            name,
            ((argb >> 16) & 0xFF) / 255F,
            ((argb >> 8) & 0xFF) / 255F,
            (argb & 0xFF) / 255F,
            ((argb >> 24) & 0xFF) / 255F
        );
    }


    private static void ensureQuad()
    {
        if (vao != 0)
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


    private record CustomProgram(int program, String error)
    {}
}
