#version 330
#extension GL_ARB_separate_shader_objects : enable
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(location = 0) out vec4 fragColor;

uniform sampler2D InSampler;uniform sampler2D EntityDepthSampler;uniform sampler2D SceneDepthSampler;uniform sampler2D ImageSampler;uniform sampler2D SceneSampler;
layout(std140)uniform ChamsData{vec4 Mapping;vec4 Flags;};
void main(){vec2 uv=gl_FragCoord.xy/OutSize;vec4 c=texture(InSampler,uv),scene=texture(SceneSampler,uv);float a=texture(EntityDepthSampler,uv).r,b=texture(SceneDepthSampler,uv).r;bool visible=Flags.y>0.5?a>=b-0.00001:a<=b+0.00001;
vec2 imageUv=(gl_FragCoord.xy-Mapping.zw)/Mapping.xy;imageUv=Flags.x>0.5?fract(imageUv):clamp(imageUv,0.0,1.0);vec4 ink=visible?c:texture(ImageSampler,imageUv);ink.a*=c.a;fragColor=vec4(ink.rgb*ink.a+scene.rgb*(1.0-ink.a),ink.a+scene.a*(1.0-ink.a));}