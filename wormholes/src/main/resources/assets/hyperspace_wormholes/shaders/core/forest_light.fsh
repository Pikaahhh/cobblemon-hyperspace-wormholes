#version 150

#moj_import <fog.glsl>

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform int FogShape;

in vec4 vertexColor;
in vec3 offset;

out vec4 fragColor;

const float NEAR_IN = 1.5;
const float NEAR_OUT = 6.0;

void main() {
    float near = smoothstep(NEAR_IN, NEAR_OUT, length(offset));
    float fog = linear_fog_fade(fog_distance(offset, FogShape), FogStart, FogEnd);
    float alpha = vertexColor.a * near * fog;
    if (alpha <= 0.0) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, alpha) * ColorModulator;
}
