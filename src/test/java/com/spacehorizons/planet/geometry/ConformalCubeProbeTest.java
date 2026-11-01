package com.spacehorizons.planet.geometry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Mede o cubo conformal para a tabela do plano (decisão D2): escala (arco por bloco) em pontos da face e giro nas arestas.
 * Não é uma geometria do jogo: confere que o medidor resolve de fato a aplicação conforme (energia = área do quadrado imagem,
 * gradientes ortogonais e de mesma norma) e escreve a tabela no log do teste.
 */
class ConformalCubeProbeTest {
    private static final double QUARTER_PI = Math.PI / 4;
    private static final CubeGeometry CUBE = CubeGeometry.ofCircumference(16_384);

    @Test
    void measuresTheConformalCubeForTheTable() {
        ConformalCubeProbe probe = new ConformalCubeProbe(256);
        // 1. o medidor está certo: a energia de φ é a área do quadrado imagem (4) e (φ, ψ) é conforme
        assertEquals(4.0, probe.energy(), 0.12, "energia de Dirichlet");
        double[] c = new double[2];
        for (double[] p : new double[][] {{0.1, 0.2}, {0.3, -0.25}, {-0.5, 0.4}, {0.6, 0.1}, {0.2, 0.6}}) {
            probe.conformality(p[0], p[1], c);
            assertEquals(1.0, c[0], 0.03, "|∇φ| = |∇ψ| em " + p[0] + ", " + p[1]);
            assertEquals(0.0, c[1], 0.04, "∇φ ⟂ ∇ψ em " + p[0] + ", " + p[1]);
        }

        StringBuilder log = new StringBuilder("\n[CONFORMAL] escala (arco por bloco; 1 = o bloco vale um bloco de arco)\n");
        double center = probe.scale(0, 0);
        double axisMid = probe.scale(QUARTER_PI / 2, 0);
        double edgeMid = probe.scale(QUARTER_PI * 0.999, 0);
        double diagMid = probe.scale(QUARTER_PI / 2, QUARTER_PI / 2);
        log.append(String.format("  centro                %.3f%n  meio de um eixo       %.3f%n  meio da aresta        %.3f%n  meio da diagonal      %.3f%n",
                center, axisMid, edgeMid, diagMid));
        double previous = Double.MAX_VALUE;
        for (double k : new double[] {0.5, 0.25, 0.1, 0.05}) {
            double a = QUARTER_PI * (1.0 - k);
            double[] corner = {1 / Math.sqrt(3), 1 / Math.sqrt(3), 1 / Math.sqrt(3)};
            double[] d = new double[3];
            CUBE.toDirectionOnFace(0, CUBE.radius() * a, CUBE.radius() * a, d);
            double arcBlocks = Math.acos(Math.min(1.0, d[0] * corner[0] + d[1] * corner[1] + d[2] * corner[2])) * CUBE.radius();
            double s = probe.scale(a, a);
            log.append(String.format("  diagonal a %.0f blocos do canto (cubetest): %.3f%n", arcBlocks, s));
            assertTrue(s < previous, "a escala encolhe rumo ao canto");
            previous = s;
        }
        // 2. o giro: o eixo u conformal em cada lado de uma aresta do cinturão (faces 0 e 1) e o ângulo entre os dois
        double worst = 0;
        double[] vA = new double[2];
        double[] vB = new double[2];
        double[] jA = new double[6];
        double[] jB = new double[6];
        log.append("  giro entre as grades das duas faces numa aresta do cinturão (graus):\n");
        for (double t : new double[] {0.0, 0.25, 0.5, 0.75, 0.9}) {
            double beta = t * QUARTER_PI;
            probe.uDirection(QUARTER_PI, beta, vA);
            probe.uDirection(-QUARTER_PI, beta, vB);
            double[] tA = tangent(0, QUARTER_PI, beta, vA, jA);
            double[] tB = tangent(1, -QUARTER_PI, beta, vB, jB);
            double angle = CubeGeometryTest.angleDegrees(tA, tB);
            worst = Math.max(worst, angle);
            log.append(String.format("    t = %3.0f%%: %.2f%n", t * 100, angle));
        }
        // sem giro: os dois eixos u são o mesmo vetor (±1°, a resolução da malha)
        assertTrue(worst < 1.0, "giro conformal na aresta: " + worst);
        log.append(String.format("  (equiangular: curva 0, 16, 32, 47, 60 graus e giro de yaw 0, 9, 18, 25, 30 graus em t = 0, 25, 50, 75, 100%%)%n"));
        System.out.println(log);

        // o conformal é maior que 1 no meio e cai a zero nos cantos: lente que amplia o terreno
        assertTrue(center > 1.0, "escala no centro: " + center);
        assertTrue(previous < 0.55 * center, "escala perto do canto: " + previous);
    }

    /** Vetor tangente (corpo-fixo) do eixo u conformal, a partir do vetor na carta gnomônica (vx, vy). */
    private static double[] tangent(int face, double alpha, double beta, double[] v, double[] j) {
        double r = CUBE.radius();
        double x = CUBE.centerX(face) + alpha * r;
        double z = CUBE.centerZ(face) + beta * r;
        CUBE.jacobianOnFace(face, x, z, j);
        double gx = Math.tan(alpha);
        // x = tan(α), u = R·α: dP/dx = (dP/du) · R / (1 + x²); y = tan(β): dP/dy = (dP/dv) · R / (1 + y²)
        double gy = Math.tan(beta);
        double fx = r / (1 + gx * gx);
        double fy = r / (1 + gy * gy);
        return new double[] {v[0] * j[0] * fx + v[1] * j[3] * fy, v[0] * j[1] * fx + v[1] * j[4] * fy, v[0] * j[2] * fx + v[1] * j[5] * fy};
    }
}
