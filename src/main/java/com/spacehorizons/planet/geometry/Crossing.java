package com.spacehorizons.planet.geometry;

/**
 * Resultado de atravessar uma aresta: de onde, para onde e como girar o que tem direção. A matriz 2x2 leva um vetor do plano
 * da face de origem (x = leste, z = norte do quadro local) ao plano da face de destino, mantendo o MESMO vetor tangente no
 * corpo-fixo: é uma rotação, então olhar, velocidade e céu seguem contínuos (decisão D3 do plano do cubo-esfera).
 */
public record Crossing(int fromFace, int toFace, double x, double z, double m00, double m01, double m10, double m11) {

    /** Vetor de direção do plano de origem → o do plano de destino. out = {hx, hz}; pode ser o mesmo vetor da entrada. */
    public void rotate(double hx, double hz, double[] out) {
        double nx = m00 * hx + m01 * hz;
        double nz = m10 * hx + m11 * hz;
        out[0] = nx;
        out[1] = nz;
    }

    /**
     * Yaw do Minecraft (graus) do destino que mantém o olhar horizontal no corpo-fixo. O olhar horizontal do yaw é
     * (−sen yaw, cos yaw) em (x, z); o pitch não muda.
     */
    public float rotateYaw(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double[] h = {-Math.sin(yaw), Math.cos(yaw)};
        rotate(h[0], h[1], h);
        return (float) Math.toDegrees(Math.atan2(-h[0], h[1]));
    }

    /** Giro (graus, com sinal) que o destino aplica ao rumo: a diferença entre {@code rotateYaw(y)} e {@code y}, em (-180, 180]. */
    public double turnDegrees() {
        return Math.toDegrees(Math.atan2(m10, m00));
    }
}
