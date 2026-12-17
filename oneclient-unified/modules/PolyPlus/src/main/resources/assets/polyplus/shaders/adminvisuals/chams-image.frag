#version 330
in vec2 texCoord;out vec4 fragColor;
uniform sampler2D entityColor;uniform sampler2D entityDepth;uniform sampler2D sceneDepth;uniform sampler2D image;
uniform vec4 imageMapping;uniform int repeatImage;uniform int reversedDepth;
void main(){vec4 c=texture(entityColor,texCoord);if(c.a<=0.0)discard;
float a=texture(entityDepth,texCoord).r;float b=texture(sceneDepth,texCoord).r;
bool visible=reversedDepth!=0?a>=b-0.00001:a<=b+0.00001;
vec2 uv=(gl_FragCoord.xy-imageMapping.zw)/imageMapping.xy;
if(repeatImage!=0)uv=fract(uv);else uv=clamp(uv,0.0,1.0);
fragColor=visible?c:texture(image,uv);fragColor.a*=c.a;}
