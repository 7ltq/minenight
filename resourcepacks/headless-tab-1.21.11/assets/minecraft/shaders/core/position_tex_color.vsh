#version 330
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};
in vec3 Position;
in vec2 UV0;
in vec4 Color;
out vec2 texCoord0;
out vec4 vertexColor;
out float faceCandidate;

bool inFace(vec2 p, float x) {
    return p.x >= x - 0.00001 && p.x <= x + 0.12501
        && p.y >= 0.12499 && p.y <= 0.25001;
}
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    faceCandidate = (inFace(UV0, 0.125) || inFace(UV0, 0.625)) ? 1.0 : 0.0;
}
