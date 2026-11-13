#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform float Silhouette;
uniform vec3 SilColor;
uniform vec3 BgColor;

uniform float SilStrokes;
uniform float SilStrokeAngle;
uniform float SilStrokeLength;
uniform float SilStrokeScale;
uniform float SilStrokeRough;

uniform float InkBurst;
uniform vec3 InkColor;
uniform float InkRadius;
uniform float InkInner;
uniform float InkSpikes;
uniform float InkRough;
uniform float InkSeed;

uniform float Shockwave;
uniform float ShockwaveProgress;
uniform float ShockwaveRadius;
uniform float ShockwaveWidth;
uniform vec3 ShockwaveColor;

uniform float FlashStar;
uniform float FlashStarSize;
uniform float FlashStarWidth;
uniform float FlashStarGlow;
uniform float FlashStarRotation;
uniform vec3 FlashStarColor;

uniform float Invert;
uniform float Flash;
uniform float Grayscale;
uniform float Threshold;
uniform float ThresholdLevel;
uniform float ThresholdSoft;
uniform float Chroma;
uniform vec3 FlashColor;
uniform vec3 DarkColor;
uniform vec3 LightColor;
uniform vec2 Focus;

uniform float ZoomBlur;
uniform float BlurMode;
uniform float ZoomLines;
uniform float LinesCount;
uniform float LinesThickness;
uniform float LinesInner;
uniform float LinesMode;
uniform float LinesSeed;
uniform vec3 LinesColor;

uniform float Shapes;
uniform float ShapesCount;
uniform float ShapesSize;
uniform float ShapesSpread;
uniform float CenterStar;
uniform float CenterCircle;
uniform vec3 ShapesColor;

uniform float Aspect;

in vec2 texCoord;

out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);
const float TAU = 6.2831853;
const int BLUR_SAMPLES = 5;
const int SHAPES_MAX = 24;
uniform int uBlurSamples;
uniform int uShapesMax;

float hash(float n)
{
    return fract(sin(n * 12.9898) * 43758.5453);
}

float hash2(vec2 p)
{
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

float vnoise(vec2 p)
{
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float a = hash2(i);
    float b = hash2(i + vec2(1.0, 0.0));
    float c = hash2(i + vec2(0.0, 1.0));
    float d = hash2(i + vec2(1.0, 1.0));

    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p)
{
    float v = 0.0;
    float a = 0.5;

    for (int i = 0; i < 4; i++)
    {
        v += a * vnoise(p);
        p = p * 2.03 + 1.7;
        a *= 0.5;
    }

    return v;
}

float inkBurstAt(vec2 uv)
{
    if (InkBurst <= 0.001)
    {
        return 0.0;
    }

    vec2 d = (uv - Focus) * vec2(Aspect, 1.0);
    float r = length(d);
    if (r > InkRadius * 1.35 + 0.05)
    {
        return 0.0;
    }
    float ang = atan(d.y, d.x) / TAU + 0.5;

    float reach = mix(InkInner + 0.02, InkRadius, fbm(vec2(ang * InkSpikes, InkSeed * 3.7)));
    reach += InkRough * 0.25 * InkRadius * (fbm(vec2(ang * InkSpikes * 3.0 + 7.0, InkSeed)) - 0.5);

    float aa = fwidth(r) + 1e-4;
    float inside = 1.0 - smoothstep(reach, reach + aa, r);
    float core = 1.0 - smoothstep(InkInner, InkInner + aa, r);

    float dashN = fbm(vec2(ang * InkSpikes * 1.5 + 31.0, r * 6.0 + InkSeed));
    float dw = fwidth(dashN) + 1e-4;
    float dash = smoothstep(0.42 - dw, 0.42 + dw, dashN + (0.5 - InkRough * 0.5));
    float body = inside * mix(1.0, dash, smoothstep(InkInner, reach, r));

    return clamp(max(core, body), 0.0, 1.0);
}

float silCoverage(vec2 uv)
{
    float cov = texture(Sampler1, uv).a;

    if (SilStrokes <= 0.001)
    {
        return cov;
    }

    float a = radians(SilStrokeAngle);
    vec2 dir = vec2(cos(a), sin(a));
    float streak = 0.0;

    for (int i = 1; i <= 6; i++)
    {
        float t = float(i) / 6.0 * SilStrokeLength;
        streak = max(streak, texture(Sampler1, uv - dir * t).a);
    }

    float outside = max(streak - cov, 0.0);
    if (outside <= 0.001)
    {
        return cov;
    }

    vec2 lr = vec2(dot(uv, dir), dot(uv, vec2(-dir.y, dir.x)));
    float n = fbm(vec2(lr.x * 6.0, lr.y * SilStrokeScale));
    float strokeMask = smoothstep(0.55 - 0.5 * SilStrokeRough, 0.55 + 0.5 * SilStrokeRough, n);
    float strokes = outside * strokeMask;

    return max(cov, strokes * SilStrokes);
}

float needle(vec2 q, float len, float w)
{
    q = abs(q);

    if (q.x > len)
    {
        return 0.0;
    }

    float wAt = w * (1.0 - q.x / len);
    float aa = fwidth(q.y) + 1e-5;

    return 1.0 - smoothstep(wAt - aa, wAt + aa, q.y);
}

float starCoverage(vec2 q, float sz)
{
    return max(needle(q, sz, sz * 0.22), needle(vec2(q.y, q.x), sz, sz * 0.22));
}

float ringCoverage(vec2 q, float sz)
{
    float stroke = sz * 0.14;
    float d = abs(length(q) - sz) - stroke;
    float aa = fwidth(length(q)) + 1e-5;

    return 1.0 - smoothstep(-aa, aa, d);
}

vec3 sceneColor(vec2 uv, float caOff)
{
    if (caOff < 1e-4)
    {
        return texture(Sampler0, uv).rgb;
    }
    vec2 dir = uv - Focus;
    vec3 c;
    c.r = texture(Sampler0, uv + dir * caOff).r;
    c.g = texture(Sampler0, uv).g;
    c.b = texture(Sampler0, uv - dir * caOff).b;
    return c;
}

float linesAt(vec2 uv)
{
    if (ZoomLines <= 0.001 || LinesCount < 1.0)
    {
        return 0.0;
    }

    float coord;
    float dist;

    if (LinesMode < 0.5)
    {
        vec2 fd = (uv - Focus) * vec2(Aspect, 1.0);
        dist = length(fd) * 2.0;
        coord = atan(fd.y, fd.x) / TAU + 0.5;
    }
    else if (LinesMode < 1.5)
    {
        coord = uv.x;
        dist = abs(uv.x - Focus.x) * 2.0;
    }
    else
    {
        coord = uv.y;
        dist = abs(uv.y - Focus.y) * 2.0;
    }

    float x = coord * LinesCount;
    float idx = floor(x);
    float f = fract(x) - 0.5;
    float r = hash(idx + LinesSeed * 131.0);

    float hw = clamp(LinesThickness, 0.02, 1.0) * 0.5 * (0.4 + r);
    float aa = fwidth(x) + 1e-5;
    float line = 1.0 - smoothstep(hw - aa, hw + aa, abs(f));

    float inner = clamp(LinesInner, 0.0, 1.0) * (0.7 + 0.6 * r);
    float radial = smoothstep(inner, inner + 0.25, dist);

    return line * radial;
}

float shapesAt(vec2 uv)
{
    if (Shapes <= 0.001 || ShapesCount < 1.0)
    {
        return 0.0;
    }

    float maxReach = 0.5 * ShapesSpread * sqrt(Aspect * Aspect + 1.0) + 1.5 * ShapesSize + 0.05;
    if (length((uv - Focus) * vec2(Aspect, 1.0)) > maxReach)
    {
        return 0.0;
    }

    float cover = 0.0;

    int maxShapes = (uShapesMax > 0 && uShapesMax <= SHAPES_MAX) ? uShapesMax : SHAPES_MAX;
    for (int i = 0; i < SHAPES_MAX; i++)
    {
        if (i >= maxShapes || float(i) >= ShapesCount)
        {
            break;
        }

        float fi = float(i);
        vec2 off = (vec2(hash(fi * 2.0 + 1.0), hash(fi * 2.0 + 7.0)) - 0.5) * ShapesSpread;
        vec2 p = Focus + off;
        float sz = ShapesSize * (0.5 + hash(fi * 3.0 + 3.0));
        vec2 q = (uv - p) * vec2(Aspect, 1.0);

        float c = (hash(fi * 5.0 + 2.0) < 0.5) ? starCoverage(q, sz) : ringCoverage(q, sz);

        cover = max(cover, c);
    }

    return cover;
}

float shockwaveAt(vec2 uv)
{
    if (Shockwave <= 0.001)
    {
        return 0.0;
    }

    vec2 fd = (uv - Focus) * vec2(Aspect, 1.0);
    float r = length(fd);
    float rad = ShockwaveRadius * ShockwaveProgress;
    float stroke = ShockwaveWidth * 0.5 * (1.0 - 0.6 * ShockwaveProgress);
    if (abs(r - rad) > stroke + 0.02)
    {
        return 0.0;
    }
    float d = abs(r - rad) - stroke;
    float aa = fwidth(r) + 1e-5;
    float ring = 1.0 - smoothstep(-aa, aa, d);

    return ring;
}

float flashStarAt(vec2 uv)
{
    if (FlashStar <= 0.001)
    {
        return 0.0;
    }

    vec2 q = (uv - Focus) * vec2(Aspect, 1.0);
    if (length(q) > FlashStarSize * 1.5 + 0.05)
    {
        return 0.0;
    }

    float a = radians(FlashStarRotation);
    float ca = cos(a);
    float sa = sin(a);
    vec2 qr = vec2(q.x * ca - q.y * sa, q.x * sa + q.y * ca);

    float rays = max(needle(qr, FlashStarSize, FlashStarWidth), needle(vec2(qr.y, qr.x), FlashStarSize, FlashStarWidth));

    float glowR = max(FlashStarSize * FlashStarGlow, 1e-4);
    float glow = (FlashStarGlow > 0.001) ? (1.0 - smoothstep(0.0, glowR, length(q))) : 0.0;

    return max(rays, glow);
}

float centerShapeAt(vec2 uv)
{
    vec2 q = (uv - Focus) * vec2(Aspect, 1.0);
    float cover = 0.0;

    if (CenterStar > 0.001)
    {
        cover = max(cover, starCoverage(q, ShapesSize) * CenterStar);
    }

    if (CenterCircle > 0.001)
    {
        cover = max(cover, ringCoverage(q, ShapesSize) * CenterCircle);
    }

    return cover;
}

vec3 composite(vec2 uv, float caOff)
{
    vec3 c = sceneColor(uv, caOff);
    float ink = inkBurstAt(uv) * clamp(InkBurst, 0.0, 1.0);

    if (Silhouette > 0.001)
    {
        float cov = silCoverage(uv);
        vec3 bg = mix(BgColor, InkColor, ink);
        c = mix(c, mix(bg, SilColor, cov), clamp(Silhouette, 0.0, 1.0));
    }
    else
    {
        c = mix(c, InkColor, ink);
    }

    c = mix(c, LinesColor, clamp(linesAt(uv) * ZoomLines, 0.0, 1.0));
    c = mix(c, ShapesColor, clamp(shapesAt(uv) * Shapes, 0.0, 1.0));
    c = mix(c, ShapesColor, clamp(centerShapeAt(uv), 0.0, 1.0));
    c = mix(c, ShockwaveColor, clamp(shockwaveAt(uv) * Shockwave, 0.0, 1.0));
    c = mix(c, FlashStarColor, clamp(flashStarAt(uv) * FlashStar, 0.0, 1.0));
    return c;
}

void main()
{
    float caOff = clamp(Chroma, 0.0, 1.0) * 0.05;
    float zb = clamp(ZoomBlur, 0.0, 1.0);
    vec3 col = vec3(0.0);
    float alpha = 0.0;
    int n = 0;

    int blurSamples = (uBlurSamples > 0 && uBlurSamples <= BLUR_SAMPLES) ? uBlurSamples : BLUR_SAMPLES;
    for (int i = 0; i < BLUR_SAMPLES; i++)
    {
        if (i >= blurSamples)
        {
            break;
        }
        if (i > 0 && zb < 0.001)
        {
            break;
        }

        float s = blurSamples > 1 ? float(i) / float(blurSamples - 1) : 0.0;
        vec2 uv;

        if (BlurMode < 0.5)
        {
            uv = mix(texCoord, Focus, s * zb * 0.5);
        }
        else if (BlurMode < 1.5)
        {
            uv = texCoord + vec2((s - 0.5) * zb * 0.3, 0.0);
        }
        else
        {
            uv = texCoord + vec2(0.0, (s - 0.5) * zb * 0.3);
        }

        col += composite(uv, caOff);
        alpha += texture(Sampler0, uv).a;
        n++;
    }

    col /= float(n);
    alpha /= float(n);

    float l = dot(col, LUMA);
    col = mix(col, vec3(l), clamp(Grayscale, 0.0, 1.0));

    float t = smoothstep(ThresholdLevel - ThresholdSoft, ThresholdLevel + ThresholdSoft, dot(col, LUMA));
    col = mix(col, mix(DarkColor, LightColor, t), clamp(Threshold, 0.0, 1.0));

    col = mix(col, vec3(1.0) - col, clamp(Invert, 0.0, 1.0));
    col = mix(col, FlashColor, clamp(Flash, 0.0, 1.0));

    fragColor = vec4(col, alpha);
}
