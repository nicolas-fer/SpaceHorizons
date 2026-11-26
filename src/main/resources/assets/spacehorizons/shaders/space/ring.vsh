#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform BodyInfo {
    mat4 MvpMat;
    mat4 ModelMat;
    vec4 SunDirection;
    vec4 BodyParams;
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out vec3 localPos;
layout(location = 1) out vec3 worldRingPos;

void main() {
    gl_Position = MvpMat * vec4(Position, 1.0);
    localPos = Position;
    worldRingPos = (ModelMat * vec4(Position, 1.0)).xyz;
}
