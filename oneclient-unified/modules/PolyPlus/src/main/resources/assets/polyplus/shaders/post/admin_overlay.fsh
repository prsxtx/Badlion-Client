#version 330
#extension GL_ARB_separate_shader_objects : enable
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(location = 0) out vec4 fragColor;

uniform sampler2D InSampler;uniform sampler2D SceneSampler;void main(){vec2 uv=gl_FragCoord.xy/OutSize;vec4 a=texture(InSampler,uv),b=texture(SceneSampler,uv);fragColor=vec4(a.rgb*a.a+b.rgb*(1.0-a.a),a.a+b.a*(1.0-a.a));}