// LEZY LIGHTS — Iris shaderpack SSBO and sampler adapter.
// Spliced with shaders/include/lezylight_model.glsl at the model marker by PackPatcher.
#extension GL_ARB_shader_storage_buffer_object : enable
#extension GL_ARB_shading_language_420pack : enable

layout(std430, binding = 5) buffer LezyLightData
{
    vec4 lezyCount;
    vec4 lezyAtlas;
    vec4 lezyCamFwd;
    vec4 lezyProj;
    vec4 lezyL[];
};

layout(std430, binding = 8) buffer LezyClusterData
{
    vec4 lezyClusterHeader;
    vec4 lezyCluster[];
};

uniform sampler2D lezyShadowAtlas;
uniform sampler2D lezyShadowColor;
uniform sampler2D lezyCharMask;
uniform sampler2D lezyGroupTex;

//@LEZY_MODEL@

bool lezyHasOutline()
{
    return lezyCount.x > 0.5 && lezyCount.x <= 64.5 && lezyAtlas.w >= 1.5;
}

#ifdef LEZY_OUTLINE_DEBUG
float lezyInnerDbg = 0.0;
float lezyInnerDbg2 = 0.0;
float lezyInnerDbg3 = 0.0;
#endif

float lezyInteriorPair(float zA, float zB, float zC)
{
    float d = abs(zA + zB - 2.0 * zC);
    float lo = 0.012 + zC * 0.004;
    float hi = 0.12 * zC;

#ifdef LEZY_OUTLINE_DEBUG
    lezyInnerDbg = max(lezyInnerDbg, d);
    lezyInnerDbg2 = zC;
    lezyInnerDbg3 = zA;
#endif

    if (abs(zA - zC) > hi || abs(zB - zC) > hi)
    {
        return 0.0;
    }

    return smoothstep(lo, lo * 3.0, d) * (1.0 - smoothstep(hi, hi * 2.5, d));
}

void lezylight_run(vec3 playerPos, vec3 shadowPos, vec3 nWorld, vec3 geoNWorld,
    float smoothness, float edgeMask2, float edgeMask4, float edgeMaskIn,
    vec3 lezyDest, bool inkOnly, out vec3 outDiffuse, out vec3 outSpec)
{
    outDiffuse = vec3(0.0);
    outSpec = vec3(0.0);

    if (!(lezyCount.x > 0.5 && lezyCount.x <= 64.5))
    {
        return;
    }

    int count = min(int(lezyCount.x), 64);

    if (count <= 0)
    {
        return;
    }

#ifdef LEZY_OUTLINE_DEBUG
    float dbgInner = 0.0;
#endif

    LEZY_TILE = lezyAtlas.y > 0.5 ? lezyAtlas.y : 1024.0;
    LEZY_FILTER = lezyAtlas.z;

    vec3 inkAcc = vec3(0.0);
    float clusterActive = lezyCount.y > 0.5 ? lezyClusterHeader.z : 0.0;
    vec4 cbits = vec4(0.0);

    if (clusterActive > 0.5)
    {
        vec2 clusterUv = gl_FragCoord.xy / lezyCount.yz;
        int cx = min(int(clusterUv.x * lezyClusterHeader.x), int(lezyClusterHeader.x) - 1);
        int cy = min(int(clusterUv.y * lezyClusterHeader.y), int(lezyClusterHeader.y) - 1);

        cbits = lezyCluster[cy * int(lezyClusterHeader.x) + cx];

        if (cbits.x < 0.5 && cbits.y < 0.5 && cbits.z < 0.5)
        {
            return;
        }
    }

    vec3 n = normalize(nWorld);
    vec3 geoN = normalize(geoNWorld);
    vec3 viewDir = normalize(-playerPos);

    bool masksLoaded = false;
    float celMask = 0.0;
    int lezyCat = 0;

    LezySurface S;

    S.pos = playerPos;
    S.shadowPos = shadowPos;
    S.n = n;
    S.geoN = geoN;
    S.rimN = n;
    S.actN = n;
    S.viewDir = viewDir;
    S.smoothness = smoothness;
    S.specGain = 0.8;
    S.slopeMax = 6.0;

    for (int i = 0; i < count; i++)
    {
        int b = i * 38;

        if (clusterActive > 0.5)
        {
            int cw = i / 24;
            float cword = cw == 0 ? cbits.x : (cw == 1 ? cbits.y : cbits.z);

            if (mod(floor(cword / exp2(float(i - cw * 24))), 2.0) < 0.5)
            {
                continue;
            }
        }

        vec4 dPos = lezyL[b];
        vec4 dDir = lezyL[b + 2];

        float type = dPos.w;
        vec3 toLight = dPos.xyz - playerPos;
        float dist = length(toLight);
        float range = dDir.w;

        if (type <= 2.5 && dist > range)
        {
            continue;
        }

        if (!masksLoaded)
        {
            masksLoaded = true;

            if (lezyCount.y > 0.5)
            {
                vec2 lezySuv = gl_FragCoord.xy / lezyCount.yz;

                if (mod(floor(lezyAtlas.w + 0.5), 2.0) > 0.5)
                {
                    float charDepth = texture2D(lezyCharMask, lezySuv).r;

                    if (charDepth < 0.9999)
                    {
                        float denom = (2.0 * charDepth - 1.0) + lezyCamFwd.w;
                        float charViewZ = abs(denom) > 1e-6 ? lezyProj.x / denom : 1e6;
                        float fragViewZ = dot(lezyCamFwd.xyz, playerPos);
                        float charTol = max(0.15, charViewZ * 0.02);

                        if (charViewZ <= fragViewZ + charTol)
                        {
                            celMask = 1.0;
                        }
                    }
                }

                if (lezyClusterHeader.w > 0.5)
                {
                    lezyCat = int(texture2D(lezyGroupTex, lezySuv).r * 255.0 + 0.5);
                }
            }
        }

        float lezyAffect = lezyL[b + 7].w;

        if (!(celMask > 0.5 ? lezyAffect > 1.5 : ((lezyAffect > 0.5 && lezyAffect < 1.5) || lezyAffect > 2.5)))
        {
            continue;
        }

        float lezyGroupBits = lezyL[b + 36].z;

        if (lezyGroupBits < 16777215.0 && lezyCat >= 1
            && mod(floor(lezyGroupBits / exp2(float(lezyCat - 1))), 2.0) < 0.5)
        {
            continue;
        }

        vec4 dCol = lezyL[b + 1];
        vec4 dUp = lezyL[b + 3];
        vec4 dCone = lezyL[b + 4];
        vec4 dBarn = lezyL[b + 5];
        vec4 dMisc = lezyL[b + 6];

        if (type > 2.5)
        {
#ifdef LEZY_INK_ONLY
            continue;
#else
            if (inkOnly)
            {
                continue;
            }

            float edge = dBarn.w;
            float fall = 1.0 - smoothstep(range * (1.0 - edge), range, dist);
            vec3 fill = dCol.rgb;

            if (dMisc.y > 1.5)
            {
                fill = mix(dBarn.rgb, dCol.rgb, n.y * 0.5 + 0.5);
            }

            float occlusion = lezyL[b + 15].y;
            float crevice = smoothstep(0.0, 0.35, geoN.y * 0.5 + 0.5);

            outDiffuse += fill * dCol.a * fall * 0.25 * mix(1.0, crevice, occlusion);

            continue;
#endif
        }

        LezyLightDesc Ld;

        Ld.pos = dPos.xyz;
        Ld.type = type;
        Ld.color = dCol.rgb;
        Ld.intensity = dCol.a;
        Ld.dir = dDir.xyz;
        Ld.range = range;
        Ld.up = dUp.xyz;
        Ld.srcRadius = dUp.w;
        Ld.cosOuter = dCone.x;
        Ld.cosInner = dCone.y;
        Ld.shapeWH = dCone.zw;
        Ld.shapeId = mod(dMisc.y, 10.0);
        Ld.twoSided = dMisc.y >= 10.0;
        Ld.spread = dMisc.x;
        Ld.thickness = dMisc.w;
        Ld.barn = dBarn;
        Ld.barnSoft = dMisc.z;
        Ld.firstTile = lezyL[b + 7].x;
        Ld.cube = type < 0.5 || type > 1.5 || lezyL[b + 7].y > 0.5;
        Ld.across = lezyAtlas.x;
        Ld.near = LEZY_NEAR;
        Ld.shadowMatrix = mat4(lezyL[b + 8], lezyL[b + 9], lezyL[b + 10], lezyL[b + 11]);
        Ld.softDial = lezyL[b + 7].z;
        Ld.disp = lezyL[b + 12].x;
        Ld.dispScale = lezyL[b + 12].y;
        Ld.dispPhase = lezyL[b + 12].z;
        Ld.waterDist = lezyL[b + 12].w;
        Ld.waterY = lezyL[b + 13].z;
        Ld.sss = lezyL[b + 13].x;
        Ld.iesProfile = lezyL[b + 13].y;
        Ld.rimKnob = lezyL[b + 13].w;
        Ld.rimWidth = lezyL[b + 36].x;
        Ld.falloffMode = lezyL[b + 36].y;
        Ld.specRim = lezyL[b + 36].w;
        Ld.actorTile0 = lezyL[b + 16].x;
        Ld.actorNear0 = lezyL[b + 16].y;
        Ld.actorFar0 = lezyL[b + 16].z;
        Ld.actorTan0 = lezyL[b + 16].w;
        Ld.actorMatrix0 = mat4(lezyL[b + 17], lezyL[b + 18], lezyL[b + 19], lezyL[b + 20]);
        Ld.actorTile1 = lezyL[b + 21].x;
        Ld.actorNear1 = lezyL[b + 21].y;
        Ld.actorFar1 = lezyL[b + 21].z;
        Ld.actorTan1 = lezyL[b + 21].w;
        Ld.actorMatrix1 = mat4(lezyL[b + 22], lezyL[b + 23], lezyL[b + 24], lezyL[b + 25]);
        Ld.actorTile2 = lezyL[b + 26].x;
        Ld.actorNear2 = lezyL[b + 26].y;
        Ld.actorFar2 = lezyL[b + 26].z;
        Ld.actorTan2 = lezyL[b + 26].w;
        Ld.actorMatrix2 = mat4(lezyL[b + 27], lezyL[b + 28], lezyL[b + 29], lezyL[b + 30]);
        Ld.actorTile3 = lezyL[b + 31].x;
        Ld.actorNear3 = lezyL[b + 31].y;
        Ld.actorFar3 = lezyL[b + 31].z;
        Ld.actorTan3 = lezyL[b + 31].w;
        Ld.actorMatrix3 = mat4(lezyL[b + 32], lezyL[b + 33], lezyL[b + 34], lezyL[b + 35]);
        Ld.cel = lezyL[b + 14];

        LezyShadeOut R;

        lezyShadeLight(lezyShadowAtlas, lezyShadowColor, Ld, S, inkOnly,
            Ld.cel.x > 0.5 && celMask > 0.5, R);

        if (lezyCount.w > 0.5)
        {
            outDiffuse = vec3(max(R.shade.r, max(R.shade.g, R.shade.b)),
                clamp(1.0 - dist / range, 0.0, 1.0), clamp(R.celReach, 0.0, 1.0));
            outSpec = vec3(0.0);

            continue;
        }

#ifndef LEZY_INK_ONLY
        outDiffuse += R.diffuse;
        outSpec += R.spec;
#endif

        float outline = lezyL[b + 15].x;
        float outlineInner = lezyL[b + 37].x;
        float outlineTarget = lezyL[b + 37].y;
        float outlineBlend = lezyL[b + 37].z;
        bool lezyTargetOk = outlineTarget < 0.5
            || (outlineTarget < 1.5 ? celMask > 0.5 : celMask < 0.5);

        if (outline > 0.001 && max(edgeMask2, edgeMask4) > 0.001 && lezyTargetOk)
        {
            float edge = mix(edgeMask2, edgeMask4, clamp((lezyL[b + 15].z - 2.0) * 0.5, 0.0, 1.0));

            edge = smoothstep(mix(0.35, 0.05, lezyL[b + 15].w), mix(1.0, 4.5, lezyL[b + 15].w), edge);

            vec3 inkL = dCol.rgb * R.inkBase * (edge * outline * 1.5);

            inkAcc += outlineBlend < 0.5 ? inkL : lezyInkBlendDelta(lezyDest, inkL, outlineBlend);
        }

        if (outlineInner > 0.001 && edgeMaskIn > 0.001 && lezyTargetOk)
        {
            float edgeIn = smoothstep(mix(0.35, 0.05, lezyL[b + 15].w), mix(1.0, 4.5, lezyL[b + 15].w), edgeMaskIn);
            vec3 inkL = dCol.rgb * R.inkInner * (edgeIn * outlineInner * 1.5);

            inkAcc += outlineBlend < 0.5 ? inkL : lezyInkBlendDelta(lezyDest, inkL, outlineBlend);
        }

#ifdef LEZY_OUTLINE_DEBUG
        dbgInner = max(dbgInner, step(0.001, outlineInner));
#endif
    }

    outDiffuse = lezyGuard(outDiffuse * LEZY_GAIN);
    outSpec = lezyGuard(outSpec * LEZY_GAIN + min(inkAcc, vec3(16.0)));

#ifdef LEZY_OUTLINE_DEBUG
    outDiffuse = vec3(clamp(1.0 - length(playerPos) / 30.0, 0.0, 1.0),
        clamp(lezyInnerDbg * 10.0, 0.0, 1.0), clamp(lezyInnerDbg2 * 0.1, 0.0, 1.0));
    outSpec = vec3(clamp(edgeMaskIn * 4.0, 0.0, 1.0), clamp(lezyInnerDbg3 * 0.1, 0.0, 1.0), dbgInner);
#endif

#ifdef LEZY_ACTOR_GATE_DEBUG
    outDiffuse = vec3(0.0);
    outSpec = lezyActorGateDbg;
#endif
}

#ifndef LEZY_INK_ONLY
void lezylight_apply(vec3 playerPos, vec3 shadowPos, vec3 nWorld, vec3 geoNWorld,
    float smoothness, float edgeMask2, float edgeMask4, float edgeMaskIn,
    vec3 lezyDest, out vec3 outDiffuse, out vec3 outSpec)
{
    lezylight_run(playerPos, shadowPos, nWorld, geoNWorld, smoothness,
        edgeMask2, edgeMask4, edgeMaskIn, lezyDest, false, outDiffuse, outSpec);
}
#endif

void lezylight_ink_only(vec3 playerPos, vec3 nWorld,
    float edgeMask2, float edgeMask4, float edgeMaskIn, vec3 lezyDest, out vec3 outInk)
{
    vec3 lezyDrop;

    lezylight_run(playerPos, playerPos, nWorld, nWorld, 0.0,
        edgeMask2, edgeMask4, edgeMaskIn, lezyDest, true, lezyDrop, outInk);
}
