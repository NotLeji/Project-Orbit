#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec2 ScreenSize;
uniform vec4 CensorParams;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main()
{
    int mode = int(CensorParams.x + 0.5);
    int shape = int(CensorParams.y + 0.5);
    float strength = max(1.0, CensorParams.z);
    bool hasCustomTex = CensorParams.w > 0.5;

    if (shape == 1)
    {
        vec2 centered = texCoord0 * 2.0 - 1.0;

        if (dot(centered, centered) > 1.0)
        {
            discard;
        }
    }

    vec2 customUv = vec2(texCoord0.x, 1.0 - texCoord0.y);
    float maskAlpha = 1.0;

    if (mode == 3)
    {
        if (!hasCustomTex)
        {
            fragColor = vertexColor;

            return;
        }

        vec4 texSample = texture(Sampler1, customUv);

        if (texSample.a <= 0.001)
        {
            discard;
        }

        fragColor = texSample * vertexColor;

        return;
    }

    if (hasCustomTex)
    {
        maskAlpha = texture(Sampler1, customUv).a;

        if (maskAlpha <= 0.001)
        {
            discard;
        }
    }

    vec2 screenSize = max(ScreenSize, vec2(1.0));

    if (mode == 2)
    {
        fragColor = vec4(vertexColor.rgb, vertexColor.a * maskAlpha);

        return;
    }

    if (mode == 1)
    {
        float tau = 6.28318530718;
        float directions = 12.0;
        float rings = 3.0;
        vec2 baseUv = clamp(gl_FragCoord.xy / screenSize, vec2(0.001), vec2(0.999));
        vec2 radius = strength / screenSize;
        vec3 sum = texture(Sampler0, baseUv).rgb;
        float weightSum = 1.0;

        for (float d = 0.0; d < tau; d += tau / directions)
        {
            vec2 dir = vec2(cos(d), sin(d));

            for (float r = 1.0; r <= rings; r += 1.0)
            {
                float frac = r / rings;
                float w = 1.1 - frac * 0.5;
                vec2 uv = clamp(baseUv + dir * radius * frac, vec2(0.001), vec2(0.999));

                sum += texture(Sampler0, uv).rgb * w;
                weightSum += w;
            }
        }

        fragColor = vec4(sum / weightSum, vertexColor.a * maskAlpha);

        return;
    }

    float block = max(2.0, strength);
    vec2 snapped = (floor(gl_FragCoord.xy / block) + 0.5) * block;
    vec2 uv = clamp(snapped / screenSize, vec2(0.001), vec2(0.999));
    vec3 sceneRgb = texture(Sampler0, uv).rgb;

    fragColor = vec4(sceneRgb, vertexColor.a * maskAlpha);
}
