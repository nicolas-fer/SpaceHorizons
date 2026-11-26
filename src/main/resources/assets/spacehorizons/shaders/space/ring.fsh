#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform BodyInfo {
    mat4 MvpMat;
    mat4 ModelMat;
    vec4 SunDirection;
    vec4 BodyParams;
};

layout(location = 0) in vec3 localPos;
layout(location = 1) in vec3 worldRingPos;

layout(location = 0) out vec4 fragColor;

void main() {
    float r = length(localPos.xz);
    float innerR = BodyParams.y;
    float outerR = BodyParams.z;
    float planetR = BodyParams.w;

    float u = clamp((r - innerR) / max(outerR - innerR, 1.0), 0.0, 1.0);

    // Provisional procedural radial profile for Saturn's rings (C, B, Cassini, A)
    vec3 color = vec3(0.84, 0.77, 0.64);
    float alpha = 0.0;

    if (u < 0.28) {
        // C ring: faint and translucent
        alpha = mix(0.08, 0.22, u / 0.28);
        color = vec3(0.68, 0.62, 0.54);
    } else if (u < 0.68) {
        // B ring: brightest and most opaque
        float t = (u - 0.28) / 0.40;
        float bands = 0.88 + 0.12 * sin(t * 42.0) * cos(t * 17.0);
        alpha = mix(0.65, 0.90, bands);
        color = vec3(0.91, 0.84, 0.70) * (0.92 + 0.08 * sin(t * 29.0));
    } else if (u < 0.76) {
        // Cassini division: nearly transparent
        alpha = 0.04;
        color = vec3(0.45, 0.42, 0.38);
    } else {
        // A ring: medium opacity with Encke-like gap
        float t = (u - 0.76) / 0.24;
        float encke = 1.0 - smoothstep(0.0, 0.04, abs(t - 0.72));
        alpha = mix(0.42, 0.62, 0.5 + 0.5 * sin(t * 24.0)) * (1.0 - 0.85 * encke);
        color = vec3(0.82, 0.76, 0.65);
    }

    // Planet shadow on the rings: point behind Saturn along sun direction and within planet radius
    vec3 sun = normalize(SunDirection.xyz);
    vec3 center = (ModelMat * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    // x negativo é só dos autoteste: pinta o anel de magenta
    if (BodyParams.x < 0.0) {
        fragColor = vec4(1.0, 0.0, 1.0, 1.0);
        return;
    }
    vec3 rel = worldRingPos - center;
    float alongSun = dot(rel, sun);
    float shadow = 1.0;
    if (alongSun < 0.0) {
        vec3 perp = rel - alongSun * sun;
        float distFromAxis = length(perp);
        shadow = smoothstep(planetR * 0.96, planetR * 1.04, distFromAxis);
    }

    float light = mix(SunDirection.w, 1.0, shadow);
    fragColor = vec4(color * light, alpha * BodyParams.x);
}
