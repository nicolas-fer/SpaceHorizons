#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>

// Mesmo bloco do limb.fsh (o layout precisa ser idêntico nos dois estágios)
layout(std140) uniform AtmosphereInfo {
    vec4 PlanetParams; // x raio, y altitude da câmera, z espessura, w altitude base da atmosfera
    vec4 SunParams;    // xyz direção do sol (mundo, relativa à câmera), w intensidade já multiplicada pela visibilidade
    mat4 InvView;      // rotação da vista invertida (vista -> mundo relativo à câmera)
    vec4 CenterParams; // xyz centro do corpo relativo à câmera (eixos do mundo)
    vec4 ScatterParams; // rgb espalhamento relativo por canal, w profundidade óptica vertical (do planeta)
};

layout(location = 0) out vec3 rayDir;

void main() {
    // triângulo de tela cheia, como o core/screenquad do vanilla
    vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
    vec2 ndc = uv * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);

    // Direção do raio de cada pixel. A direção é linear em ndc (w constante para z fixo), então a
    // interpolação entre os 3 vértices é exata; z = 0.5 está dentro do frustum em qualquer convenção de profundidade.
    // ProjMat traz o balanço dos passos (FrameBob), que desloca o olho: o raio sai do olho, não da origem. O ponto de z = 0.5 fica a ~0,1 bloco do
    // olho, então um balanço de 0,05 bloco tiraria o raio do lugar em dezenas de graus. O olho é o ponto que vai a (0, 0, z, 0) no clip.
    mat4 invProj = inverse(ProjMat);
    vec4 viewPoint = invProj * vec4(ndc, 0.5, 1.0);
    vec4 eye = invProj * vec4(0.0, 0.0, 1.0, 0.0);
    rayDir = mat3(InvView) * (viewPoint.xyz / viewPoint.w - eye.xyz / eye.w);
}
