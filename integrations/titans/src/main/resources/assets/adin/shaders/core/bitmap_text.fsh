#version 330

uniform sampler2D Sampler0;
in vec2 texCoord;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    // Average the original high-resolution bitmap across the screen pixel footprint.
    vec2 stepX = dFdx(texCoord);
    vec2 stepY = dFdy(texCoord);
    vec4 sampleColor = vec4(0.0);
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            vec2 offset = (vec2(x, y) + 0.5) / 4.0 - 0.5;
            sampleColor += textureLod(Sampler0, texCoord + stepX * offset.x + stepY * offset.y, 0.0);
        }
    }
    fragColor = sampleColor / 16.0 * vertexColor;
    if (fragColor.a < 0.001) discard;
}
