#version 330

#moj_import <minecraft:dynamictransforms.glsl>

layout(std140) uniform BlockEsp {
    vec4 RangeOrigin;
    float LineWidth;
};

in vec3 relativePosition;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    vec3 offset = relativePosition - RangeOrigin.xyz;
    if (dot(offset, offset) > RangeOrigin.w * RangeOrigin.w) discard;
    fragColor = vertexColor * ColorModulator;
}
