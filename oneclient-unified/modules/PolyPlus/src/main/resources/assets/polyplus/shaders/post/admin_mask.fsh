#version 330
#extension GL_ARB_separate_shader_objects : enable
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(location = 0) out vec4 fragColor;

uniform sampler2D InSampler;uniform sampler2D SceneSampler;layout(std140)uniform TintData{vec4 Tint;};void main(){vec2 uv=gl_FragCoord.xy/OutSize;float a=texture(InSampler,uv).a*Tint.a;vec4 b=texture(SceneSampler,uv);fragColor=vec4(Tint.rgb*a+b.rgb*(1.0-a),a+b.a*(1.0-a));}