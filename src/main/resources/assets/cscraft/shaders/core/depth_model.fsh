#version 150

uniform sampler2D Sampler0;
uniform float FlashlightOn;
uniform float FogEnd;

in vec2 texCoord;
in vec4 vertexColor;
in vec3 viewPos;
in vec3 viewNormal;
in float worldLight;

out vec4 fragColor;

// Тёплый жёлто-оранжевый свет (в стиле старого Dust 2 / лиминальных коридоров)
const vec3 WARM_LIGHT_COLOR = vec3(1.12, 0.90, 0.58);
const vec3 WARM_SHADOW_COLOR = vec3(0.76, 0.62, 0.42);
const vec3 WARM_FOG_COLOR = vec3(0.11, 0.08, 0.04);

void main() {
    vec4 texColor = texture(Sampler0, texCoord);
    if (texColor.a < 0.25) {
        discard;
    }

    vec3 baseRgb = texColor.rgb * vertexColor.rgb;
    float dist = length(viewPos);

    // Руки/оружие от первого лица в тёплом свете уровня
    if (gl_FragCoord.z < 0.85 && dist < 2.5) {
        vec3 handRgb = baseRgb * WARM_LIGHT_COLOR * 0.68;
        fragColor = vec4(clamp(handRgb, 0.0, 1.0), texColor.a);
        return;
    }

    // 1. Базовое тёплое жёлто-оранжевое освещение (достаточное для свободного ориентирования)
    vec3 tone = mix(WARM_SHADOW_COLOR, WARM_LIGHT_COLOR, worldLight);
    vec3 finalLight = tone * worldLight * 0.82;

    // 2. Очень слабый фонарик (едва заметное пятно поверх общего тёплого света)
    if (FlashlightOn > 0.5 && dist > 0.01) {
        vec3 toFrag = viewPos / dist;
        float spotCos = dot(toFrag, vec3(0.0, 0.0, -1.0));
        float cone = smoothstep(0.82, 0.95, spotCos);
        float atten = clamp(1.0 - (dist / 16.0), 0.0, 1.0);
        finalLight += vec3(1.0, 0.95, 0.85) * (cone * atten * 0.16);
    }

    vec3 litColor = baseRgb * finalLight;

    // Тёплый оранжевый бликовый оттенок
    litColor.r *= 1.05;
    litColor.g *= 0.98;
    litColor.b *= 0.84;

    // 3. Тёплый дымчато-янтарный туман в глубине развилок
    float fogStart = FogEnd * 0.28;
    float fogFactor = clamp((dist - fogStart) / max(1.0, FogEnd - fogStart), 0.0, 1.0);
    fogFactor = fogFactor * fogFactor;

    vec3 finalRgb = mix(litColor, WARM_FOG_COLOR, fogFactor);

    fragColor = vec4(clamp(finalRgb, 0.0, 1.0), texColor.a);
}