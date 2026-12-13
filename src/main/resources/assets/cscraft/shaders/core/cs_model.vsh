#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord;
out vec4 vertexColor;
out vec3 viewPos;
out vec3 viewNormal;

void main() {
    vec4 mvPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * mvPos;

    texCoord = UV0;
    vertexColor = Color;
    viewPos = mvPos.xyz;

    vec3 transformedN = mat3(ModelViewMat) * Normal;
    float nLen = length(transformedN);
    viewNormal = (nLen > 0.0001) ? (transformedN / nLen) : vec3(0.0, 1.0, 0.0);
}