#version 150

uniform sampler2D Sampler0;
uniform float FlashlightOn;
uniform float FogEnd;
uniform float AmbientLevel;
uniform float IsDepthLevel;

in vec2 texCoord;
in vec4 vertexColor;
in vec3 viewPos;
in vec3 viewNormal;

out vec4 fragColor;

const vec3 FLASHLIGHT_COLOR = vec3(1.08, 1.02, 0.88);
const vec3 NIGHT_TINT = vec3(0.48, 0.56, 0.75);
const vec3 DEPTH_WARM_TINT = vec3(1.08, 0.88, 0.56);

void main() {
    vec4 texColor = texture(Sampler0, texCoord);
    if (texColor.a < 0.25) {
        discard;
    }

    vec3 baseRgb = texColor.rgb * vertexColor.rgb;
    float dist = length(viewPos);

    // Руки/оружие от первого лица
    if (gl_FragCoord.z < 0.85 && dist < 2.5) {
        if (IsDepthLevel > 0.5) {
            vec3 depthHandRgb = baseRgb * DEPTH_WARM_TINT * 0.62;
            fragColor = vec4(clamp(depthHandRgb, 0.0, 1.0), texColor.a);
            return;
        }
        float handLight = (FlashlightOn > 0.5) ? 0.18 : 0.09;
        vec3 handRgb = baseRgb * mix(NIGHT_TINT, FLASHLIGHT_COLOR, 0.35) * handLight;
        fragColor = vec4(clamp(handRgb, 0.0, 1.0), texColor.a);
        return;
    }

    // 1. Ночная темнота вне луча
    float nearSense = max(0.0, 1.0 - dist / 1.8) * 0.015;
    vec3 finalLight = NIGHT_TINT * (AmbientLevel * 0.7 + nearSense);

    // 2. Спокойный, чуть более широкий конус фонарика
    if (FlashlightOn > 0.5 && dist > 0.01) {
        vec3 toFrag = viewPos / dist;
        float spotCos = dot(toFrag, vec3(0.0, 0.0, -1.0));

        // Чуть шире основной круг и мягкое центральное пятно без пересвета
        float hotspot   = smoothstep(0.930, 0.980, spotCos) * 0.42;
        float innerCone = smoothstep(0.815, 0.935, spotCos) * 0.95;
        float outerCone = smoothstep(0.700, 0.855, spotCos) * 0.28;
        float cone = hotspot + innerCone + outerCone;

        float ndotl = abs(dot(viewNormal, -toFrag));
        float facing = mix(0.65, 1.0, ndotl);

        float farAtten = clamp(1.0 - (dist / 36.0), 0.0, 1.0);
        farAtten = pow(farAtten, 1.25);

        float beam = cone * facing * farAtten * 1.75;
        finalLight += FLASHLIGHT_COLOR * beam;
    }

    // 3. Мягкий тонемаппинг без вырвиглазного пересвета
    vec3 litColor = baseRgb * finalLight;
    litColor = litColor / (1.0 + litColor * 0.45);
    litColor = pow(max(litColor, vec3(0.0)), vec3(0.96));

    // 4. Чёрный PSX-туман вдали
    float fogStart = FogEnd * 0.25;
    float fogFactor = clamp((dist - fogStart) / max(1.0, FogEnd - fogStart), 0.0, 1.0);
    fogFactor = fogFactor * fogFactor;

    vec3 finalRgb = mix(litColor, vec3(0.0, 0.0, 0.0), fogFactor);

    fragColor = vec4(clamp(finalRgb, 0.0, 1.0), texColor.a);
}