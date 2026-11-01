package com.spacehorizons.planet.geometry;

/**
 * Como as coordenadas (x, z) de bloco de uma dimensão-planeta viram pontos da esfera. Há duas formas: o cilindro de hoje
 * ({@link CylinderGeometry}: x dá a volta, z é a latitude) e o cubo-esfera ({@link CubeGeometry}: seis faces quadradas separadas
 * por lacunas, com teletransporte nas arestas). Nenhum chamador deve testar o tipo concreto: tudo passa por esta interface.
 *
 * Convenções (as do {@code SpaceFrame}): corpo-fixo com origem no centro, longitude 0 em +X, norte em +Y, leste em +Z. No plano
 * da dimensão, +x é o leste local e +z o norte local. Java puro, sem estado mutável, thread-safe; os vetores de saída são
 * passados pelo chamador para não alocar por coluna.
 */
public interface PlanetGeometry {
    /** Raio do corpo em blocos (a mesma grandeza de {@code PlanetDefinition.radius()}). */
    double radius();

    /** Número de faces: 1 no cilindro, 6 no cubo. */
    int faceCount();

    /** Índice da face que contém o ponto do plano (a célula de centro mais próximo, em norma do máximo). */
    int faceOf(double x, double z);

    /** Direção unitária no corpo-fixo do ponto (x, z), mesmo na zona fantasma. out = {dx, dy, dz}. */
    void toDirection(double x, double z, double[] out);

    /**
     * Ponto do plano de uma direção do corpo-fixo, na face à qual ela pertence (no cubo, a de maior componente; empate:
     * a de menor índice). out = {face, x, z}.
     */
    void fromDirection(double dx, double dy, double dz, double[] out);

    /**
     * Ponto do plano da direção na carta de uma face dada, mesmo que a direção esteja fora dela (zona fantasma): é o inverso de
     * {@link #toDirection} para pontos daquela face. out = {x, z}.
     */
    void projectOnFace(int face, double dx, double dy, double dz, double[] out);

    /**
     * Derivada da direção por bloco: out[0..2] = d(dir)/dx, out[3..5] = d(dir)/dz (comprimento de arco por bloco, em unidades do
     * raio: 1 onde um bloco vale um bloco de arco).
     */
    void jacobian(double x, double z, double[] out);

    /**
     * Quadro ortonormal local, o mais próximo da grade (fatoração polar do Jacobiano): out[0..2] = leste, out[3..5] = cima
     * (a própria direção), out[6..8] = norte, no corpo-fixo. Contínuo dentro de uma face.
     */
    void frame(double x, double z, double[] out);

    /** Leva um ponto qualquer do plano ao ponto canônico da mesma direção da esfera. out = {x, z}. */
    void normalize(double x, double z, double[] out);

    /**
     * Distância (blocos) até a emenda mais próxima: positiva dentro da face, zero na aresta, negativa na zona fantasma.
     * No cilindro, a distância até a costura em x.
     */
    double edgeDistance(double x, double z);

    /** O ponto está na zona fantasma (além da aresta da própria face)? */
    boolean isGhost(double x, double z);

    /**
     * Destino do ponto que passou da aresta, ou {@code null} se ele ainda está dentro da face. O destino é o mesmo ponto da
     * esfera na face vizinha, empurrado para pelo menos {@link CubeGeometry#MIN_INSET} bloco para dentro.
     */
    Crossing crossing(double x, double z);
}
