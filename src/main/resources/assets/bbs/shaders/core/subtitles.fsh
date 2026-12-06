#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform vec2 Blur;
uniform vec2 TextureSize;
uniform vec4 StyleParams;
uniform vec4 StyleColor;
uniform vec2 ScreenSize;
uniform vec2 ProjParams;
uniform vec4 Occlusion;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

float hash12(vec2 p)
{
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

vec4 sample_clamped(sampler2D tex, vec2 uv)
{
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0)
    {
        return vec4(0.0);
    }

    return texture(tex, uv);
}

vec4 texture_blur(sampler2D tex, vec2 uv, float blur)
{
    float tau = 6.28318530718;

    float directions = 24.0;
    float quality = 3.0;

    vec2 radius = blur / max(TextureSize, vec2(1.0));
    vec4 color = sample_clamped(tex, uv);

    for (float d = 0.0; d < tau; d += tau / directions)
    {
        for (float i = 1.0 / quality; i <= 1.0; i += 1.0 / quality)
        {
            color += sample_clamped(tex, uv + vec2(cos(d), sin(d)) * radius * i);
        }
    }

    color /= quality * directions - 15.0;

    return color;
}

vec4 focus_blur(sampler2D tex, vec2 uv, float radiusPx)
{
    float tau = 6.28318530718;
    float directions = 16.0;
    float rings = 3.0;
    vec2 radius = radiusPx / max(TextureSize, vec2(1.0));

    vec4 center = sample_clamped(tex, uv);
    vec3 rgbSum = center.rgb * center.a;
    float aSum = center.a;
    float weightSum = 1.0;

    for (float d = 0.0; d < tau; d += tau / directions)
    {
        vec2 dir = vec2(cos(d), sin(d));

        for (float r = 1.0; r <= rings; r += 1.0)
        {
            float frac = r / rings;
            float w = 1.0 - frac * 0.5;
            vec4 s = sample_clamped(tex, uv + dir * radius * frac);

            rgbSum += s.rgb * s.a * w;
            aSum += s.a * w;
            weightSum += w;
        }
    }

    vec3 outRgb = aSum > 0.0001 ? rgbSum / aSum : vec3(0.0);
    float outAlpha = clamp(aSum / weightSum, 0.0, 1.0);

    return vec4(outRgb, outAlpha);
}

void texture_opaque_blur(inout vec4 out_color, sampler2D tex, vec2 uv, float blur)
{
    if (out_color.a < 1.0)
    {
        vec2 radius = blur / max(TextureSize, vec2(1.0));

        for (float x = -blur; x <= blur; x++)
        {
            for (float y = -blur; y <= blur; y++)
            {
                if (sample_clamped(tex, uv + radius * vec2(x, y)).a >= 1.0)
                {
                    out_color.rgb = vec3(0.0, 0.0, 0.0);
                    out_color.a = 1.0;

                    return;
                }
            }
        }
    }
}

vec4 apply_glitch(sampler2D tex, vec2 uv, float intensity, float speed, float time)
{
    float stepTime = floor(time * 12.0 * max(speed, 0.1));
    float band = floor(uv.y * 18.0);
    float bandRand = hash12(vec2(band, stepTime));
    float burst = step(0.62, hash12(vec2(stepTime, 13.7)));
    float shift = (bandRand - 0.5) * 0.06 * intensity * (0.35 + 0.65 * burst);
    vec2 warpedUv = vec2(uv.x + shift, uv.y);

    float chroma = (0.006 + 0.012 * burst) * intensity;
    vec4 rSample = sample_clamped(tex, warpedUv + vec2(chroma, 0.0));
    vec4 gSample = sample_clamped(tex, warpedUv);
    vec4 bSample = sample_clamped(tex, warpedUv - vec2(chroma, 0.0));

    float alpha = max(gSample.a, max(rSample.a, bSample.a));
    vec3 rgb = vec3(rSample.r * rSample.a, gSample.g * gSample.a, bSample.b * bSample.a);

    if (alpha > 0.0001)
    {
        rgb /= alpha;
    }

    float scanline = 0.88 + 0.12 * sin(uv.y * TextureSize.y * 1.5 + time * 30.0 * speed);

    return vec4(rgb * scanline, alpha);
}

vec4 apply_neon(sampler2D tex, vec2 uv, vec4 baseColor, float intensity, vec3 glowColor)
{
    float tau = 6.28318530718;
    float directions = 16.0;
    float rings = 3.0;
    float glowRadius = (4.0 + 6.0 * intensity);
    vec2 radius = glowRadius / max(TextureSize, vec2(1.0));

    float glowAlpha = 0.0;
    float weightSum = 0.0;

    for (float d = 0.0; d < tau; d += tau / directions)
    {
        vec2 dir = vec2(cos(d), sin(d));

        for (float r = 1.0; r <= rings; r += 1.0)
        {
            float frac = r / rings;
            float w = (1.15 - frac * 0.75);

            glowAlpha += sample_clamped(tex, uv + dir * radius * frac).a * w;
            weightSum += w;
        }
    }

    glowAlpha = clamp((glowAlpha / max(weightSum, 1.0)) * (1.2 + 0.8 * intensity), 0.0, 1.0);

    vec3 coreRgb = mix(baseColor.rgb, vec3(1.0), clamp(0.35 * intensity, 0.0, 0.75));
    vec3 haloRgb = glowColor * (1.0 + 0.5 * intensity);

    float outAlpha = max(baseColor.a, glowAlpha * 0.85);
    vec3 outRgb = mix(haloRgb, coreRgb, baseColor.a);

    return vec4(outRgb, outAlpha);
}

vec4 apply_distortion(sampler2D tex, vec2 uv, float intensity, float speed, float time)
{
    float t = time * max(speed, 0.05) * 4.5;
    vec2 pxScale = max(TextureSize, vec2(1.0));
    float ampX = (5.0 * intensity) / pxScale.x;
    float ampY = (3.5 * intensity) / pxScale.y;

    vec2 offset = vec2(
        sin(uv.y * 26.0 + t) * ampX,
        cos(uv.x * 20.0 - t * 0.8) * ampY
    );
    vec2 warpedUv = uv + offset;

    float chroma = (1.5 * intensity) / pxScale.x;
    vec4 rSample = sample_clamped(tex, warpedUv + vec2(chroma, 0.0));
    vec4 gSample = sample_clamped(tex, warpedUv);
    vec4 bSample = sample_clamped(tex, warpedUv - vec2(chroma, 0.0));

    float alpha = max(gSample.a, max(rSample.a, bSample.a) * 0.85);
    vec3 rgb = vec3(rSample.r, gSample.g, bSample.b);

    return vec4(rgb, alpha);
}

float linearize_depth(float depthSample)
{
    float zNdc = depthSample * 2.0 - 1.0;
    float denom = zNdc + ProjParams.x;

    if (abs(denom) < 0.00001)
    {
        return 10000.0;
    }

    return ProjParams.y / denom;
}

void main()
{
    int styleMode = int(StyleParams.x + 0.5);
    float styleIntensity = StyleParams.y;
    float styleSpeed = StyleParams.z;
    float time = StyleParams.w;
    float focusBlurRadius = StyleColor.a;

    vec4 color;

    if (focusBlurRadius > 0.01)
    {
        color = focus_blur(Sampler0, texCoord0, focusBlurRadius);
    }
    else if (styleMode == 1)
    {
        color = apply_glitch(Sampler0, texCoord0, styleIntensity, styleSpeed, time);
    }
    else if (styleMode == 3)
    {
        color = apply_distortion(Sampler0, texCoord0, styleIntensity, styleSpeed, time);
    }
    else
    {
        color = sample_clamped(Sampler0, texCoord0);
    }

    if (styleMode == 2)
    {
        color = apply_neon(Sampler0, texCoord0, color, styleIntensity, StyleColor.rgb);
    }

    float blur = Blur.x;
    float opaque = Blur.y;

    if (blur > 0.0)
    {
        if (opaque > 0.0)
        {
            texture_opaque_blur(color, Sampler0, texCoord0, blur);
        }
        else
        {
            vec4 blurred_color = texture_blur(Sampler0, texCoord0, blur);

            if (color.a < 1.0)
            {
                blurred_color.rgb = vec3(0.0, 0.0, 0.0);
                blurred_color.a *= 0.5;
                color = mix(blurred_color, color, color.a);
            }
        }
    }

    vec4 outColor = color * vertexColor;

    if (Occlusion.x > 0.5)
    {
        vec2 screenUv = clamp(gl_FragCoord.xy / max(ScreenSize, vec2(1.0)), vec2(0.0), vec2(1.0));
        float rawDepth = texture(Sampler1, screenUv).r;

        if (rawDepth < 0.99999)
        {
            float sceneDepth = linearize_depth(rawDepth);
            float targetDepth = Occlusion.y;
            float softness = max(Occlusion.z, 0.001);
            float visibility = smoothstep(targetDepth - softness, targetDepth + softness, sceneDepth);

            outColor.a *= visibility;
        }
    }

    fragColor = outColor;
}
