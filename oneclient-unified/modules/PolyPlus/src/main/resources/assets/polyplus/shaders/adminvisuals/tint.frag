#version 330
in vec2 texCoord;out vec4 fragColor;uniform sampler2D InSampler;uniform vec4 Tint;
void main(){float a=texture(InSampler,texCoord).a;if(a<=0.0)discard;fragColor=vec4(Tint.rgb,min(a*2.0,1.0)*Tint.a);}
