#version 150

// Draws a copy of the screen back in grey. The vertex alpha is how grey.
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec3 colour = texture(Sampler0, texCoord0).rgb;
    float grey = dot(colour, vec3(0.3, 0.59, 0.11));
    fragColor = vec4(mix(colour, vec3(grey), vertexColor.a), 1.0);
}
