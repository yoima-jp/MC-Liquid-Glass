#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec2 UV3;
layout(location = 6) in vec4 Normal;
layout(location = 7) in float LineWidth;

layout(location = 0) out vec2 point;
layout(location = 1) flat out vec2 halfSize;
layout(location = 2) flat out vec4 motion;
layout(location = 3) flat out vec2 pointer;
layout(location = 4) flat out vec2 slider;
layout(location = 5) flat out vec2 hit;
layout(location = 6) flat out vec4 flash;
layout(location = 7) flat out int row;
layout(location = 8) flat out vec4 style;
layout(location = 9) flat out int strongRefraction;

void main() {
    // See GlassQuad.vertex. Keep per-surface settings independent of draw batching.
    int bits = floatBitsToInt(Position.z)-0x20000000;
    strongRefraction = bits < 0 ? 1 : 0;
    row = (bits & 2047)-1;
    style = vec4(float((bits>>11)&3), float((bits>>13)&127)/100.0,
                 float((bits>>20)&31)/10.0, float((bits>>25)&31)/10.0);
    gl_Position = ProjMat * ModelViewMat * vec4(Position.xy, 0.0, 1.0);
    halfSize = abs(UV0);
    point = UV0 + sign(UV0) * halfSize.y * vec2(1.0, 1.5);
    if (UV3.x == -17.0) {
        vec2 shift = abs(vec2(UV2)/16.0);
        point += sign(UV0)*vec2(max(0.0,shift.x+LineWidth-halfSize.x)+16.0,shift.y+UV3.y+16.0);
    }
    if (UV3.x > -2.0) point.x += UV0.x * max(0.0, -UV3.x - 1.0);
    motion = vec4((Color.rgb * 255.0 - 48.0) / 128.0, Color.a);
    pointer = vec2(UV1);
    slider = UV3;
    hit = vec2(UV2) / 16.0;
    // 42 signed-normalized steps per press preserve the exact one-, two- and three-press levels.
    flash = vec4(Normal.x, Normal.y * (127.0 / 42.0), Normal.z, LineWidth);
}
