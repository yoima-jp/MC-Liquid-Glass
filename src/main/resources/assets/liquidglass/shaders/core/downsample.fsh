#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 d = fwidth(texCoord) * 0.25;
    vec2 e = vec2(d.x, -d.y);
    fragColor = (texture(InSampler, texCoord + d) + texture(InSampler, texCoord - d)
               + texture(InSampler, texCoord + e) + texture(InSampler, texCoord - e)) * 0.25;
}
