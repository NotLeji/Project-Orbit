package mchorse.bbs_mod.graphics.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.camera.clips.screen.ColorEffect;
import mchorse.bbs_mod.camera.clips.screen.GrainEffect;
import mchorse.bbs_mod.camera.clips.screen.HalftoneEffect;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Raw OpenGL fullscreen post-processing pipeline for color grading, vignette, halftone,
 * and cinematic effects with ping-pong framebuffer copy and motion trail accumulation.
 */
public class ColorGradeRenderer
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

            /* Vignette */
            uniform float u_vigStr;
            uniform float u_vigSmooth;
            uniform vec3 u_vigColor;
            uniform float u_vigRadius;
            uniform vec2 u_vigCenter;

            /* Color grade */
            uniform float u_brightness;
            uniform float u_contrast;
            uniform float u_saturation;
            uniform float u_hue;
            uniform vec3 u_lift;
            uniform vec3 u_gamma;
            uniform vec3 u_gain;
            uniform float u_temperature;
            uniform float u_tint;
            uniform float u_vibrance;
            uniform float u_fadedFilm;
            uniform float u_sharpen;
            uniform vec3 u_shadowTint;
            uniform vec3 u_midtoneTint;
            uniform vec3 u_highlightTint;
            uniform float u_tintBalance;
            uniform int u_curvesEnabled;
            uniform sampler2D u_curvesTex;
            uniform vec4 u_overlayColor;

            /* Color grade mask */
            uniform int u_maskShape;
            uniform vec2 u_maskCenter;
            uniform vec2 u_maskSize;
            uniform float u_maskRotation;
            uniform float u_maskFeather;
            uniform float u_maskRoundness;
            uniform float u_maskOpacity;
            uniform int u_maskInvert;
            uniform int u_maskVertCount;
            uniform vec2 u_maskVerts[64];

            /* Film grain */
            uniform float u_grainStr;
            uniform float u_grainSize;
            uniform float u_grainSeed;

            /* UV distortion */
            uniform vec2 u_distort;

            /* Cinematic effects */
            uniform float u_chromatic;
            uniform float u_chromaticRadius;
            uniform float u_chromaticFeather;
            uniform vec2 u_chromaticCenter;
            uniform float u_vhs;
            uniform float u_lensDistortion;
            uniform float u_lensRadiusX;
            uniform float u_lensRadiusY;
            uniform float u_lensHardness;
            uniform float u_lensSharpen;
            uniform float u_vintage;
            uniform float u_radialBlur;
            uniform float u_radialBlurRadius;
            uniform float u_radialBlurFeather;
            uniform float u_rain;
            uniform float u_dust;
            uniform float u_lightLeak;
            uniform float u_heatStrength;
            uniform float u_heatSpeed;
            uniform float u_heatScale;
            uniform float u_time;
            uniform vec2 u_lensCenter;
            uniform vec2 u_radialBlurCenter;
            uniform vec2 u_lightLeakCenter;
            uniform float u_pixelation;

            /* Motion Blur & Trail */
            uniform float u_motionBlur;
            uniform float u_motionTrail;
            uniform vec2 u_motionVelocity;
            uniform sampler2D u_trailTex;

            /* Halftone */
            uniform int u_halftoneEnabled;
            uniform int u_halftoneMode;
            uniform vec3 u_halftoneInk;
            uniform float u_halftoneCells;
            uniform float u_halftoneHighlightThresh;
            uniform float u_halftoneDotSoftness;
            uniform float u_halftoneAngle;

            /* --- HSL helpers --- */

            vec3 rgb2hsl(vec3 c)
            {
                float maxC = max(c.r, max(c.g, c.b));
                float minC = min(c.r, min(c.g, c.b));
                float delta = maxC - minC;
                float l = (maxC + minC) * 0.5;
                float s = delta < 1e-5 ? 0.0 : delta / (1.0 - abs(2.0 * l - 1.0));
                float h = 0.0;
                if (delta > 1e-5)
                {
                    if      (maxC == c.r) h = mod((c.g - c.b) / delta, 6.0) / 6.0;
                    else if (maxC == c.g) h = ((c.b - c.r) / delta + 2.0) / 6.0;
                    else                  h = ((c.r - c.g) / delta + 4.0) / 6.0;
                }
                return vec3(h, s, l);
            }

            vec3 hsl2rgb(vec3 c)
            {
                float h = c.x, s = c.y, l = c.z;
                float C = (1.0 - abs(2.0 * l - 1.0)) * s;
                float X = C * (1.0 - abs(mod(h * 6.0, 2.0) - 1.0));
                float m = l - C * 0.5;
                vec3 rgb;
                if      (h < 1.0 / 6.0) rgb = vec3(C, X, 0.0);
                else if (h < 2.0 / 6.0) rgb = vec3(X, C, 0.0);
                else if (h < 3.0 / 6.0) rgb = vec3(0.0, C, X);
                else if (h < 4.0 / 6.0) rgb = vec3(0.0, X, C);
                else if (h < 5.0 / 6.0) rgb = vec3(X, 0.0, C);
                else                     rgb = vec3(C, 0.0, X);
                return rgb + m;
            }

            float hash(vec2 p)
            {
                return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
            }

            float heatNoise(vec2 p)
            {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);

                float a = hash(i);
                float b = hash(i + vec2(1.0, 0.0));
                float c = hash(i + vec2(0.0, 1.0));
                float d = hash(i + vec2(1.0, 1.0));

                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }

            float heatFbm(vec2 p)
            {
                float value = 0.0;
                float amplitude = 0.5;
                float frequency = 1.0;

                for (int i = 0; i < 4; i++)
                {
                    value += amplitude * heatNoise(p * frequency);
                    frequency *= 2.0;
                    amplitude *= 0.5;
                }

                return value;
            }

            float sdRoundedBox(vec2 p, vec2 b, float r)
            {
                vec2 q = abs(p) - b + vec2(r);
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float sdPolygonMask(vec2 p, float aspect)
            {
                int n = min(u_maskVertCount, 64);
                if (n < 3)
                {
                    return 1.0;
                }

                vec2 qa = vec2(p.x * aspect, p.y);
                float minDist2 = 1e9;
                float s = 1.0;

                for (int i = 0; i < 64; i++)
                {
                    if (i >= n)
                    {
                        break;
                    }

                    int j = (i + n - 1) % n;
                    vec2 vi = vec2(u_maskVerts[i].x * aspect, u_maskVerts[i].y);
                    vec2 vj = vec2(u_maskVerts[j].x * aspect, u_maskVerts[j].y);
                    vec2 e = vj - vi;
                    vec2 w = qa - vi;
                    vec2 b = w - e * clamp(dot(w, e) / max(dot(e, e), 1e-8), 0.0, 1.0);
                    minDist2 = min(minDist2, dot(b, b));

                    bvec3 cond = bvec3(qa.y >= vi.y, qa.y < vj.y, e.x * w.y > e.y * w.x);
                    if (all(cond) || all(not(cond)))
                    {
                        s = -s;
                    }
                }

                return s * sqrt(minDist2);
            }

            float evaluateColorMask(vec2 uv, float aspect)
            {
                vec2 screenUV = vec2(uv.x, 1.0 - uv.y);
                vec2 d = vec2((screenUV.x - u_maskCenter.x) * aspect, screenUV.y - u_maskCenter.y);
                float cosA = cos(-u_maskRotation);
                float sinA = sin(-u_maskRotation);
                vec2 localP = vec2(d.x * cosA - d.y * sinA, d.x * sinA + d.y * cosA);
                float feather = max(0.0, u_maskFeather);
                float mask = 1.0;

                if (u_maskShape == 1)
                {
                    vec2 halfSize = max(vec2(0.002), vec2(u_maskSize.x * 0.5 * aspect, u_maskSize.y * 0.5));
                    float maxR = min(halfSize.x, halfSize.y);
                    float r = clamp(u_maskRoundness, 0.0, 1.0) * maxR;
                    float dist = sdRoundedBox(localP, halfSize, r);
                    mask = feather < 0.0005 ? step(dist, 0.0) : (1.0 - smoothstep(-feather * 0.5, feather * 0.5, dist));
                }
                else if (u_maskShape == 2)
                {
                    vec2 halfSize = max(vec2(0.002), vec2(u_maskSize.x * 0.5 * aspect, u_maskSize.y * 0.5));
                    vec2 q = localP / halfSize;
                    float k0 = length(q);
                    float k1 = length(q / halfSize);
                    float dist = k0 < 1e-5 ? -min(halfSize.x, halfSize.y) : k0 * (k0 - 1.0) / max(k1, 1e-5);
                    mask = feather < 0.0005 ? step(dist, 0.0) : (1.0 - smoothstep(-feather * 0.5, feather * 0.5, dist));
                }
                else if (u_maskShape == 3)
                {
                    vec2 axis = vec2(cos(u_maskRotation), sin(u_maskRotation));
                    float proj = dot(d, axis);
                    mask = feather < 0.0005 ? step(0.0, proj) : smoothstep(-feather * 0.5, feather * 0.5, proj);
                }
                else if (u_maskShape == 4 || u_maskShape == 5)
                {
                    float dist = sdPolygonMask(screenUV, aspect);
                    mask = feather < 0.0005 ? step(dist, 0.0) : (1.0 - smoothstep(-feather * 0.5, feather * 0.5, dist));
                }

                if (u_maskInvert == 1)
                {
                    mask = 1.0 - mask;
                }

                return clamp(mask * clamp(u_maskOpacity, 0.0, 1.0), 0.0, 1.0);
            }

            void main()
            {
                /* Fisheye on the copied native-FOV frame. Radius/hardness define a
                 * local lens mask; the warp is fit in UV space so it never stretches
                 * framebuffer edges into the rim. */
                vec2 distortedUV = v_uv;
                float lensMask = 0.0;
                if (abs(u_lensDistortion) > 0.001 && (u_lensRadiusX > 0.001 || u_lensRadiusY > 0.001))
                {
                    vec2 uvOffset = v_uv - u_lensCenter;
                    float k = u_lensDistortion;
                    float cornerRadius = 0.70710678;
                    float radiusX = max(u_lensRadiusX * cornerRadius, 1.0e-6);
                    float radiusY = max(u_lensRadiusY * cornerRadius, 1.0e-6);
                    vec2 scaled = uvOffset / vec2(radiusX, radiusY);
                    float rNorm = length(scaled);
                    float localR2 = min(0.5, 0.5 * dot(scaled, scaled));
                    float hardness = clamp(u_lensHardness, 0.0, 1.0);
                    /* Relative feather so circular X=Y matches the previous radius behavior. */
                    float feather = (1.0 - hardness) * 0.75;

                    if (feather < 0.0001)
                    {
                        lensMask = step(rNorm, 1.0);
                    }
                    else
                    {
                        lensMask = 1.0 - smoothstep(max(0.0, 1.0 - feather), 1.0 + feather, rNorm);
                    }

                    vec2 passthroughUV = v_uv;
                    vec2 warpedUV = v_uv;

                    if (k > 0.0)
                    {
                        /* Isotropic fit (one scale for X and Y) so the warp keeps its
                         * radial direction - per-axis squash breaks the radius look.
                         * extent caps at the screen half-edge so radius>1 (common when
                         * unlocking X/Y) still keeps samples inside [0,1]. */
                        float extent = min(0.5, max(radiusX, radiusY) * (1.0 + feather));
                        float fitScale = max(1.0, extent * (1.0 + k * 0.5) / 0.5);
                        vec2 raw = uvOffset * (1.0 + k * localR2) / fitScale;
                        /* Safety: shrink isotropically if anything still exceeds the
                         * UV square (feather / extreme ellipses). Preserves angle. */
                        float box = max(abs(raw.x), abs(raw.y));

                        if (box > 0.5)
                        {
                            raw *= 0.5 / box;
                        }

                        warpedUV = raw + u_lensCenter;
                    }
                    else
                    {
                        /* Negative intensity: use 1/(1+|k|*r^2) instead of 1+k*r^2.
                         * The reciprocal keeps zooming in smoothly for arbitrarily strong negatives. */
                        float scale = 1.0 / max(1.0 - k * localR2, 0.001);
                        vec2 raw = uvOffset * scale;
                        float box = max(abs(raw.x), abs(raw.y));

                        if (box > 0.5)
                        {
                            raw *= 0.5 / box;
                        }

                        warpedUV = raw + u_lensCenter;
                    }

                    distortedUV = mix(passthroughUV, warpedUV, clamp(lensMask, 0.0, 1.0));
                }

                vec2 sampleUV = distortedUV + u_distort;

                /* VHS Horizontal Glitch displacement before sampling */
                if (abs(u_vhs) > 0.001)
                {
                    float glitchNoise = hash(vec2(floor(sampleUV.y * 80.0), floor(u_time * 12.0)));
                    if (glitchNoise > 0.95 - (u_vhs * 0.05))
                    {
                        sampleUV.x += sin(sampleUV.y * 30.0 + u_time * 10.0) * 0.02 * u_vhs;
                    }
                }

                distortedUV = sampleUV;

                /* Lens Dirt & Rain Overlay (Procedural raindrops and static spots refraction) */
                if (abs(u_rain) > 0.001)
                {
                    /* Falling rain droplets grid */
                    vec2 rainUV = distortedUV * vec2(8.0, 4.5);
                    rainUV.y += u_time * 1.2;
                    vec2 cell = fract(rainUV) - vec2(0.5);
                    vec2 id = floor(rainUV);
                    float dropSeed = hash(id);
                    if (dropSeed > 0.45)
                    {
                        float size = 0.22 * (0.4 + 0.6 * sin(u_time * 1.5 + dropSeed * 6.28));
                        float d = length(cell);
                        if (d < size)
                        {
                            vec2 refractOffset = cell * (size - d) * 1.5;
                            distortedUV += refractOffset * u_rain;
                        }
                    }

                    /* Static lens dirt / condensation drops */
                    vec2 dirtUV = distortedUV * vec2(12.0, 9.0);
                    vec2 dirtCell = fract(dirtUV) - vec2(0.5);
                    vec2 dirtId = floor(dirtUV);
                    float dirtSeed = hash(dirtId);
                    if (dirtSeed > 0.72)
                    {
                        float d = length(dirtCell);
                        float size = 0.12 * dirtSeed;
                        if (d < size)
                        {
                            distortedUV += dirtCell * (size - d) * 0.4 * u_rain;
                        }
                    }
                }

                /* Heat distortion waves */
                if (abs(u_heatStrength) > 0.001)
                {
                    float heatTime = u_time * u_heatSpeed;
                    vec2 distortCoord = distortedUV * u_heatScale + vec2(0.0, heatTime * 0.1);
                    float noiseX = heatFbm(distortCoord + vec2(heatTime * 0.3, 0.0));
                    float noiseY = heatFbm(distortCoord + vec2(0.0, heatTime * 0.2));
                    vec2 heatOffset = (vec2(noiseX, noiseY) * 2.0 - 1.0) * u_heatStrength;
                    distortedUV = clamp(distortedUV + heatOffset, 0.0, 1.0);
                }

                /* Pixelation */
                if (u_pixelation > 0.5)
                {
                    vec2 texSize = vec2(textureSize(u_sampler, 0));
                    vec2 cells = texSize / vec2(u_pixelation);
                    distortedUV = floor(distortedUV * cells) / cells;
                }

                /* Chromatic Aberration splitting */
                vec2 uvRed = distortedUV;
                vec2 uvGreen = distortedUV;
                vec2 uvBlue = distortedUV;
                if (abs(u_chromatic) > 0.001)
                {
                    vec2 texSize = max(vec2(1.0), vec2(textureSize(u_sampler, 0)));
                    float aspect = texSize.x / texSize.y;
                    vec2 delta = distortedUV - u_chromaticCenter;
                    float dist = length(delta);
                    float aspectDist = length(vec2(delta.x * aspect, delta.y));
                    float mask = 1.0;

                    if (u_chromaticRadius > 0.0001)
                    {
                        float f = max(0.0001, u_chromaticFeather);
                        mask = smoothstep(u_chromaticRadius, u_chromaticRadius + f, aspectDist);
                    }

                    vec2 dir = dist > 1.0e-6 ? delta / dist : vec2(1.0, 0.0);
                    float amount = dist * u_chromatic * mask;
                    uvRed  = clamp(distortedUV + dir * amount, 0.0, 1.0);
                    uvBlue = clamp(distortedUV - dir * amount, 0.0, 1.0);
                }

                float r = texture(u_sampler, uvRed).r;
                float g = texture(u_sampler, uvGreen).g;
                float b = texture(u_sampler, uvBlue).b;
                vec3 rgb = vec3(r, g, b);

                /* Radial center sharpen for positive fisheye (soft center from FOV-widen). */
                if (abs(u_lensSharpen) > 0.001 && abs(u_lensDistortion) > 0.001)
                {
                    vec2 texel = 1.0 / vec2(textureSize(u_sampler, 0));
                    vec3 blur = texture(u_sampler, clamp(distortedUV + vec2(texel.x, 0.0), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV - vec2(texel.x, 0.0), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(0.0, texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV - vec2(0.0, texel.y), 0.0, 1.0)).rgb;
                    blur *= 0.25;
                    vec3 sharp = rgb + (rgb - blur) * u_lensSharpen;
                    float centerW = 1.0 - smoothstep(0.0, 0.85, length(v_uv - u_lensCenter) / 0.70710678);
                    float sharpenW = clamp(abs(u_lensSharpen), 0.0, 2.0) * centerW * max(lensMask, 0.0);
                    rgb = mix(rgb, sharp, clamp(sharpenW, 0.0, 1.0));
                }

                vec3 preGradeRgb = rgb;

                /* Lumetri 3x3 unsharp mask before blur/trail passes so u_sampler neighbors match rgb */
                if (abs(u_sharpen) > 0.001)
                {
                    vec2 texel = 1.0 / max(vec2(1.0), vec2(textureSize(u_sampler, 0)));
                    vec3 blur3x3 = texture(u_sampler, clamp(distortedUV + vec2(-texel.x, -texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(0.0, -texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(texel.x, -texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(-texel.x, 0.0), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(texel.x, 0.0), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(-texel.x, texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(0.0, texel.y), 0.0, 1.0)).rgb
                        + texture(u_sampler, clamp(distortedUV + vec2(texel.x, texel.y), 0.0, 1.0)).rgb;
                    rgb = rgb + (rgb - blur3x3 * 0.125) * u_sharpen;
                }

                /* Radial Action Blur */
                if (abs(u_radialBlur) > 0.001)
                {
                    vec2 texSize = max(vec2(1.0), vec2(textureSize(u_sampler, 0)));
                    float aspect = texSize.x / texSize.y;
                    vec2 delta = distortedUV - u_radialBlurCenter;
                    float dist = length(vec2(delta.x * aspect, delta.y));
                    float mask = 1.0;

                    if (u_radialBlurRadius > 0.0001)
                    {
                        float f = max(0.0001, u_radialBlurFeather);
                        mask = smoothstep(u_radialBlurRadius, u_radialBlurRadius + f, dist);
                    }

                    vec2 blurDir = delta * (u_radialBlur * mask) * 0.12;
                    vec3 blurRGB = vec3(0.0);
                    blurRGB += texture(u_sampler, clamp(distortedUV - blurDir * 2.0, 0.0, 1.0)).rgb;
                    blurRGB += texture(u_sampler, clamp(distortedUV - blurDir, 0.0, 1.0)).rgb;
                    blurRGB += rgb;
                    blurRGB += texture(u_sampler, clamp(distortedUV + blurDir, 0.0, 1.0)).rgb;
                    blurRGB += texture(u_sampler, clamp(distortedUV + blurDir * 2.0, 0.0, 1.0)).rgb;
                    rgb = blurRGB / 5.0;
                }

                /* Motion Blur (Camera Velocity Directional Blur) */
                if (abs(u_motionBlur) > 0.001 && length(u_motionVelocity) > 1.0e-5)
                {
                    vec2 vel = u_motionVelocity * u_motionBlur * 0.15;
                    vec3 blur = rgb;
                    const float SAMPLES[7] = float[7](-0.75, -0.5, -0.25, 0.0, 0.25, 0.5, 0.75);
                    for (int i = 0; i < 7; i++)
                    {
                        blur += texture(u_sampler, clamp(distortedUV + vel * SAMPLES[i], 0.0, 1.0)).rgb;
                    }
                    rgb = blur / 8.0;
                }

                /* Motion Trail (Accumulation Buffer) */
                if (abs(u_motionTrail) > 0.001)
                {
                    vec3 trail = texture(u_trailTex, v_uv).rgb;
                    rgb = mix(rgb, trail, clamp(abs(u_motionTrail) * 0.85, 0.0, 0.90));
                }

                /* 0 - Lumetri White Balance */
                if (abs(u_temperature) > 0.001 || abs(u_tint) > 0.001)
                {
                    rgb.r += u_temperature * 0.15 + u_tint * 0.05;
                    rgb.g -= u_tint * 0.12;
                    rgb.b -= u_temperature * 0.15 - u_tint * 0.05;
                }

                /* 1 - Lift / Gamma / Gain */
                rgb = rgb * (vec3(1.0) + u_gain);
                rgb = sign(rgb) * pow(max(abs(rgb), vec3(1e-4)), max(vec3(1e-4), vec3(1.0) / (vec3(1.0) + u_gamma)));
                rgb = rgb + u_lift;

                /* 2 - Brightness, contrast, faded film, and split toning */
                rgb = rgb + u_brightness;
                rgb = vec3(0.5) + (1.0 + u_contrast) * (rgb - vec3(0.5));

                if (u_fadedFilm > 0.001)
                {
                    float fadeFloor = clamp(u_fadedFilm * 0.15, 0.0, 0.45);
                    rgb = rgb * (1.0 - fadeFloor) + vec3(fadeFloor);
                }

                if (dot(abs(u_shadowTint), vec3(1.0)) > 0.001 || dot(abs(u_midtoneTint), vec3(1.0)) > 0.001 || dot(abs(u_highlightTint), vec3(1.0)) > 0.001)
                {
                    float toneLuma = clamp(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
                    float pivot = clamp(0.5 - u_tintBalance * 0.35, 0.05, 0.95);
                    float hiW = smoothstep(0.0, 1.0, clamp((toneLuma - pivot * 0.5) / max(0.05, 1.0 - pivot * 0.5), 0.0, 1.0));
                    float shW = 1.0 - hiW;
                    float midW = 1.0 - abs(toneLuma - pivot) / max(0.05, max(pivot, 1.0 - pivot));
                    midW = smoothstep(0.0, 1.0, clamp(midW, 0.0, 1.0));
                    rgb += (u_shadowTint * shW + u_midtoneTint * midW + u_highlightTint * hiW) * 0.35;
                }

                if (u_curvesEnabled == 1)
                {
                    rgb.r = texture(u_curvesTex, vec2((clamp(rgb.r, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).r;
                    rgb.g = texture(u_curvesTex, vec2((clamp(rgb.g, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).g;
                    rgb.b = texture(u_curvesTex, vec2((clamp(rgb.b, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).b;
                    rgb.r = texture(u_curvesTex, vec2((clamp(rgb.r, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).a;
                    rgb.g = texture(u_curvesTex, vec2((clamp(rgb.g, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).a;
                    rgb.b = texture(u_curvesTex, vec2((clamp(rgb.b, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.5)).a;
                }

                /* 3 - Vibrance & Saturation */
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                if (abs(u_vibrance) > 0.001)
                {
                    float maxChan = max(rgb.r, max(rgb.g, rgb.b));
                    float minChan = min(rgb.r, min(rgb.g, rgb.b));
                    float curSat = maxChan - minChan;
                    float vibBoost = u_vibrance * (1.0 - clamp(curSat, 0.0, 1.0));
                    rgb = mix(vec3(luma), rgb, 1.0 + vibBoost);
                }
                rgb = mix(vec3(luma), rgb, 1.0 + u_saturation);

                /* 4 - Hue rotation */
                if (abs(u_hue) > 0.01)
                {
                    vec3 hsl = rgb2hsl(rgb);
                    hsl.x = fract(hsl.x + u_hue / 360.0);
                    rgb = hsl2rgb(hsl);
                }

                if (u_overlayColor.a > 0.001)
                {
                    rgb = mix(rgb, u_overlayColor.rgb, clamp(u_overlayColor.a, 0.0, 1.0));
                }

                if (u_maskShape != 0)
                {
                    vec2 maskTexSize = max(vec2(1.0), vec2(textureSize(u_sampler, 0)));
                    float maskAspect = maskTexSize.x / maskTexSize.y;
                    float gradeMask = evaluateColorMask(v_uv, maskAspect);
                    rgb = mix(preGradeRgb, rgb, gradeMask);
                }

                /* Halftone (Screen-tone) */
                if (u_halftoneEnabled == 1 && u_halftoneCells > 0.0)
                {
                    vec2 texSize = vec2(textureSize(u_sampler, 0));
                    float invAspect = texSize.y / texSize.x;
                    vec2 centered = distortedUV - 0.5;
                    vec2 aspectPos = vec2(centered.x, centered.y * invAspect);

                    float rad = radians(u_halftoneAngle);
                    float cosA = cos(rad);
                    float sinA = sin(rad);
                    vec2 rotPos = vec2(aspectPos.x * cosA - aspectPos.y * sinA, aspectPos.x * sinA + aspectPos.y * cosA);

                    vec2 grid = rotPos * u_halftoneCells;
                    vec2 cellIndex = floor(grid);
                    vec2 local = fract(grid);

                    vec2 cellCenterRot = (cellIndex + 0.5) / u_halftoneCells;
                    vec2 unrotAspect = vec2(cellCenterRot.x * cosA + cellCenterRot.y * sinA, -cellCenterRot.x * sinA + cellCenterRot.y * cosA);
                    vec2 sampleUV = clamp(vec2(unrotAspect.x, unrotAspect.y / invAspect) + 0.5, 0.0, 1.0);

                    vec3 cellSample = texture(u_sampler, sampleUV).rgb;
                    float lum = dot(cellSample, vec3(0.2126, 0.7152, 0.0722));

                    float hThresh = max(0.01, u_halftoneHighlightThresh);
                    float darkness = clamp((hThresh - lum) / hThresh, 0.0, 1.0);

                    float r = 0.71 * sqrt(darkness);
                    float dist = length(local - vec2(0.5));
                    float softness = max(0.001, u_halftoneDotSoftness);
                    float mask = 1.0 - smoothstep(r - softness, r + softness, dist);

                    if (darkness <= 0.0001)
                    {
                        mask = 0.0;
                    }

                    vec3 baseColor = (u_halftoneMode == 1) ? rgb : vec3(1.0);
                    rgb = mix(baseColor, u_halftoneInk, mask);
                }

                /* 5 - Vignette (radial, smooth) */
                if (u_vigStr > 0.001)
                {
                    vec2 texSize = max(vec2(1.0), vec2(textureSize(u_sampler, 0)));
                    float aspect = texSize.x / texSize.y;
                    vec2 uv = v_uv - u_vigCenter;
                    float dist = u_vigRadius > 0.0001 ? length(vec2(uv.x * aspect, uv.y)) : (length(uv) * 2.0 / sqrt(2.0));
                    float inner = u_vigRadius > 0.0001 ? u_vigRadius : max(0.0, 1.0 - u_vigSmooth);
                    float outer = u_vigRadius > 0.0001 ? (u_vigRadius + max(0.001, u_vigSmooth)) : 1.0;
                    float alpha = smoothstep(inner, outer, dist) * u_vigStr;
                    rgb = mix(rgb, u_vigColor, clamp(alpha, 0.0, 1.0));
                }

                /* 6 - Film grain */
                if (abs(u_grainStr) > 0.001)
                {
                    vec2 texSize = vec2(textureSize(u_sampler, 0));
                    vec2 grainUV = floor(v_uv * texSize / max(1.0, u_grainSize));
                    float noise = hash(grainUV + vec2(u_grainSeed));
                    rgb += (noise - 0.5) * u_grainStr * 2.0;
                }

                /* Vintage Film Flicker & Scratches */
                if (abs(u_vintage) > 0.001)
                {
                    float flicker = sin(u_time * 73.0) * cos(u_time * 59.0) * 0.07 * u_vintage;
                    rgb += vec3(flicker);

                    float scratchX = hash(vec2(floor(distortedUV.x * 250.0), floor(u_time * 16.0)));
                    if (scratchX > 0.993)
                    {
                        rgb *= mix(1.0, 0.45, clamp(u_vintage, -1.0, 1.0));
                    }
                }

                /* 7 - VHS Scanlines and Static noise */
                if (abs(u_vhs) > 0.001)
                {
                    float scanline = sin(distortedUV.y * 300.0 - u_time * 15.0) * 0.08 * u_vhs;
                    rgb -= vec3(scanline);

                    float vhsNoise = hash(distortedUV + vec2(u_time * 0.01));
                    rgb = mix(rgb, vec3(vhsNoise), 0.03 * u_vhs);
                }

                /* 8 - Cinematic Light Leak Flare */
                if (abs(u_lightLeak) > 0.001)
                {
                    float leakGrad = 1.0 - smoothstep(0.0, 1.2, length(distortedUV - u_lightLeakCenter));
                    float leakPulse = 0.65 + 0.35 * sin(u_time * 1.8 + cos(u_time * 1.2));
                    vec3 leakColor = vec3(0.95, 0.48, 0.12) * leakGrad * leakPulse * u_lightLeak * 2.5;

                    float blueGrad = 1.0 - smoothstep(0.0, 1.5, length(distortedUV - (u_lightLeakCenter + vec2(1.0, 0.3))));
                    vec3 blueColor = vec3(0.12, 0.35, 0.95) * blueGrad * (0.8 + 0.2 * cos(u_time * 0.9)) * u_lightLeak * 1.2;

                    rgb += leakColor + blueColor;
                }

                /* 9 - Projector Dust & Specks */
                if (abs(u_dust) > 0.001)
                {
                    float dustTime = floor(u_time * 12.0);

                    for (int i = 0; i < 3; i++)
                    {
                        vec2 randPos = vec2(
                            hash(vec2(dustTime, float(i) * 15.3)),
                            hash(vec2(dustTime, float(i) * 31.7))
                        );

                        float spawnProb = hash(vec2(dustTime, float(i) * 7.9));
                        if (spawnProb < abs(u_dust))
                        {
                            vec2 diff = distortedUV - randPos;
                            diff.x *= 1.77;

                            float rotAngle = hash(vec2(dustTime, float(i) * 19.3)) * 6.28318;
                            float cosA = cos(rotAngle);
                            float sinA = sin(rotAngle);
                            vec2 rotatedDiff = vec2(
                                diff.x * cosA - diff.y * sinA,
                                diff.x * sinA + diff.y * cosA
                            );

                            float typeDecider = hash(vec2(dustTime, float(i) * 88.1));

                            if (typeDecider < 0.33)
                            {
                                float angle = atan(rotatedDiff.y, rotatedDiff.x);
                                float deform = 1.0 + 0.4 * sin(angle * 4.0) + 0.3 * cos(angle * 7.0 + 0.8);
                                float rLimit = 0.008 * abs(u_dust) * deform;
                                if (length(rotatedDiff) < rLimit)
                                {
                                    rgb = mix(rgb, vec3(1.0), 0.95);
                                }
                            }
                            else if (typeDecider < 0.66)
                            {
                                float hairLength = 0.022 * abs(u_dust);
                                float hairThickness = 0.0010 * abs(u_dust);
                                float bend = sin(rotatedDiff.x * 180.0) * 0.005;
                                if (abs(rotatedDiff.x) < hairLength && abs(rotatedDiff.y - bend) < hairThickness)
                                {
                                    rgb = mix(rgb, vec3(1.0), 0.95);
                                }
                            }
                            else
                            {
                                vec2 stretched = vec2(rotatedDiff.x * 2.8, rotatedDiff.y);
                                float angle = atan(stretched.y, stretched.x);
                                float deform = 1.0 + 0.35 * sin(angle * 3.0);
                                float rLimit = 0.012 * abs(u_dust) * deform;
                                if (length(stretched) < rLimit)
                                {
                                    rgb = mix(rgb, vec3(1.0), 0.95);
                                }
                            }
                        }
                    }
                }

                fragColor = vec4(clamp(rgb, 0.0, 1.0), texture(u_sampler, distortedUV).a);
            }
            """;

    private static final int SHADER_VERSION = 38;
    private static int loadedShaderVersion;
    private static boolean initialized;
    private static boolean failed;
    private static int program;
    private static int vao;
    private static int vbo;
    private static Texture tempTex;
    private static Texture trailTex;
    private static Texture curvesTex;
    private static ByteBuffer curvesBuffer;
    private static int trailFbo;
    private static int trailW;
    private static int trailH;
    private static float prevYaw;
    private static float prevPitch;
    private static boolean prevAnglesValid;
    private static boolean trailValid;

    private static int uSampler;
    private static int uVigStr;
    private static int uVigSmooth;
    private static int uVigColor;
    private static int uVigRadius;
    private static int uVigCenter;
    private static int uBrightness;
    private static int uContrast;
    private static int uSaturation;
    private static int uHue;
    private static int uLift;
    private static int uGamma;
    private static int uGain;
    private static int uTemperature;
    private static int uTint;
    private static int uVibrance;
    private static int uFadedFilm;
    private static int uSharpen;
    private static int uShadowTint;
    private static int uMidtoneTint;
    private static int uHighlightTint;
    private static int uTintBalance;
    private static int uCurvesEnabled;
    private static int uCurvesTex;
    private static int uOverlayColor;
    private static int uMaskShape;
    private static int uMaskCenter;
    private static int uMaskSize;
    private static int uMaskRotation;
    private static int uMaskFeather;
    private static int uMaskRoundness;
    private static int uMaskOpacity;
    private static int uMaskInvert;
    private static int uMaskVertCount;
    private static int uMaskVerts;
    private static int uGrainStr;
    private static int uGrainSize;
    private static int uGrainSeed;
    private static int uDistort;
    private static int uChromatic;
    private static int uChromaticRadius;
    private static int uChromaticFeather;
    private static int uChromaticCenter;
    private static int uVHS;
    private static int uLensDistortion;
    private static int uLensRadiusX;
    private static int uLensRadiusY;
    private static int uLensHardness;
    private static int uLensSharpen;
    private static int uLensCenter;
    private static int uVintage;
    private static int uRadialBlur;
    private static int uRadialBlurRadius;
    private static int uRadialBlurFeather;
    private static int uRadialBlurCenter;
    private static int uRain;
    private static int uDust;
    private static int uLightLeak;
    private static int uLightLeakCenter;
    private static int uHeatStrength;
    private static int uHeatSpeed;
    private static int uHeatScale;
    private static int uTime;
    private static int uPixelation;
    private static int uMotionBlur;
    private static int uMotionTrail;
    private static int uMotionVelocity;
    private static int uTrailTex;
    private static int uHalftoneEnabled;
    private static int uHalftoneMode;
    private static int uHalftoneInk;
    private static int uHalftoneCells;
    private static int uHalftoneHighlightThresh;
    private static int uHalftoneDotSoftness;
    private static int uHalftoneAngle;


    public static void apply(List<ColorEffect> effects, List<GrainEffect> grainEffects)
    {
        apply(effects, grainEffects, List.of());
    }


    public static void apply(List<ColorEffect> effects, List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects)
    {
        if (!hasActivePass(effects, grainEffects, halftoneEffects) || !ensureProgramReady())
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

        if (!hasAnyMask(effects))
        {
            applyPass(mc, fb, fbW, fbH, effects, grainEffects, halftoneEffects, null);

            return;
        }

        List<List<ColorEffect>> batches = splitMaskedBatches(effects);

        if (batches.isEmpty())
        {
            applyPass(mc, fb, fbW, fbH, Collections.emptyList(), grainEffects, halftoneEffects, null);

            return;
        }

        for (int i = 0; i < batches.size(); i++)
        {
            List<ColorEffect> batch = batches.get(i);
            boolean isLast = i == batches.size() - 1;
            ColorEffect maskEffect = batch.size() == 1 && batch.get(0).hasMask ? batch.get(0) : null;

            applyPass(
                mc,
                fb,
                fbW,
                fbH,
                batch,
                isLast ? grainEffects : Collections.emptyList(),
                isLast ? halftoneEffects : Collections.emptyList(),
                maskEffect
            );
        }
    }


    private static boolean hasAnyMask(List<ColorEffect> effects)
    {
        for (ColorEffect e : effects)
        {
            if (e.hasMask)
            {
                return true;
            }
        }

        return false;
    }


    private static List<List<ColorEffect>> splitMaskedBatches(List<ColorEffect> effects)
    {
        List<List<ColorEffect>> batches = new ArrayList<>();
        List<ColorEffect> unmasked = new ArrayList<>();

        for (ColorEffect e : effects)
        {
            if (e.hasMask)
            {
                if (!unmasked.isEmpty())
                {
                    batches.add(unmasked);
                    unmasked = new ArrayList<>();
                }

                batches.add(Collections.singletonList(e));
            }
            else
            {
                unmasked.add(e);
            }
        }

        if (!unmasked.isEmpty())
        {
            batches.add(unmasked);
        }

        return batches;
    }


    private static void applyPass(MinecraftClient mc, Framebuffer fb, int fbW, int fbH,
        List<ColorEffect> effects, List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects, ColorEffect maskEffect)
    {
        copyFramebufferToTemp(fb, fbW, fbH);
        setupTrailBuffer(fbW, fbH);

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

        uploadBasicUniforms(effects, halftoneEffects);
        uploadLumetriUniforms(effects);
        uploadMaskUniforms(maskEffect);
        uploadGrainAndOpticsUniforms(effects, grainEffects);
        uploadAtmosphereAndVintageUniforms(effects);
        float motionTrail = uploadMotionUniforms(mc, effects);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, trailTex.id);
        GL20.glUniform1i(uTrailTex, 1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);

        GL20.glUseProgram(0);
        tempTex.unbind();

        if (Math.abs(motionTrail) > 0.001F && trailFbo != 0)
        {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, trailFbo);
            GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            trailValid = true;
        }
        else if (maskEffect == null)
        {
            trailValid = false;
        }

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        RenderSystem.enableBlend();
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
        fb.beginWrite(false);
    }


    private static void uploadMaskUniforms(ColorEffect maskEffect)
    {
        if (maskEffect == null || !maskEffect.hasMask || maskEffect.maskShape == 0)
        {
            GL20.glUniform4f(uOverlayColor, 0F, 0F, 0F, 0F);
            GL20.glUniform1i(uMaskShape, 0);
            GL20.glUniform1i(uMaskVertCount, 0);

            return;
        }

        if (maskEffect.hasOverlay)
        {
            int argb = maskEffect.overlayColor;
            float a = ((argb >>> 24) & 0xFF) / 255F;
            float r = ((argb >> 16) & 0xFF) / 255F;
            float g = ((argb >> 8) & 0xFF) / 255F;
            float b = (argb & 0xFF) / 255F;

            GL20.glUniform4f(uOverlayColor, r, g, b, a);
        }
        else
        {
            GL20.glUniform4f(uOverlayColor, 0F, 0F, 0F, 0F);
        }

        GL20.glUniform1i(uMaskShape, maskEffect.maskShape);
        GL20.glUniform2f(uMaskCenter, maskEffect.maskCenterX, maskEffect.maskCenterY);
        GL20.glUniform2f(uMaskSize, maskEffect.maskWidth, maskEffect.maskHeight);
        GL20.glUniform1f(uMaskRotation, MathUtils.toRad(maskEffect.maskRotation));
        GL20.glUniform1f(uMaskFeather, maskEffect.maskFeather);
        GL20.glUniform1f(uMaskRoundness, maskEffect.maskRoundness);
        GL20.glUniform1f(uMaskOpacity, maskEffect.maskOpacity);
        GL20.glUniform1i(uMaskInvert, maskEffect.maskInvert ? 1 : 0);
        GL20.glUniform1i(uMaskVertCount, maskEffect.maskVertCount);

        if (maskEffect.maskVertCount > 0 && uMaskVerts >= 0)
        {
            GL20.glUniform2fv(uMaskVerts, Arrays.copyOf(maskEffect.maskVerts, maskEffect.maskVertCount * 2));
        }
    }


    private static boolean hasActivePass(List<ColorEffect> effects, List<GrainEffect> grainEffects, List<HalftoneEffect> halftoneEffects)
    {
        for (ColorEffect e : effects)
        {
            if (e.hasVignette || e.hasGrade || e.hasDistort || e.hasCinematic || (e.hasOverlay && e.hasMask))
            {
                return true;
            }
        }

        for (GrainEffect e : grainEffects)
        {
            if (e.strength > 0F)
            {
                return true;
            }
        }

        return !halftoneEffects.isEmpty();
    }


    private static boolean ensureProgramReady()
    {
        if (!initialized || loadedShaderVersion != SHADER_VERSION)
        {
            if (program != 0)
            {
                GL20.glDeleteProgram(program);
                program = 0;
            }

            failed = false;
            init();
            loadedShaderVersion = SHADER_VERSION;
        }

        return !failed;
    }


    private static void copyFramebufferToTemp(Framebuffer fb, int fbW, int fbH)
    {
        if (tempTex == null)
        {
            tempTex = new Texture();
            tempTex.setFormat(TextureFormat.RGB_U8);
            tempTex.setFilter(GL11.GL_LINEAR);
            /* Prevent fisheye UVs that slightly leave [0,1] from tiling the scene. */
            tempTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
        tempTex.bind();

        if (tempTex.width != fbW || tempTex.height != fbH)
        {
            tempTex.setSize(fbW, fbH);
        }

        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, fbW, fbH);
        tempTex.unbind();
    }


    private static void uploadBasicUniforms(List<ColorEffect> effects, List<HalftoneEffect> halftoneEffects)
    {
        float vigStr = 0F;
        float vigSmooth = 0.5F;
        float vigR = 0F;
        float vigG = 0F;
        float vigB = 0F;
        float vigRadius = 0F;
        float vigCenterX = 0.5F;
        float vigCenterY = 0.5F;
        float brightness = 0F;
        float contrast = 0F;
        float saturation = 0F;
        float hue = 0F;
        float liftR = 0F;
        float liftG = 0F;
        float liftB = 0F;
        float gammaR = 0F;
        float gammaG = 0F;
        float gammaB = 0F;
        float gainR = 0F;
        float gainG = 0F;
        float gainB = 0F;
        float distortX = 0F;
        float distortY = 0F;

        for (ColorEffect e : effects)
        {
            if (e.hasVignette)
            {
                vigStr = Math.max(vigStr, e.vignetteStrength);
                vigSmooth = e.vignetteSmoothness;
                vigR = ((e.vignetteColor >> 16) & 0xFF) / 255.0F;
                vigG = ((e.vignetteColor >> 8) & 0xFF) / 255.0F;
                vigB = (e.vignetteColor & 0xFF) / 255.0F;
                vigRadius = e.vignetteRadius;
                vigCenterX = e.vignetteCenterX;
                vigCenterY = e.vignetteCenterY;
            }

            if (e.hasGrade)
            {
                brightness += e.brightness;
                contrast += e.contrast;
                saturation += e.saturation;
                hue += e.hue;
                liftR += e.liftR;
                liftG += e.liftG;
                liftB += e.liftB;
                gammaR += e.gammaR;
                gammaG += e.gammaG;
                gammaB += e.gammaB;
                gainR += e.gainR;
                gainG += e.gainG;
                gainB += e.gainB;
            }

            if (e.hasDistort)
            {
                distortX += e.distortX;
                distortY += e.distortY;
            }
        }

        GL20.glUniform1f(uVigStr, vigStr);
        GL20.glUniform1f(uVigSmooth, vigSmooth);
        GL20.glUniform3f(uVigColor, vigR, vigG, vigB);
        GL20.glUniform1f(uVigRadius, vigRadius);
        GL20.glUniform2f(uVigCenter, vigCenterX, 1F - vigCenterY);
        GL20.glUniform1f(uBrightness, brightness);
        GL20.glUniform1f(uContrast, contrast);
        GL20.glUniform1f(uSaturation, saturation);
        GL20.glUniform1f(uHue, hue);
        GL20.glUniform3f(uLift, liftR, liftG, liftB);
        GL20.glUniform3f(uGamma, gammaR, gammaG, gammaB);
        GL20.glUniform3f(uGain, gainR, gainG, gainB);
        GL20.glUniform2f(uDistort, distortX, distortY);

        boolean needHalftone = false;
        int halftoneMode = HalftoneEffect.MODE_BW;
        int halftoneInk = 0xFF000000;
        float halftoneCells = 130F;
        float halftoneHighlightThresh = 0.85F;
        float halftoneDotSoftness = 0.05F;
        float halftoneAngle = 45F;

        for (HalftoneEffect h : halftoneEffects)
        {
            needHalftone = true;
            halftoneMode = h.mode;
            halftoneInk = h.inkColor;
            halftoneCells = h.cells;
            halftoneHighlightThresh = h.highlightThreshold;
            halftoneDotSoftness = h.dotSoftness;
            halftoneAngle = h.angle;
        }

        GL20.glUniform1i(uHalftoneEnabled, needHalftone ? 1 : 0);

        if (needHalftone)
        {
            GL20.glUniform1i(uHalftoneMode, halftoneMode);
            GL20.glUniform3f(
                uHalftoneInk,
                ((halftoneInk >> 16) & 0xFF) / 255.0F,
                ((halftoneInk >> 8) & 0xFF) / 255.0F,
                (halftoneInk & 0xFF) / 255.0F
            );
            GL20.glUniform1f(uHalftoneCells, halftoneCells);
            GL20.glUniform1f(uHalftoneHighlightThresh, halftoneHighlightThresh);
            GL20.glUniform1f(uHalftoneDotSoftness, halftoneDotSoftness);
            GL20.glUniform1f(uHalftoneAngle, halftoneAngle);
        }
    }


    private static void uploadLumetriUniforms(List<ColorEffect> effects)
    {
        float temperature = 0F;
        float tint = 0F;
        float vibrance = 0F;
        float fadedFilm = 0F;
        float sharpen = 0F;
        float shadowTintR = 0F;
        float shadowTintG = 0F;
        float shadowTintB = 0F;
        float midtoneTintR = 0F;
        float midtoneTintG = 0F;
        float midtoneTintB = 0F;
        float highlightTintR = 0F;
        float highlightTintG = 0F;
        float highlightTintB = 0F;
        float tintBalance = 0F;
        float[] curvesLut = null;

        for (ColorEffect e : effects)
        {
            if (!e.hasGrade)
            {
                continue;
            }

            temperature += e.temperature;
            tint += e.tint;
            vibrance += e.vibrance;
            fadedFilm += e.fadedFilm;
            sharpen += e.sharpen;
            shadowTintR += e.shadowTintR;
            shadowTintG += e.shadowTintG;
            shadowTintB += e.shadowTintB;
            midtoneTintR += e.midtoneTintR;
            midtoneTintG += e.midtoneTintG;
            midtoneTintB += e.midtoneTintB;
            highlightTintR += e.highlightTintR;
            highlightTintG += e.highlightTintG;
            highlightTintB += e.highlightTintB;
            tintBalance += e.tintBalance;

            if (e.hasCurves)
            {
                if (curvesLut == null)
                {
                    curvesLut = Arrays.copyOf(e.curvesLut, e.curvesLut.length);
                }
                else
                {
                    composeCurvesLut(curvesLut, e.curvesLut);
                }
            }
        }

        GL20.glUniform1f(uTemperature, temperature);
        GL20.glUniform1f(uTint, tint);
        GL20.glUniform1f(uVibrance, vibrance);
        GL20.glUniform1f(uFadedFilm, fadedFilm);
        GL20.glUniform1f(uSharpen, sharpen);
        GL20.glUniform3f(uShadowTint, shadowTintR, shadowTintG, shadowTintB);
        GL20.glUniform3f(uMidtoneTint, midtoneTintR, midtoneTintG, midtoneTintB);
        GL20.glUniform3f(uHighlightTint, highlightTintR, highlightTintG, highlightTintB);
        GL20.glUniform1f(uTintBalance, tintBalance);

        if (curvesLut != null)
        {
            uploadCurvesTexture(curvesLut);
            GL20.glUniform1i(uCurvesEnabled, 1);
            GL20.glUniform1i(uCurvesTex, 2);
        }
        else
        {
            GL20.glUniform1i(uCurvesEnabled, 0);
        }
    }


    private static void composeCurvesLut(float[] dst, float[] next)
    {
        for (int i = 0; i < 256; i++)
        {
            int base = i * 4;

            for (int c = 0; c < 4; c++)
            {
                float pos = MathUtils.clamp(dst[base + c], 0F, 1F) * 255F;
                int lo = MathUtils.clamp((int) Math.floor(pos), 0, 255);
                int hi = Math.min(255, lo + 1);
                float frac = pos - lo;

                dst[base + c] = next[lo * 4 + c] + (next[hi * 4 + c] - next[lo * 4 + c]) * frac;
            }
        }
    }


    private static void uploadCurvesTexture(float[] lut)
    {
        if (curvesBuffer == null)
        {
            curvesBuffer = MemoryUtil.memAlloc(256 * 4);
        }

        curvesBuffer.clear();

        for (int i = 0; i < 256 * 4; i++)
        {
            curvesBuffer.put((byte) MathUtils.clamp(Math.round(lut[i] * 255F), 0, 255));
        }

        curvesBuffer.flip();

        GL13.glActiveTexture(GL13.GL_TEXTURE2);

        if (curvesTex == null)
        {
            curvesTex = new Texture();
            curvesTex.setFormat(TextureFormat.RGBA_U8);
            curvesTex.setFilter(GL11.GL_LINEAR);
            curvesTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        curvesTex.bind();
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        curvesTex.uploadTexture(GL11.GL_TEXTURE_2D, 0, 256, 1, curvesBuffer);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }


    private static void uploadGrainAndOpticsUniforms(List<ColorEffect> effects, List<GrainEffect> grainEffects)
    {
        float grainStr = 0F;
        float grainSize = 1F;

        for (GrainEffect e : grainEffects)
        {
            grainStr += e.strength;
            grainSize = e.size;
        }

        float grainSeed = (System.nanoTime() & 0xFFFFL) / 65536.0F;

        float chromatic = 0F;
        float chromaticRadius = 0F;
        float chromaticFeather = 0.25F;
        float chromaticCenterX = 0.5F;
        float chromaticCenterY = 0.5F;
        float lensDistortion = 0F;
        float lensRadiusX = 1F;
        float lensRadiusY = 1F;
        float lensHardness = 1F;
        float lensSharpen = 0F;
        float lensCenterX = 0.5F;
        float lensCenterY = 0.5F;
        float radialBlur = 0F;
        float radialBlurRadius = 0F;
        float radialBlurFeather = 0.25F;
        float radialBlurCenterX = 0.5F;
        float radialBlurCenterY = 0.5F;
        float pixelation = 0F;

        for (ColorEffect e : effects)
        {
            if (!e.hasCinematic)
            {
                continue;
            }

            if (Math.abs(e.chromaticAberration) > Math.abs(chromatic))
            {
                chromatic = e.chromaticAberration;
                chromaticRadius = e.chromaticAberrationRadius;
                chromaticFeather = e.chromaticAberrationFeather;
                chromaticCenterX = e.chromaticAberrationCenterX;
                chromaticCenterY = e.chromaticAberrationCenterY;
            }

            lensDistortion += e.lensDistortion;

            if (Math.abs(e.lensDistortion) > 1.0e-6F)
            {
                lensRadiusX = e.lensRadiusX;
                lensRadiusY = e.lensRadiusY;
                lensHardness = e.lensHardness;
                lensCenterX = e.lensCenterX;
                lensCenterY = e.lensCenterY;

                if (Math.abs(e.lensSharpen) > Math.abs(lensSharpen))
                {
                    lensSharpen = e.lensSharpen;
                }
            }

            if (Math.abs(e.radialBlur) > Math.abs(radialBlur))
            {
                radialBlur = e.radialBlur;
                radialBlurRadius = e.radialBlurRadius;
                radialBlurFeather = e.radialBlurFeather;
                radialBlurCenterX = e.radialBlurCenterX;
                radialBlurCenterY = e.radialBlurCenterY;
            }

            if (Math.abs(e.pixelation) > Math.abs(pixelation))
            {
                pixelation = e.pixelation;
            }
        }

        GL20.glUniform1f(uGrainStr, grainStr);
        GL20.glUniform1f(uGrainSize, grainSize);
        GL20.glUniform1f(uGrainSeed, grainSeed);
        GL20.glUniform1f(uChromatic, chromatic);
        GL20.glUniform1f(uChromaticRadius, Math.max(0F, chromaticRadius));
        GL20.glUniform1f(uChromaticFeather, Math.max(0F, chromaticFeather));
        GL20.glUniform2f(uChromaticCenter, chromaticCenterX, 1F - chromaticCenterY);
        GL20.glUniform1f(uLensDistortion, lensDistortion);
        GL20.glUniform1f(uLensRadiusX, Math.max(0F, lensRadiusX));
        GL20.glUniform1f(uLensRadiusY, Math.max(0F, lensRadiusY));
        GL20.glUniform1f(uLensHardness, Math.max(0F, Math.min(1F, lensHardness)));
        GL20.glUniform1f(uLensSharpen, lensSharpen);
        GL20.glUniform2f(uLensCenter, lensCenterX, 1F - lensCenterY);
        GL20.glUniform1f(uRadialBlur, radialBlur);
        GL20.glUniform1f(uRadialBlurRadius, Math.max(0F, radialBlurRadius));
        GL20.glUniform1f(uRadialBlurFeather, Math.max(0F, radialBlurFeather));
        GL20.glUniform2f(uRadialBlurCenter, radialBlurCenterX, 1F - radialBlurCenterY);
        GL20.glUniform1f(uPixelation, Math.max(0F, pixelation * 16F));
    }


    private static void uploadAtmosphereAndVintageUniforms(List<ColorEffect> effects)
    {
        float vhs = 0F;
        float vintage = 0F;
        float rain = 0F;
        float dust = 0F;
        float lightLeak = 0F;
        float lightLeakCenterX = 0.0F;
        float lightLeakCenterY = 0.4F;
        float heatStrength = 0F;
        float heatSpeed = 0F;
        float heatScale = 0F;
        float time = 0F;

        for (ColorEffect e : effects)
        {
            if (!e.hasCinematic)
            {
                continue;
            }

            if (Math.abs(e.vhs) > Math.abs(vhs))
            {
                vhs = e.vhs;
            }

            if (Math.abs(e.vintage) > Math.abs(vintage))
            {
                vintage = e.vintage;
            }

            if (Math.abs(e.rain) > Math.abs(rain))
            {
                rain = e.rain;
            }

            if (Math.abs(e.dust) > Math.abs(dust))
            {
                dust = e.dust;
            }

            if (Math.abs(e.lightLeak) > Math.abs(lightLeak))
            {
                lightLeak = e.lightLeak;
                lightLeakCenterX = e.lightLeakCenterX;
                lightLeakCenterY = e.lightLeakCenterY;
            }

            if (Math.abs(e.heatStrength) > Math.abs(heatStrength))
            {
                heatStrength = e.heatStrength;
            }

            if (Math.abs(e.heatSpeed) > Math.abs(heatSpeed))
            {
                heatSpeed = e.heatSpeed;
            }

            if (Math.abs(e.heatScale) > Math.abs(heatScale))
            {
                heatScale = e.heatScale;
            }

            time = e.time;
        }

        GL20.glUniform1f(uVHS, vhs);
        GL20.glUniform1f(uVintage, vintage);
        GL20.glUniform1f(uRain, rain);
        GL20.glUniform1f(uDust, dust);
        GL20.glUniform1f(uLightLeak, lightLeak);
        GL20.glUniform2f(uLightLeakCenter, lightLeakCenterX, 1F - lightLeakCenterY);
        GL20.glUniform1f(uHeatStrength, heatStrength * 0.006F);
        GL20.glUniform1f(uHeatSpeed, 0.5F + heatSpeed * 2.0F);
        GL20.glUniform1f(uHeatScale, 2.0F + heatScale * 35.0F);
        GL20.glUniform1f(uTime, time);
    }


    private static float uploadMotionUniforms(MinecraftClient mc, List<ColorEffect> effects)
    {
        float motionBlur = 0F;
        float motionTrail = 0F;

        for (ColorEffect e : effects)
        {
            if (!e.hasCinematic)
            {
                continue;
            }

            if (Math.abs(e.motionBlur) > Math.abs(motionBlur))
            {
                motionBlur = e.motionBlur;
            }

            if (Math.abs(e.motionTrail) > Math.abs(motionTrail))
            {
                motionTrail = e.motionTrail;
            }
        }

        float curYaw = mc.gameRenderer.getCamera().getYaw();
        float curPitch = mc.gameRenderer.getCamera().getPitch();
        float velX = 0F;
        float velY = 0F;

        if (prevAnglesValid)
        {
            float dYaw = curYaw - prevYaw;
            float dPitch = curPitch - prevPitch;

            while (dYaw > 180F)
            {
                dYaw -= 360F;
            }

            while (dYaw < -180F)
            {
                dYaw += 360F;
            }

            velX = -dYaw * 0.02F;
            velY = dPitch * 0.02F;
        }

        prevYaw = curYaw;
        prevPitch = curPitch;
        prevAnglesValid = true;

        GL20.glUniform1f(uMotionBlur, motionBlur);
        GL20.glUniform1f(uMotionTrail, trailValid ? motionTrail : 0F);
        GL20.glUniform2f(uMotionVelocity, velX, velY);

        return motionTrail;
    }


    /**
     * Re-syncs Minecraft's RenderSystem state trackers after raw OpenGL post-processing draws.
     */
    public static void resyncMinecraftState(Batcher2D batcher)
    {
        if (batcher == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        mc.getFramebuffer().beginWrite(false);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShaderTexture(0, 0);

        AbstractTexture atlas = mc.getTextureManager().getTexture(Identifier.of("minecraft", "textures/atlas/blocks.png"));
        int textureId = atlas == null ? 0 : atlas.getGlId();

        if (textureId != 0)
        {
            /* Fully transparent 1x1 forces drawWithGlobalProgram so RenderSystem re-binds program, VAO, and sampler0. */
            batcher.texturedBox(textureId, 0x00000000, 0, 0, 1, 1, 0, 0, 1, 1, 1, 1);
            batcher.flush();
        }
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
            System.err.println("[ColorGradeRenderer] Link failed:\n" + GL20.glGetProgramInfoLog(program));
            GL20.glDeleteProgram(program);
            program = 0;
            failed = true;

            return;
        }

        bindUniformLocations();
        initFullscreenQuad();
    }


    private static int compileShader(int type, String source, String label)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            System.err.println("[ColorGradeRenderer] " + label + " shader failed:\n" + GL20.glGetShaderInfoLog(shader));
            GL20.glDeleteShader(shader);

            return 0;
        }

        return shader;
    }


    private static void bindUniformLocations()
    {
        uSampler = GL20.glGetUniformLocation(program, "u_sampler");
        uVigStr = GL20.glGetUniformLocation(program, "u_vigStr");
        uVigSmooth = GL20.glGetUniformLocation(program, "u_vigSmooth");
        uVigColor = GL20.glGetUniformLocation(program, "u_vigColor");
        uVigRadius = GL20.glGetUniformLocation(program, "u_vigRadius");
        uVigCenter = GL20.glGetUniformLocation(program, "u_vigCenter");
        uBrightness = GL20.glGetUniformLocation(program, "u_brightness");
        uContrast = GL20.glGetUniformLocation(program, "u_contrast");
        uSaturation = GL20.glGetUniformLocation(program, "u_saturation");
        uHue = GL20.glGetUniformLocation(program, "u_hue");
        uLift = GL20.glGetUniformLocation(program, "u_lift");
        uGamma = GL20.glGetUniformLocation(program, "u_gamma");
        uGain = GL20.glGetUniformLocation(program, "u_gain");
        uTemperature = GL20.glGetUniformLocation(program, "u_temperature");
        uTint = GL20.glGetUniformLocation(program, "u_tint");
        uVibrance = GL20.glGetUniformLocation(program, "u_vibrance");
        uFadedFilm = GL20.glGetUniformLocation(program, "u_fadedFilm");
        uSharpen = GL20.glGetUniformLocation(program, "u_sharpen");
        uShadowTint = GL20.glGetUniformLocation(program, "u_shadowTint");
        uMidtoneTint = GL20.glGetUniformLocation(program, "u_midtoneTint");
        uHighlightTint = GL20.glGetUniformLocation(program, "u_highlightTint");
        uTintBalance = GL20.glGetUniformLocation(program, "u_tintBalance");
        uCurvesEnabled = GL20.glGetUniformLocation(program, "u_curvesEnabled");
        uCurvesTex = GL20.glGetUniformLocation(program, "u_curvesTex");
        uOverlayColor = GL20.glGetUniformLocation(program, "u_overlayColor");
        uMaskShape = GL20.glGetUniformLocation(program, "u_maskShape");
        uMaskCenter = GL20.glGetUniformLocation(program, "u_maskCenter");
        uMaskSize = GL20.glGetUniformLocation(program, "u_maskSize");
        uMaskRotation = GL20.glGetUniformLocation(program, "u_maskRotation");
        uMaskFeather = GL20.glGetUniformLocation(program, "u_maskFeather");
        uMaskRoundness = GL20.glGetUniformLocation(program, "u_maskRoundness");
        uMaskOpacity = GL20.glGetUniformLocation(program, "u_maskOpacity");
        uMaskInvert = GL20.glGetUniformLocation(program, "u_maskInvert");
        uMaskVertCount = GL20.glGetUniformLocation(program, "u_maskVertCount");
        uMaskVerts = GL20.glGetUniformLocation(program, "u_maskVerts");
        uGrainStr = GL20.glGetUniformLocation(program, "u_grainStr");
        uGrainSize = GL20.glGetUniformLocation(program, "u_grainSize");
        uGrainSeed = GL20.glGetUniformLocation(program, "u_grainSeed");
        uDistort = GL20.glGetUniformLocation(program, "u_distort");
        uChromatic = GL20.glGetUniformLocation(program, "u_chromatic");
        uChromaticRadius = GL20.glGetUniformLocation(program, "u_chromaticRadius");
        uChromaticFeather = GL20.glGetUniformLocation(program, "u_chromaticFeather");
        uChromaticCenter = GL20.glGetUniformLocation(program, "u_chromaticCenter");
        uVHS = GL20.glGetUniformLocation(program, "u_vhs");
        uLensDistortion = GL20.glGetUniformLocation(program, "u_lensDistortion");
        uLensRadiusX = GL20.glGetUniformLocation(program, "u_lensRadiusX");
        uLensRadiusY = GL20.glGetUniformLocation(program, "u_lensRadiusY");
        uLensHardness = GL20.glGetUniformLocation(program, "u_lensHardness");
        uLensSharpen = GL20.glGetUniformLocation(program, "u_lensSharpen");
        uLensCenter = GL20.glGetUniformLocation(program, "u_lensCenter");
        uVintage = GL20.glGetUniformLocation(program, "u_vintage");
        uRadialBlur = GL20.glGetUniformLocation(program, "u_radialBlur");
        uRadialBlurRadius = GL20.glGetUniformLocation(program, "u_radialBlurRadius");
        uRadialBlurFeather = GL20.glGetUniformLocation(program, "u_radialBlurFeather");
        uRadialBlurCenter = GL20.glGetUniformLocation(program, "u_radialBlurCenter");
        uRain = GL20.glGetUniformLocation(program, "u_rain");
        uDust = GL20.glGetUniformLocation(program, "u_dust");
        uLightLeak = GL20.glGetUniformLocation(program, "u_lightLeak");
        uLightLeakCenter = GL20.glGetUniformLocation(program, "u_lightLeakCenter");
        uHeatStrength = GL20.glGetUniformLocation(program, "u_heatStrength");
        uHeatSpeed = GL20.glGetUniformLocation(program, "u_heatSpeed");
        uHeatScale = GL20.glGetUniformLocation(program, "u_heatScale");
        uTime = GL20.glGetUniformLocation(program, "u_time");
        uPixelation = GL20.glGetUniformLocation(program, "u_pixelation");
        uMotionBlur = GL20.glGetUniformLocation(program, "u_motionBlur");
        uMotionTrail = GL20.glGetUniformLocation(program, "u_motionTrail");
        uMotionVelocity = GL20.glGetUniformLocation(program, "u_motionVelocity");
        uTrailTex = GL20.glGetUniformLocation(program, "u_trailTex");
        uHalftoneEnabled = GL20.glGetUniformLocation(program, "u_halftoneEnabled");
        uHalftoneMode = GL20.glGetUniformLocation(program, "u_halftoneMode");
        uHalftoneInk = GL20.glGetUniformLocation(program, "u_halftoneInk");
        uHalftoneCells = GL20.glGetUniformLocation(program, "u_halftoneCells");
        uHalftoneHighlightThresh = GL20.glGetUniformLocation(program, "u_halftoneHighlightThresh");
        uHalftoneDotSoftness = GL20.glGetUniformLocation(program, "u_halftoneDotSoftness");
        uHalftoneAngle = GL20.glGetUniformLocation(program, "u_halftoneAngle");
    }


    private static void initFullscreenQuad()
    {
        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);

        FloatBuffer buf = MemoryUtil.memAllocFloat(24);

        buf.put(new float[]
        {
            -1F, -1F, 0F, 0F,
            1F, -1F, 1F, 0F,
            1F, 1F, 1F, 1F,
            -1F, -1F, 0F, 0F,
            1F, 1F, 1F, 1F,
            -1F, 1F, 0F, 1F
        }).flip();

        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(buf);

        int stride = 4 * Float.BYTES;

        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 2L * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    }


    private static void setupTrailBuffer(int w, int h)
    {
        if (trailTex == null)
        {
            trailTex = new Texture();
            trailTex.setFormat(TextureFormat.RGB_U8);
            trailTex.setFilter(GL11.GL_LINEAR);
            trailTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        if (trailFbo == 0 || trailW != w || trailH != h)
        {
            trailW = w;
            trailValid = false;
            trailH = h;
            trailTex.bind();
            trailTex.setSize(w, h);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, w, h, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            trailTex.unbind();

            if (trailFbo == 0)
            {
                trailFbo = GL30.glGenFramebuffers();
            }

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, trailFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, trailTex.id, 0);
            GL11.glClearColor(0F, 0F, 0F, 1F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }


    public static void clearTrail()
    {
        prevAnglesValid = false;
        trailValid = false;

        if (trailFbo != 0)
        {
            GL30.glDeleteFramebuffers(trailFbo);
            trailFbo = 0;
        }

        if (trailTex != null)
        {
            trailTex.delete();
            trailTex = null;
        }

        trailW = 0;
        trailH = 0;
    }
}
