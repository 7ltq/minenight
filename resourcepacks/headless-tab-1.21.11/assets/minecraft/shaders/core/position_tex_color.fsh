#version 330
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
uniform sampler2D Sampler0;
in vec2 texCoord0;
in vec4 vertexColor;
in float faceCandidate;
out vec4 fragColor;
void main() {
    ivec2 dims = textureSize(Sampler0, 0);
    bool skinSized = dims.x == 64 && dims.y == 64;
    if (skinSized && faceCandidate > 0.99999) {
        discard;
    }
    vec4 shaded = texture(Sampler0, texCoord0) * vertexColor;
    if (shaded.a == 0.0) discard;
    fragColor = shaded * ColorModulator;
}
