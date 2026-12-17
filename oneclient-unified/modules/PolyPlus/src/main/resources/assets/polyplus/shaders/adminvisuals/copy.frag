#version 330
in vec2 texCoord;out vec4 fragColor;uniform sampler2D InSampler;
void main(){fragColor=texture(InSampler,texCoord);if(fragColor.a<=0.0)discard;}
