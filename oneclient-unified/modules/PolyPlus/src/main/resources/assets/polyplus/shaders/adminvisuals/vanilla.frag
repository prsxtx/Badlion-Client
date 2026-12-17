#version 330
#include <liquidbounce:effect/effect.glsl>
in vec2 texCoord;out vec4 fragColor;uniform sampler2D InSampler;
void main(){vec4 f=texture(InSampler,texCoord);float d=fieldDistance(f);fragColor=glow(fieldColor(f),d>0.0&&d<2.0?fieldStrength(f):0.0);}
