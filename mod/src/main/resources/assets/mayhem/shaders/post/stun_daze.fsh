#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

// 기절(2026-12-27): 화면이 둘로 겹쳐 천천히 흔들리고 색이 빠지며, 가장자리가 어둡게 소용돌이친다.
// GameTime으로 계속 움직인다. 번쩍임 없음, Strength 0이면 원본.
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform StunDazeConfig {
    vec3 TintColor;
    float Strength;
    float Intensity;
    float PulseSpeed;
};

layout(location = 0) out vec4 fragColor;

vec3 screen(vec2 at) {
    return texture(InSampler, clamp(at, vec2(0.0), vec2(1.0))).rgb;
}

void main() {
    float aspect = ScreenSize.x / max(ScreenSize.y, 1.0);
    vec2 p = (texCoord - vec2(0.5)) * vec2(aspect, 1.0);
    float k = clamp(Intensity * Strength, 0.0, 1.0);
    float time = GameTime * 1200.0 * PulseSpeed;

    vec2 apart = vec2(cos(time * 1.7), 0.45 * sin(time * 2.3)) * 0.014 * k;
    vec3 color = screen(texCoord);
    vec3 twin = 0.5 * (screen(texCoord + apart) + screen(texCoord - apart));
    color = mix(color, twin, 0.8 * k);

    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(color, vec3(luma), 0.6 * k);

    float radius = length(p);
    // 정수 갈래라 각도가 이어지는 곳에 금이 보이지 않는다
    float swirl = 0.5 + 0.5 * sin(atan(p.y, p.x) * 3.0 + radius * 9.0 - time * 2.6);
    float edge = smoothstep(0.28, 0.95, radius + 0.08 * swirl);
    color = mix(color, TintColor * (0.35 + 0.5 * swirl), edge * 0.8 * k);
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
