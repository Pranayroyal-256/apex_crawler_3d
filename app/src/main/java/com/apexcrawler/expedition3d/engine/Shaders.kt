package com.apexcrawler.expedition3d.engine

object Shaders {

    // =========================================================================
    // 1. SHADOW DEPTH PASS (2048x2048 sun shadow map)
    // =========================================================================
    const val SHADOW_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uLightMVP;
void main() {
    gl_Position = uLightMVP * vec4(aPos, 1.0);
}
"""
    const val SHADOW_FRAG = """#version 300 es
precision mediump float;
void main() { }
"""

    // =========================================================================
    // 2. MAIN PBR + CLEARCOAT + PROCEDURAL BIOME DETAIL + 9-TAP PCF SHADOWS
    // =========================================================================
    // Vertex attributes:
    //   0: vec3 aPos
    //   1: vec3 aNormal
    //   2: vec2 aUV
    //   3: vec4 aColor (rgba sRGB-ish base albedo)
    //   4: vec4 aMat   (roughness, metallic, emission, matId)
    //      matId:
    //        0 = standard solid / rock prop
    //        1 = terrain surface (uses procedural world-space detail + normal bump)
    //        2 = car metallic clearcoat paint
    //        3 = car glass (reflective dark tinted)
    //        4 = rubber tire (deep tread micro-detail)
    //        5 = glossy water / mud puddle
    //        6 = volcanic lava glowing fissure
    //        7 = garage pedestal reflective grid floor
    //        8 = distant mountain silhouette
    const val PBR_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUV;
layout(location = 3) in vec4 aColor;
layout(location = 4) in vec4 aMat;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat3 uNormalMat;
uniform mat4 uLightVP;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUV;
out vec4 vColor;
out vec4 vMat;
out vec4 vShadowCoord;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(uNormalMat * aNormal);
    vUV = aUV;
    vColor = aColor;
    vMat = aMat;
    vShadowCoord = uLightVP * wp;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val PBR_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUV;
in vec4 vColor;
in vec4 vMat;
in vec4 vShadowCoord;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uSunIntensity;
uniform vec3 uHemiSky;
uniform vec3 uHemiGround;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform vec3 uSkyHorizon;
uniform vec3 uSkyZenith;
uniform float uTime;
uniform float uBiomeMat;
uniform float uShadowsEnabled;

// Dynamic vehicle headlights (world space)
uniform vec3 uHeadlightPos;
uniform vec3 uHeadlightDir;
uniform float uHeadlightPower;
uniform float uRoofBarOn;
uniform float uBrakeFlare;
uniform vec3 uTaillightPos;

// Shadow map
uniform sampler2D uShadowMap;

out vec4 fragColor;

const float PI = 3.14159265359;

// Fast 2D/3D procedural hash & value noise
float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm3(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 3; i++) {
        v += a * vnoise(p);
        p = rot * p * 2.05;
        a *= 0.5;
    }
    return v;
}

float DistributionGGX(vec3 N, vec3 H, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float NdotH = max(dot(N, H), 0.0);
    float NdotH2 = NdotH * NdotH;
    float denom = (NdotH2 * (a2 - 1.0) + 1.0);
    denom = PI * denom * denom + 1e-5;
    return a2 / denom;
}

float GeometrySchlickGGX(float NdotV, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return NdotV / (NdotV * (1.0 - k) + k + 1e-5);
}

float GeometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
    float NdotV = max(dot(N, V), 0.0);
    float NdotL = max(dot(N, L), 0.0);
    return GeometrySchlickGGX(NdotV, roughness) * GeometrySchlickGGX(NdotL, roughness);
}

vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

float sampleShadow(vec4 sc, float NdotL) {
    if (uShadowsEnabled < 0.5) return 1.0;
    vec3 proj = sc.xyz / max(sc.w, 1e-5);
    proj = proj * 0.5 + 0.5;
    if (proj.z > 1.0 || proj.x < 0.002 || proj.x > 0.998 || proj.y < 0.002 || proj.y > 0.998) {
        return 1.0;
    }
    float bias = max(0.0026 * (1.0 - NdotL), 0.0009);
    float shadow = 0.0;
    vec2 texel = vec2(1.0 / 2048.0);
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float pcfDepth = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel * 1.4).r;
            shadow += (proj.z - bias > pcfDepth) ? 0.0 : 1.0;
        }
    }
    shadow /= 9.0;
    // Soft fade near shadow box border
    float edgeFade = smoothstep(0.42, 0.49, max(abs(proj.x - 0.5), abs(proj.y - 0.5)));
    return mix(shadow, 1.0, edgeFade);
}

vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    // Convert vertex albedo to linear space
    vec3 albedo = pow(max(vColor.rgb, vec3(0.001)), vec3(2.2));
    float roughness = clamp(vMat.x, 0.06, 0.99);
    float metallic = clamp(vMat.y, 0.0, 1.0);
    float emission = vMat.z;
    float matId = vMat.w;

    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec3 extraEmissive = vec3(0.0);
    float clearcoat = 0.0;

    // ----- Procedural high-frequency surface detail per material ID -----
    if (matId > 0.5 && matId < 1.5) {
        // TERRAIN: rich triplanar-like world-space micro-relief, strata, ripples, ice sparkles
        vec2 wpXZ = vWorldPos.xz;
        float n1 = fbm3(wpXZ * 0.22);
        float n2 = fbm3(wpXZ * 1.15);
        float grit = vnoise(wpXZ * 5.2);
        float slopeAmt = 1.0 - clamp(N.y, 0.0, 1.0);

        // Compute micro-normal perturbation from height derivative
        float e = 0.14;
        float hC = fbm3(wpXZ * 0.95);
        float hX = fbm3((wpXZ + vec2(e, 0.0)) * 0.95);
        float hZ = fbm3((wpXZ + vec2(0.0, e)) * 0.95);
        float bumpStrength = mix(0.28, 0.52, clamp(uBiomeMat == 1.0 ? 1.0 : 0.0, 0.0, 1.0));
        N = normalize(N + vec3((hC - hX) * bumpStrength, 0.0, (hC - hZ) * bumpStrength));

        // Subtle rock/dirt tonal variation
        albedo *= mix(0.76, 1.24, n1 * 0.65 + n2 * 0.25 + grit * 0.1);

        // Biome-specific micro-polish
        float biomeBlendRock = smoothstep(0.18, 0.48, slopeAmt);
        if (uBiomeMat > 3.5 && uBiomeMat < 4.5) {
            // Volcanic Ridge: glowing molten fissures on steep cliffs!
            float fissure = smoothstep(0.69, 0.78, fbm3(wpXZ * 0.34 + vec2(uTime * 0.03, -uTime * 0.02)));
            float cliffGlow = fissure * smoothstep(0.16, 0.55, slopeAmt);
            float pulse = 0.8 + 0.2 * sin(uTime * 2.8 + wpXZ.y * 0.25);
            extraEmissive += vec3(3.2, 0.75, 0.10) * cliffGlow * pulse;
            roughness = mix(roughness, 0.55, biomeBlendRock);
        } else if (uBiomeMat > 4.5) {
            // Everest Summit: snow sparkles + glossy blue ice patches!
            float icePatch = smoothstep(0.62, 0.76, n1);
            roughness = mix(0.78, 0.18, icePatch);
            albedo = mix(albedo, vec3(0.55, 0.78, 0.96), icePatch * 0.38);
            // Crisp snow glint
            float glint = pow(hash21(floor(wpXZ * 16.0)), 22.0) * max(dot(reflect(-L, N), V), 0.0);
            extraEmissive += vec3(1.6, 1.85, 2.2) * glint * 1.4;
        } else if (uBiomeMat > 1.5 && uBiomeMat < 2.5) {
            // Mud & River Gorge: wet glossy mud sheen
            float wet = smoothstep(0.52, 0.72, n1);
            roughness = mix(roughness, 0.16, wet * 0.85);
            albedo *= mix(1.0, 0.65, wet * 0.6);
        } else if (uBiomeMat > 2.5 && uBiomeMat < 3.5) {
            // Desert Canyon: stratified cliff sandstone bands + sand ripples
            float strata = sin(vWorldPos.y * 2.6 + n1 * 4.0) * 0.5 + 0.5;
            albedo *= mix(vec3(1.0), vec3(0.84, 0.56, 0.42), strata * biomeBlendRock * 0.65);
            float ripple = sin(wpXZ.x * 2.4 + wpXZ.y * 1.4 + n1 * 5.0) * 0.08;
            N = normalize(N + vec3(ripple, 0.0, ripple * 0.5));
        }

        // Subtle tire rut sheen darkening in center
        roughness = clamp(roughness + (grit - 0.5) * 0.12, 0.12, 0.98);
    } else if (matId > 1.5 && matId < 2.5) {
        // METALLIC CLEARCOAT CAR PAINT
        float flake = hash21(floor(vWorldPos.xz * 48.0 + vWorldPos.y * 36.0));
        albedo *= mix(0.95, 1.07, flake * 0.45);
        clearcoat = 0.85;
        roughness = clamp(roughness, 0.22, 0.45);
    } else if (matId > 2.5 && matId < 3.5) {
        // TINTED AUTOMOTIVE GLASS
        clearcoat = 1.0;
        roughness = 0.06;
        metallic = 0.25;
    } else if (matId > 3.5 && matId < 4.5) {
        // TIRE RUBBER micro-grit
        float g = vnoise(vUV * 26.0);
        albedo *= mix(0.82, 1.15, g);
        roughness = clamp(0.78 + g * 0.16, 0.68, 0.96);
    } else if (matId > 4.5 && matId < 5.5) {
        // GLOSSY WATER / MUD PUDDLE
        float w1 = sin(vWorldPos.x * 3.1 + uTime * 2.2) * cos(vWorldPos.z * 2.7 - uTime * 1.8);
        float w2 = sin((vWorldPos.x + vWorldPos.z) * 4.8 - uTime * 3.1);
        N = normalize(N + vec3((w1 + w2) * 0.055, 0.0, (w1 - w2) * 0.055));
        roughness = 0.07;
        clearcoat = 1.0;
    } else if (matId > 5.5 && matId < 6.5) {
        // VOLCANIC LAVA GLOW
        float lv = fbm3(vWorldPos.xz * 0.55 + vec2(0.0, uTime * 0.18));
        float pulse = 0.82 + 0.22 * sin(uTime * 3.4 + vWorldPos.z * 0.4);
        extraEmissive += mix(vec3(2.8, 0.45, 0.05), vec3(4.5, 2.2, 0.25), lv) * pulse;
    } else if (matId > 6.5 && matId < 7.5) {
        // GARAGE SHOWROOM PEDESTAL GRID FLOOR
        vec2 g = abs(fract(vWorldPos.xz * 1.25 - 0.5) - 0.5) / max(fwidth(vWorldPos.xz * 1.25), vec2(0.002));
        float line = 1.0 - min(min(g.x, g.y), 1.0);
        float distR = length(vWorldPos.xz - vec2(0.0));
        extraEmissive += vec3(0.95, 0.45, 0.12) * line * 0.32 * smoothstep(22.0, 2.0, distR);
        roughness = 0.18;
        clearcoat = 0.6;
    } else if (matId > 7.5 && matId < 8.5) {
        // DISTANT MOUNTAIN SILHOUETTE: aerial perspective blend
        albedo *= 0.85;
        roughness = 0.96;
    }

    // Standard emissive boost
    if (emission > 0.01) {
        extraEmissive += albedo * emission * (1.0 + uBrakeFlare * (albedo.r > albedo.b * 2.0 ? 2.2 : 0.0));
    }

    // ----- Cook-Torrance PBR Direct Sun -----
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    float NdotL = max(dot(N, L), 0.0);
    float NdotV = max(dot(N, V), 0.0);
    vec3 H = normalize(V + L);

    float D = DistributionGGX(N, H, roughness);
    float G = GeometrySmith(N, V, L, roughness);
    vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

    vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
    vec3 specular = (D * G * F) / (4.0 * NdotV * NdotL + 1e-4);

    // Clearcoat lobe (gives cars crisp showroom paint & glass!)
    if (clearcoat > 0.01) {
        float Dc = DistributionGGX(N, H, 0.08);
        float Gc = GeometrySmith(N, V, L, 0.08);
        float Fc = 0.04 + 0.96 * pow(clamp(1.0 - max(dot(H, V), 0.0), 0.0, 1.0), 5.0);
        specular += vec3(Dc * Gc * Fc * 0.25 * clearcoat) / (4.0 * NdotV * NdotL + 1e-4);
    }

    float shadow = sampleShadow(vShadowCoord, NdotL);
    // Keep slight cool ambient fill in shadows so dark slopes remain readable
    float shadowLit = mix(0.28, 1.0, shadow);
    vec3 Lo = (kD * albedo / PI + specular) * uSunColor * uSunIntensity * NdotL * shadowLit;

    // ----- Dynamic Vehicle Headlights + Roof Lightbar Spot -----
    if (uHeadlightPower > 0.01 && matId < 7.5) {
        vec3 toFrag = vWorldPos - uHeadlightPos;
        float dist = length(toFrag);
        if (dist > 0.3 && dist < 44.0) {
            vec3 lDir = toFrag / dist;
            float cone = smoothstep(0.55, 0.94, dot(lDir, normalize(uHeadlightDir)));
            float atten = 1.0 / (1.0 + 0.045 * dist + 0.0085 * dist * dist);
            float hNdotL = max(dot(N, -lDir), 0.0);
            float beamStrength = uHeadlightPower * (1.0 + uRoofBarOn * 0.65);
            Lo += albedo * vec3(1.0, 0.96, 0.84) * (cone * atten * hNdotL * beamStrength * 4.5);
        }
    }

    // Subtle red brake glow on road right behind vehicle
    if (uBrakeFlare > 0.05 && matId > 0.5 && matId < 1.5) {
        float tDist = length(vWorldPos - uTaillightPos);
        if (tDist < 6.0) {
            float ta = 1.0 / (1.0 + tDist * tDist * 0.8);
            Lo += albedo * vec3(1.0, 0.14, 0.12) * (ta * uBrakeFlare * 1.4);
        }
    }

    // ----- Hemisphere Sky/Ground Ambient + Reflection Rim -----
    float hemiMix = N.y * 0.5 + 0.5;
    vec3 hemiIrr = mix(uHemiGround, uHemiSky, hemiMix);
    vec3 ambient = kD * albedo * hemiIrr * 0.72;

    // Fake environment sky reflection for glossy paint, glass, puddles, wet mud, ice
    vec3 R = reflect(-V, N);
    float envMix = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 envColor = mix(uSkyHorizon, uSkyZenith, pow(envMix, 0.65));
    vec3 reflFresnel = fresnelSchlick(NdotV, F0);
    float gloss = 1.0 - roughness;
    ambient += envColor * (reflFresnel * gloss * gloss * 1.15 + vec3(0.06 * clearcoat * (1.0 - NdotV)));

    // Volcanic ambient under-glow on road cliffs
    if (uBiomeMat > 3.5 && uBiomeMat < 4.5 && matId < 2.5) {
        ambient += vec3(0.26, 0.05, 0.02) * (1.0 - hemiMix);
    }

    vec3 color = ambient + Lo + extraEmissive;

    // ----- Atmospheric Exponential Fog + Mie Sun Scattering -----
    float distToCam = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-pow(distToCam * uFogDensity, 1.38));
    fogFactor = clamp(fogFactor, 0.0, 1.0);
    if (matId > 7.5 && matId < 8.5) {
        fogFactor *= 0.62;
    }
    vec3 viewDir = normalize(vWorldPos - uCamPos);
    float sunAmt = max(dot(viewDir, L), 0.0);
    vec3 mieFog = mix(uFogColor, uSunColor * 1.05, pow(sunAmt, 7.0) * 0.55);
    color = mix(color, mieFog, fogFactor);

    // ----- ACES Filmic Tone Mapping + Gamma -----
    color = acesToneMap(color);
    color = pow(color, vec3(1.0 / 2.2));

    fragColor = vec4(color, vColor.a);
}
"""

    // =========================================================================
    // 3. PROCEDURAL SKY DOME (Rayleigh gradient + Sun disk + Mie + FBM clouds)
    // =========================================================================
    const val SKY_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProjNoTrans;
out vec3 vDir;
void main() {
    vDir = aPos;
    vec4 p = uViewProjNoTrans * vec4(aPos, 1.0);
    gl_Position = p.xyww;
}
"""

    const val SKY_FRAG = """#version 300 es
precision highp float;
in vec3 vDir;

uniform vec3 uSkyZenith;
uniform vec3 uSkyHorizon;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uFogColor;
uniform float uTime;
uniform float uBiomeMat;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 m = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = m * p * 2.04;
        a *= 0.5;
    }
    return v;
}

vec3 acesToneMap(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 dir = normalize(vDir);
    vec3 L = normalize(uSunDir);

    float h = clamp(dir.y, 0.0, 1.0);
    vec3 sky = mix(uSkyHorizon, uSkyZenith, pow(h, 0.52));

    // Below horizon blends smoothly into valley mist
    if (dir.y < 0.0) {
        sky = mix(uSkyHorizon, uFogColor * 0.55, clamp(-dir.y * 3.2, 0.0, 1.0));
    }

    // Mie scattering glow + solar disk
    float sunDot = max(dot(dir, L), 0.0);
    sky += uSunColor * pow(sunDot, 10.0) * 0.42;
    sky += uSunColor * pow(sunDot, 140.0) * 1.1;
    float sunDisk = smoothstep(0.9986, 0.99945, sunDot);
    sky += uSunColor * sunDisk * 5.2;

    // Animated layered clouds
    if (dir.y > 0.03) {
        vec2 cUV = dir.xz / (dir.y + 0.19) * 1.25;
        vec2 drift1 = vec2(uTime * 0.012, uTime * 0.008);
        vec2 drift2 = vec2(-uTime * 0.007, uTime * 0.014);
        float c1 = fbm(cUV + drift1);
        float c2 = fbm(cUV * 1.85 + drift2);
        float cloud = smoothstep(0.46, 0.82, c1 * 0.72 + c2 * 0.38);
        cloud *= smoothstep(0.03, 0.24, dir.y);
        // Cloud lighting from sun
        vec3 cloudBase = mix(uSkyHorizon * 0.85, vec3(0.95, 0.97, 1.0), 0.42);
        vec3 cloudLit = mix(cloudBase, uSunColor * 1.35, pow(sunDot, 3.0) * 0.72 + 0.18);
        if (uBiomeMat > 3.5 && uBiomeMat < 4.5) {
            // Volcanic ash cloud tint
            cloudLit = mix(vec3(0.32, 0.12, 0.10), vec3(1.15, 0.38, 0.14), pow(sunDot, 2.0) * 0.65);
        }
        sky = mix(sky, cloudLit, cloud * 0.58);
    }

    // Subtle crisp horizon haze band
    float band = exp(-abs(dir.y) * 9.0);
    sky = mix(sky, mix(uSkyHorizon, uSunColor, pow(sunDot, 4.0) * 0.38), band * 0.35);

    sky = acesToneMap(sky);
    sky = pow(sky, vec3(1.0 / 2.2));
    fragColor = vec4(sky, 1.0);
}
"""

    // =========================================================================
    // 4. GPU BILLBOARD PARTICLE SHADER (Dust, Mud, Snow, Smoke, NOS, Sparkles)
    // =========================================================================
    const val PARTICLE_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in float aSize;

uniform mat4 uViewProj;
uniform float uPixelScale;

out vec4 vColor;

void main() {
    vec4 clip = uViewProj * vec4(aPos, 1.0);
    gl_Position = clip;
    gl_PointSize = clamp((aSize * uPixelScale) / max(clip.w, 0.5), 2.0, 128.0);
    vColor = aColor;
}
"""

    const val PARTICLE_FRAG = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    vec2 c = gl_PointCoord - vec2(0.5);
    float d = length(c) * 2.0;
    if (d > 1.0) discard;
    float soft = pow(1.0 - d, 1.75);
    fragColor = vec4(vColor.rgb, vColor.a * soft);
}
"""

    // =========================================================================
    // 5. ADDITIVE FX SHADER (Headlight cones, fuel beacon beams, NOS plumes)
    // =========================================================================
    const val FX_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
uniform mat4 uMVP;
out vec4 vColor;
void main() {
    vColor = aColor;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val FX_FRAG = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
}
"""
}
