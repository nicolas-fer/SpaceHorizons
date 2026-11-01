package com.spacehorizons.planet.geometry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * F0 do plano do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}): a matemática pura das seis faces, sem o jogo. Confere os
 * tamanhos da tabela 1.1, a ida e volta (x, z) ↔ direção, a continuidade nas 12 arestas e nos 8 cantos, o Jacobiano, a
 * distorção da tabela 1.2, o giro das travessias da tabela 1.3, a transição involutiva e o percurso fechado em volta de um canto.
 */
class CubeGeometryTest {
    private static final String[] NAMES = {"Terra", "Lua", "Marte", "Vênus", "Mercúrio", "Io", "Europa", "Ganimedes", "Calisto", "Ceres"};
    /** Circunferência ajustada (múltiplo de 64) da tabela 1.1. */
    private static final int[] CIRCUMFERENCE = {655_360, 163_840, 348_160, 622_528, 250_944, 187_392, 160_576, 270_976, 247_936, 48_320};
    private static final int[] SIDE = {163_840, 40_960, 87_040, 155_632, 62_736, 46_848, 40_144, 67_744, 61_984, 12_080};
    private static final int[] GHOST_HALF = {8_192, 5_120, 8_192, 8_192, 7_840, 5_856, 5_008, 8_192, 7_744, 1_504};
    private static final long[] WIDTH = {704_512, 194_560, 397_312, 671_680, 297_984, 222_528, 190_624, 320_128, 294_400, 57_344};
    private static final long[] HEIGHT = {524_288, 143_360, 293_888, 499_664, 219_568, 163_968, 140_464, 236_000, 216_928, 42_256};

    private static final CubeGeometry TEST = CubeGeometry.ofCircumference(16_384);

    // ---------------------------------------------------------------------------------------------------- tabela 1.1

    @Test
    void sizesMatchTable11() {
        for (int i = 0; i < NAMES.length; i++) {
            CubeGeometry cube = CubeGeometry.ofCircumference(CIRCUMFERENCE[i]);
            String name = NAMES[i];
            assertEquals(SIDE[i], cube.faceSize(), name + " S");
            assertEquals(0, cube.faceSize() % 16, name + ": S múltiplo de 16");
            assertEquals(0, CIRCUMFERENCE[i] % 64, name + ": C múltiplo de 64");
            assertEquals(GHOST_HALF[i], cube.ghostHalf(), name + " Gh");
            assertEquals(2 * GHOST_HALF[i], cube.gap(), name + " G");
            assertEquals(WIDTH[i], cube.planeWidth(), name + " largura do plano");
            assertEquals(HEIGHT[i], cube.planeHeight(), name + " altura do plano");
            // o raio é o de hoje: R = C / 2π
            assertEquals(CIRCUMFERENCE[i] / (2.0 * Math.PI), cube.radius(), 1e-9 * cube.radius(), name + " R");
            assertTrue(cube.planeWidth() < 29_999_984L, name + " cabe no limite do mundo");
        }
    }

    @Test
    void testBodyMatchesPlan() {
        assertEquals(4_096, TEST.faceSize());
        assertEquals(1_024, TEST.ghostHalf());
        assertEquals(2_048, TEST.gap());
        assertEquals(6_144, TEST.pitch());
        assertEquals(2_608.0, TEST.radius(), 0.5);
    }

    @Test
    void rejectsSizesThatDoNotAlignToChunks() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> CubeGeometry.ofCircumference(16_400));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new CubeGeometry(4_100, 1_024));
    }

    @Test
    void faceCentersFollowTheLayout() {
        int p = TEST.pitch();
        double[][] expected = {{0, 0}, {p, 0}, {2.0 * p, 0}, {-p, 0}, {0, p}, {0, -p}};
        for (int f = 0; f < 6; f++) {
            assertEquals(expected[f][0], TEST.centerX(f), 0, "x da face " + f);
            assertEquals(expected[f][1], TEST.centerZ(f), 0, "z da face " + f);
            assertEquals(f, TEST.faceOf(expected[f][0] + 10, expected[f][1] - 10));
        }
        // as direções dos centros são os eixos
        double[] d = new double[3];
        TEST.toDirection(0, 0, d);
        assertArrayClose(new double[] {1, 0, 0}, d, 1e-15);
        TEST.toDirection(TEST.centerX(4), TEST.centerZ(4), d);
        assertArrayClose(new double[] {0, 1, 0}, d, 1e-15);
        TEST.toDirection(TEST.centerX(5), TEST.centerZ(5), d);
        assertArrayClose(new double[] {0, -1, 0}, d, 1e-15);
    }

    // ---------------------------------------------------------------------------------------------- ida e volta

    @Test
    void roundTripIsExactInEveryBodyIncludingTheGhostZone() {
        Random random = new Random(20261031L);
        double[] dir = new double[3];
        double[] back = new double[3];
        double[] plane = new double[2];
        for (int i = 0; i < NAMES.length; i++) {
            CubeGeometry cube = CubeGeometry.ofCircumference(CIRCUMFERENCE[i]);
            double extent = cube.faceSize() / 2.0 + cube.ghostHalf();
            double worst = 0;
            double worstGhost = 0;
            double worstNormalized = 0;
            for (int k = 0; k < 1_000_000; k++) {
                int f = random.nextInt(6);
                double u = (random.nextDouble() * 2 - 1) * extent;
                double v = (random.nextDouble() * 2 - 1) * extent;
                double x = cube.centerX(f) + u;
                double z = cube.centerZ(f) + v;
                cube.toDirection(x, z, dir);
                boolean ghost = Math.max(Math.abs(u), Math.abs(v)) > cube.faceSize() / 2.0;
                // na carta da própria face a ida e volta é exata, dentro ou fora da aresta
                cube.projectOnFace(f, dir[0], dir[1], dir[2], plane);
                double error = Math.hypot(plane[0] - x, plane[1] - z);
                worstGhost = Math.max(worstGhost, ghost ? error : 0);
                worst = Math.max(worst, ghost ? 0 : error);
                // na carta canônica (a face da direção): dentro da face é o mesmo ponto; na zona fantasma é o ponto vizinho
                cube.fromDirection(dir[0], dir[1], dir[2], back);
                int g = (int) back[0];
                if (!ghost) {
                    assertEquals(f, g, NAMES[i] + " face de (" + x + ", " + z + ")");
                    worstNormalized = Math.max(worstNormalized, Math.hypot(back[1] - x, back[2] - z));
                } else {
                    double[] again = new double[3];
                    cube.toDirectionOnFace(g, back[1], back[2], again);
                    assertArrayClose(dir, again, 1e-9);
                }
                assertTrue(error <= 1e-3, NAMES[i] + " erro " + error + " em (" + x + ", " + z + ")");
            }
            System.out.printf(java.util.Locale.ROOT, "[F0] ida e volta %s: pior erro dentro da face %.2e bloco, na zona fantasma %.2e bloco (1e6 pontos)%n",
                    NAMES[i], Math.max(worst, worstNormalized), worstGhost);
            assertTrue(worst <= 1e-3, NAMES[i] + " ida e volta dentro da face: " + worst);
            assertTrue(worstGhost <= 1e-3, NAMES[i] + " ida e volta na zona fantasma: " + worstGhost);
            assertTrue(worstNormalized <= 1e-3, NAMES[i] + " fromDirection dentro da face: " + worstNormalized);
        }
    }

    @Test
    void normalizeSendsGhostPointsToTheRealFaceAndKeepsTheInteriorFixed() {
        Random random = new Random(5);
        double[] out = new double[2];
        double[] dirA = new double[3];
        double[] dirB = new double[3];
        for (int k = 0; k < 20_000; k++) {
            int f = random.nextInt(6);
            double extent = TEST.faceSize() / 2.0 + TEST.ghostHalf();
            double x = TEST.centerX(f) + (random.nextDouble() * 2 - 1) * extent;
            double z = TEST.centerZ(f) + (random.nextDouble() * 2 - 1) * extent;
            TEST.normalize(x, z, out);
            TEST.toDirection(x, z, dirA);
            TEST.toDirection(out[0], out[1], dirB);
            assertArrayClose(dirA, dirB, 1e-9);
            assertTrue(!TEST.isGhost(out[0], out[1]) || TEST.edgeDistance(out[0], out[1]) > -1e-6);
            if (!TEST.isGhost(x, z)) {
                assertEquals(x, out[0], 1e-6);
                assertEquals(z, out[1], 1e-6);
            }
        }
    }

    // ------------------------------------------------------------------------------------- arestas e cantos

    /** As 12 arestas: pares de faces com eixos perpendiculares. */
    private static List<int[]> edges() {
        List<int[]> list = new ArrayList<>();
        for (int a = 0; a < 6; a++) {
            for (int b = a + 1; b < 6; b++) {
                double[] pa = CubeGeometry.axisOf(a);
                double[] pb = CubeGeometry.axisOf(b);
                if (Math.abs(pa[0] * pb[0] + pa[1] * pb[1] + pa[2] * pb[2]) < 1e-12) {
                    list.add(new int[] {a, b});
                }
            }
        }
        return list;
    }

    @Test
    void thereAreTwelveEdges() {
        assertEquals(12, edges().size());
    }

    @Test
    void bothSidesOfEveryEdgeGiveTheSameDirection() {
        double[] dir = new double[3];
        double[] pa = new double[2];
        double[] pb = new double[2];
        double[] da = new double[3];
        double[] db = new double[3];
        for (CubeGeometry cube : new CubeGeometry[] {TEST, CubeGeometry.ofCircumference(655_360)}) {
            for (int[] e : edges()) {
                double[] a = CubeGeometry.axisOf(e[0]);
                double[] b = CubeGeometry.axisOf(e[1]);
                double[] c = {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
                for (int k = 0; k <= 200; k++) {
                    double t = -1.0 + 2.0 * k / 200.0;
                    double nx = a[0] + b[0] + t * c[0];
                    double ny = a[1] + b[1] + t * c[1];
                    double nz = a[2] + b[2] + t * c[2];
                    double n = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    dir[0] = nx / n;
                    dir[1] = ny / n;
                    dir[2] = nz / n;
                    cube.projectOnFace(e[0], dir[0], dir[1], dir[2], pa);
                    cube.projectOnFace(e[1], dir[0], dir[1], dir[2], pb);
                    // o ponto está na aresta das duas faces
                    assertEquals(0.0, edgeDistanceOn(cube, e[0], pa), 1e-6, "aresta " + e[0] + "/" + e[1] + " t=" + t);
                    assertEquals(0.0, edgeDistanceOn(cube, e[1], pb), 1e-6, "aresta " + e[1] + "/" + e[0] + " t=" + t);
                    cube.toDirectionOnFace(e[0], pa[0], pa[1], da);
                    cube.toDirectionOnFace(e[1], pb[0], pb[1], db);
                    assertArrayClose(da, db, 1e-12);
                    assertArrayClose(dir, da, 1e-12);
                }
            }
        }
    }

    @Test
    void allThreeFacesOfEveryCornerGiveTheSameDirection() {
        double[] pa = new double[2];
        double[] da = new double[3];
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    double n = Math.sqrt(3.0);
                    double[] dir = {sx / n, sy / n, sz / n};
                    int seen = 0;
                    for (int f = 0; f < 6; f++) {
                        double[] axis = CubeGeometry.axisOf(f);
                        if (axis[0] * dir[0] + axis[1] * dir[1] + axis[2] * dir[2] < 0.5) {
                            continue;
                        }
                        seen++;
                        TEST.projectOnFace(f, dir[0], dir[1], dir[2], pa);
                        double u = pa[0] - TEST.centerX(f);
                        double v = pa[1] - TEST.centerZ(f);
                        assertEquals(TEST.faceSize() / 2.0, Math.abs(u), 1e-6, "canto " + sx + sy + sz + " face " + f + " u");
                        assertEquals(TEST.faceSize() / 2.0, Math.abs(v), 1e-6, "canto " + sx + sy + sz + " face " + f + " v");
                        TEST.toDirectionOnFace(f, pa[0], pa[1], da);
                        assertArrayClose(dir, da, 1e-12);
                    }
                    assertEquals(3, seen, "três faces por canto");
                }
            }
        }
    }

    @Test
    void edgeDistanceIsPositiveInsideZeroOnTheEdgeAndNegativeInTheGhostZone() {
        int f = 0;
        double half = TEST.faceSize() / 2.0;
        assertEquals(half, TEST.edgeDistance(0, 0), 1e-12);
        assertEquals(0.0, TEST.edgeDistance(half, 100), 1e-12);
        assertEquals(-10.0, TEST.edgeDistance(half + 10, 100), 1e-12);
        assertTrue(TEST.isGhost(half + 0.001, 0));
        assertTrue(!TEST.isGhost(half - 0.001, 0));
        assertTrue(TEST.isGhost(0, -half - 5));
        assertEquals(f, TEST.faceOf(half + 500, 0), "a zona fantasma ainda é da face 0");
        assertEquals(1, TEST.faceOf(TEST.pitch() - half - 500, 0), "e a metade vizinha da lacuna é da face 1");
    }

    // ------------------------------------------------------------------------------------------- Jacobiano

    @Test
    void numericJacobianEqualsAnalyticOne() {
        Random random = new Random(11);
        double[] j = new double[6];
        double[] p = new double[3];
        double[] m = new double[3];
        for (CubeGeometry cube : new CubeGeometry[] {TEST, CubeGeometry.ofCircumference(655_360)}) {
            double h = 0.05;
            double extent = cube.faceSize() / 2.0 + cube.ghostHalf() * 0.9;
            for (int k = 0; k < 5_000; k++) {
                int f = random.nextInt(6);
                double x = cube.centerX(f) + (random.nextDouble() * 2 - 1) * extent;
                double z = cube.centerZ(f) + (random.nextDouble() * 2 - 1) * extent;
                cube.jacobian(x, z, j);
                double r = cube.radius();
                cube.toDirectionOnFace(f, x + h, z, p);
                cube.toDirectionOnFace(f, x - h, z, m);
                for (int i = 0; i < 3; i++) {
                    assertEquals((p[i] - m[i]) / (2 * h) * r, j[i] * r, 1e-6, "dx " + i);
                }
                cube.toDirectionOnFace(f, x, z + h, p);
                cube.toDirectionOnFace(f, x, z - h, m);
                for (int i = 0; i < 3; i++) {
                    assertEquals((p[i] - m[i]) / (2 * h) * r, j[3 + i] * r, 1e-6, "dz " + i);
                }
            }
        }
    }

    @Test
    void frameIsOrthonormalRightHandedAndPointsUp() {
        Random random = new Random(3);
        double[] q = new double[9];
        double[] dir = new double[3];
        for (int k = 0; k < 20_000; k++) {
            int f = random.nextInt(6);
            double extent = TEST.faceSize() / 2.0 + TEST.ghostHalf();
            double x = TEST.centerX(f) + (random.nextDouble() * 2 - 1) * extent;
            double z = TEST.centerZ(f) + (random.nextDouble() * 2 - 1) * extent;
            TEST.frame(x, z, q);
            TEST.toDirection(x, z, dir);
            double[] e = {q[0], q[1], q[2]};
            double[] up = {q[3], q[4], q[5]};
            double[] n = {q[6], q[7], q[8]};
            assertEquals(1.0, norm(e), 1e-12);
            assertEquals(1.0, norm(n), 1e-12);
            assertEquals(0.0, dot(e, n), 1e-12);
            assertEquals(0.0, dot(e, up), 1e-12);
            assertEquals(0.0, dot(n, up), 1e-12);
            assertArrayClose(dir, up, 1e-12);
            // leste × cima = norte (a mesma orientação do SpaceFrame)
            assertArrayClose(n, cross(e, up), 1e-9);
        }
    }

    // ------------------------------------------------------------------------------------------- tabela 1.2

    private record Scale(double u, double v, double angle, double area) {
    }

    private static Scale scaleAt(CubeGeometry cube, int face, double alpha, double beta) {
        double r = cube.radius();
        double[] j = new double[6];
        cube.jacobianOnFace(face, cube.centerX(face) + alpha * r, cube.centerZ(face) + beta * r, j);
        double[] a = {j[0] * r, j[1] * r, j[2] * r};
        double[] b = {j[3] * r, j[4] * r, j[5] * r};
        double angle = Math.toDegrees(Math.acos(dot(a, b) / (norm(a) * norm(b))));
        return new Scale(norm(a), norm(b), angle, norm(cross(a, b)));
    }

    @Test
    void distortionTable12() {
        double q = Math.PI / 4;
        Scale center = scaleAt(TEST, 0, 0, 0);
        assertScale(center, 1.000, 1.000, 90.0, 1.000);
        assertScale(scaleAt(TEST, 0, q / 2, 0), 1.000, 0.924, 90.0, 0.924);
        assertScale(scaleAt(TEST, 0, q / 2, q / 2), 0.944, 0.944, 98.4, 0.882);
        assertScale(scaleAt(TEST, 0, q, 0), 1.000, 0.707, 90.0, 0.707);
        assertScale(scaleAt(TEST, 0, q, q), 0.943, 0.943, 120.0, 0.770);
    }

    private static void assertScale(Scale s, double u, double v, double angle, double area) {
        assertEquals(u, s.u(), 0.005, "escala ao longo de u");
        assertEquals(v, s.v(), 0.005, "escala ao longo de v");
        assertEquals(angle, s.angle(), 0.1, "ângulo da grade");
        assertEquals(area, s.area(), 0.005, "fator de área");
    }

    @Test
    void faceAverageAndRatioOfAreaMatchPlan() {
        int n = 1_000;
        double q = Math.PI / 4;
        double sum = 0;
        double min = Double.MAX_VALUE;
        double max = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double alpha = -q + (i + 0.5) / n * 2 * q;
                double beta = -q + (j + 0.5) / n * 2 * q;
                double area = scaleAt(TEST, 0, alpha, beta).area();
                sum += area;
                min = Math.min(min, area);
                max = Math.max(max, area);
            }
        }
        // a área da esfera inteira dividida pela do cubo planificado: (4π/6) / (π/2)² = 0,8488
        System.out.printf(java.util.Locale.ROOT, "[F0] área: média %.4f, razão máxima/mínima %.3f%n", sum / ((double) n * n), max / min);
        assertEquals(0.8488, sum / ((double) n * n), 0.0005);
        assertEquals(1.413, max / min, 0.005);
    }

    // ------------------------------------------------------------------------------------------- tabela 1.3

    /** Ponto da aresta entre as faces 0 e 1 a t (fração da meia-aresta a partir do meio): na carta da face 0 e na da face 1. */
    private static double[][] beltEdgePoint(CubeGeometry cube, double t) {
        double ny = Math.tan(t * Math.PI / 4);
        double n = Math.sqrt(2.0 + ny * ny);
        double[] dir = {1 / n, ny / n, 1 / n};
        double[] a = new double[2];
        double[] b = new double[2];
        cube.projectOnFace(0, dir[0], dir[1], dir[2], a);
        cube.projectOnFace(1, dir[0], dir[1], dir[2], b);
        return new double[][] {a, b};
    }

    @Test
    void crossingTable13() {
        double[] t = {0.0, 0.25, 0.5, 0.75, 1.0};
        double[] curve = {0, 16, 32, 47, 60};
        double[] turn = {0, 9, 18, 25, 30};
        double[] shift = {0, 7, 14, 21, 30};
        double[] j0 = new double[6];
        double[] j1 = new double[6];
        for (int i = 0; i < t.length; i++) {
            double[][] p = beltEdgePoint(TEST, t[i]);
            TEST.jacobianOnFace(0, p[0][0], p[0][1], j0);
            TEST.jacobianOnFace(1, p[1][0], p[1][1], j1);
            double[] gridA = {j0[0], j0[1], j0[2]};
            double[] gridB = {j1[0], j1[1], j1[2]};
            double measuredCurve = angleDegrees(gridA, gridB);
            Crossing exact = TEST.transition(0, 1, p[0][0], p[0][1], 0.0);
            double measuredTurn = Math.abs(exact.turnDegrees());
            // deslocamento "verdadeiro" do terreno distante: o rumo da grade antes e depois, com o olhar girado pela travessia
            double[] hB = new double[2];
            exact.rotate(1.0, 0.0, hB);
            double[] gB = {hB[0] * j1[0] + hB[1] * j1[3], hB[0] * j1[1] + hB[1] * j1[4], hB[0] * j1[2] + hB[1] * j1[5]};
            System.out.printf(java.util.Locale.ROOT, "[F0] aresta t=%3.0f%%: rumo da grade do terreno distante muda %.2f graus de verdade%n",
                    t[i] * 100, angleDegrees(gridA, gB));
            System.out.printf(java.util.Locale.ROOT, "[F0] aresta t=%3.0f%%: curva da grade %.2f (plano %.0f), giro de yaw %.2f (plano %.0f), deslocamento %.2f (plano %.0f)%n",
                    t[i] * 100, measuredCurve, curve[i], measuredTurn, turn[i], measuredCurve - measuredTurn, shift[i]);
            assertEquals(curve[i], measuredCurve, 0.8, "curva da grade em t=" + t[i]);
            assertEquals(turn[i], measuredTurn, 0.5, "giro de yaw em t=" + t[i]);
            assertEquals(shift[i], measuredCurve - measuredTurn, 0.5, "deslocamento do terreno distante em t=" + t[i]);
        }
    }

    @Test
    void crossingReturnedByTheGameMatchesTheExactTransition() {
        for (double t : new double[] {0.0, 0.25, 0.5, 0.75, 0.95}) {
            double[][] p = beltEdgePoint(TEST, t);
            // 3 blocos além da aresta, na carta da face 0
            double x = p[0][0] + 3.0;
            double z = p[0][1];
            Crossing game = TEST.crossing(x, z);
            assertNotNull(game, "t=" + t);
            assertEquals(0, game.fromFace());
            assertEquals(1, game.toFace());
            Crossing exact = TEST.transition(0, 1, x, z, 0.0);
            assertEquals(exact.x(), game.x(), 1e-9);
            assertEquals(exact.z(), game.z(), 1e-9);
            assertEquals(exact.turnDegrees(), game.turnDegrees(), 1e-9);
            assertTrue(TEST.edgeDistance(game.x(), game.z()) >= CubeGeometry.MIN_INSET - 1e-9);
        }
        assertNull(TEST.crossing(0, 0));
        assertNull(TEST.crossing(TEST.faceSize() / 2.0 - 0.01, 10));
    }

    @Test
    void crossingPushesTheDestinationInsideByAtLeastTheHysteresis() {
        double half = TEST.faceSize() / 2.0;
        Crossing c = TEST.crossing(half + 0.01, 100);
        assertNotNull(c);
        assertTrue(TEST.edgeDistance(c.x(), c.z()) >= CubeGeometry.MIN_INSET - 1e-9);
        assertNull(TEST.crossing(c.x(), c.z()), "o destino não cruza de volta no tick seguinte");
    }

    @Test
    void transitionIsAnInvolutionOnPositionAndYaw() {
        Random random = new Random(77);
        int checked = 0;
        for (int[] e : edges()) {
            for (int k = 0; k < 400; k++) {
                int from = random.nextBoolean() ? e[0] : e[1];
                int to = from == e[0] ? e[1] : e[0];
                // um ponto da carta de `from` perto da aresta com `to`, dentro ou fora (até a zona fantasma)
                double[] dir = new double[3];
                double alongEdge = (random.nextDouble() * 2 - 1) * 0.95 * Math.PI / 4;
                double across = (random.nextDouble() * 2 - 1) * 0.2;
                double[] ax = CubeGeometry.axisOf(from);
                double[] bx = CubeGeometry.axisOf(to);
                double[] c = cross(ax, bx);
                // ponto da aresta + deslocamento perpendicular (ao longo de `bx` visto de `from`)
                double[] edge = {ax[0] + bx[0] + Math.tan(alongEdge) * c[0], ax[1] + bx[1] + Math.tan(alongEdge) * c[1],
                    ax[2] + bx[2] + Math.tan(alongEdge) * c[2]};
                double en = norm(edge);
                double[] pointOnEdge = {edge[0] / en, edge[1] / en, edge[2] / en};
                // gira o ponto da aresta em volta do eixo da aresta (c) pelo ângulo `across` para os dois lados
                double[] moved = rotate(pointOnEdge, c, across);
                dir = moved;
                double[] plane = new double[2];
                TEST.projectOnFace(from, dir[0], dir[1], dir[2], plane);
                if (Math.max(Math.abs(plane[0] - TEST.centerX(from)), Math.abs(plane[1] - TEST.centerZ(from)))
                        > TEST.faceSize() / 2.0 + TEST.ghostHalf()) {
                    continue;
                }
                double yaw = random.nextDouble() * 360 - 180;
                Crossing there = TEST.transition(from, to, plane[0], plane[1], 0.0);
                float yawThere = there.rotateYaw((float) yaw);
                Crossing back = TEST.transition(to, from, there.x(), there.z(), 0.0);
                float yawBack = back.rotateYaw(yawThere);
                assertEquals(plane[0], back.x(), 0.01, "x de ida e volta");
                assertEquals(plane[1], back.z(), 0.01, "z de ida e volta");
                assertEquals(0.0, angleDifference(yaw, yawBack), 0.1, "yaw de ida e volta");
                checked++;
            }
        }
        assertTrue(checked > 3_000, "amostras suficientes: " + checked);
    }

    @Test
    void crossingKeepsTheBodyFixedLookVector() {
        // o olhar horizontal do yaw (-sen, cos) em (leste, norte) tem de dar o mesmo vetor no corpo-fixo antes e depois
        Random random = new Random(99);
        double half = TEST.faceSize() / 2.0;
        double[] qa = new double[9];
        double[] qb = new double[9];
        for (int k = 0; k < 4_000; k++) {
            int f = random.nextInt(6);
            int side = random.nextInt(4);
            double along = (random.nextDouble() * 2 - 1) * (half - 5);
            double beyond = half + 0.2 + random.nextDouble() * 20;
            double u = side == 0 ? beyond : side == 1 ? -beyond : along;
            double v = side == 2 ? beyond : side == 3 ? -beyond : along;
            double x = TEST.centerX(f) + u;
            double z = TEST.centerZ(f) + v;
            Crossing c = TEST.crossing(x, z);
            assertNotNull(c, "(" + u + ", " + v + ") na face " + f);
            double yaw = random.nextDouble() * 360 - 180;
            double rad = Math.toRadians(yaw);
            double hx = -Math.sin(rad);
            double hz = Math.cos(rad);
            TEST.frameOnFace(f, x, z, qa);
            TEST.frame(c.x(), c.z(), qb);
            double[] before = new double[3];
            double[] after = new double[3];
            double[] h2 = new double[2];
            c.rotate(hx, hz, h2);
            for (int i = 0; i < 3; i++) {
                before[i] = hx * qa[i] + hz * qa[6 + i];
                after[i] = h2[0] * qb[i] + h2[1] * qb[6 + i];
            }
            assertTrue(angleDegrees(before, after) < 0.01, "olhar no corpo-fixo: " + angleDegrees(before, after));
            assertEquals(0.0, angleDifference(yaw, Math.toDegrees(Math.atan2(-h2[0], h2[1])) - c.turnDegrees()), 1e-6);
        }
    }

    // ----------------------------------------------------------------------- percurso fechado em volta do canto

    @Test
    void closedWalkAroundEveryCornerReturnsToTheStart() {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    for (int direction = -1; direction <= 1; direction += 2) {
                        walkAroundCorner(TEST, new double[] {sx, sy, sz}, direction, 200.0);
                    }
                }
            }
        }
        walkAroundCorner(CubeGeometry.ofCircumference(163_840), new double[] {1, 1, 1}, 1, 600.0);
    }

    /**
     * Um andarilho no plano: a cada passo anda 0,25 bloco para onde o círculo de raio {@code radius} em volta do canto manda
     * (a direção é pedida à esfera e levada ao plano pelo Jacobiano da face atual) e, ao passar da aresta, atravessa como no jogo.
     * Confere em cada travessia que o olhar girado pela matriz é o mesmo vetor do corpo-fixo, que o percurso cruza exatamente as
     * três arestas do canto, e que ao completar a volta volta ao início (±1 bloco, ±0,3°).
     */
    private static void walkAroundCorner(CubeGeometry cube, double[] cornerSigns, int direction, double radius) {
        double n = Math.sqrt(3.0);
        double[] corner = {cornerSigns[0] / n, cornerSigns[1] / n, cornerSigns[2] / n};
        double angle = radius / cube.radius();
        // ponto inicial: o canto empurrado `angle` em direção ao centro da face do eixo X do canto
        double[] toward = {cornerSigns[0], 0, 0};
        double[] away = new double[3];
        for (int i = 0; i < 3; i++) {
            away[i] = toward[i] - corner[i] * dot(toward, corner);
        }
        double an = norm(away);
        double[] basis1 = {away[0] / an, away[1] / an, away[2] / an};
        double[] basis2 = cross(corner, basis1);
        double[] start = new double[3];
        for (int i = 0; i < 3; i++) {
            start[i] = corner[i] * Math.cos(angle) + basis1[i] * Math.sin(angle);
        }
        double[] plane = new double[3];
        cube.fromDirection(start[0], start[1], start[2], plane);
        double x = plane[1];
        double z = plane[2];
        double startX = x;
        double startZ = z;
        int startFace = (int) plane[0];
        double[] h = new double[2];
        double[] q = new double[9];
        double[] startLook = walkerLook(cube, x, z, corner, direction, radius, h, q);
        double azimuth = 0;
        double previousAzimuth = 0;
        int crossings = 0;
        double worstLook = 0;
        double[] s = new double[3];
        int steps = 0;
        while (Math.abs(azimuth) < 2 * Math.PI && steps < 1_000_000) {
            steps++;
            walkerLook(cube, x, z, corner, direction, radius, h, q);
            x += 0.25 * h[0];
            z += 0.25 * h[1];
            Crossing c = cube.crossing(x, z);
            if (c != null) {
                crossings++;
                // o olhar antes (quadro da origem) e depois (quadro do destino, olhar girado pela matriz) é o mesmo vetor
                double[] after = new double[2];
                c.rotate(h[0], h[1], after);
                double[] qb = new double[9];
                cube.frame(c.x(), c.z(), qb);
                double[] lookBefore = new double[3];
                double[] lookAfter = new double[3];
                for (int i = 0; i < 3; i++) {
                    lookBefore[i] = h[0] * q[i] + h[1] * q[6 + i];
                    lookAfter[i] = after[0] * qb[i] + after[1] * qb[6 + i];
                }
                worstLook = Math.max(worstLook, angleDegrees(lookBefore, lookAfter));
                x = c.x();
                z = c.z();
            }
            cube.toDirection(x, z, s);
            double az = Math.atan2(dot(s, basis2), dot(s, basis1));
            double delta = az - previousAzimuth;
            if (delta > Math.PI) {
                delta -= 2 * Math.PI;
            } else if (delta < -Math.PI) {
                delta += 2 * Math.PI;
            }
            azimuth += delta;
            previousAzimuth = az;
        }
        assertEquals(3, crossings, "um percurso fechado em volta de um canto cruza as três arestas");
        // o destino é empurrado até MIN_INSET para dentro: o quadro muda no máximo MIN_INSET/R rad entre os dois pontos
        double allowed = 2 * Math.toDegrees(CubeGeometry.MIN_INSET / cube.radius()) + 0.001;
        assertTrue(worstLook < allowed, "olhar contínuo nas travessias: " + worstLook + "° (limite " + allowed + "°)");
        // volta ao início: mesma face, ±1 bloco; olhar no corpo-fixo igual ±0,3°
        assertEquals(startFace, cube.faceOf(x, z), "volta à face de partida");
        double distance = Math.hypot(x - startX, z - startZ);
        assertTrue(distance <= 1.0, "volta ao ponto de partida: " + distance + " blocos");
        double[] endLook = walkerLook(cube, x, z, corner, direction, radius, h, q);
        assertTrue(angleDegrees(startLook, endLook) <= 0.3, "olhar no corpo-fixo: " + angleDegrees(startLook, endLook) + "°");
    }

    /**
     * Para onde o andarilho olha em (x, z): o vetor tangente ao círculo em volta do canto (corrigido para o raio), em
     * coordenadas do corpo-fixo. Devolve esse vetor; em {@code h} o passo unitário no plano que o produz (pelo Jacobiano) e em
     * {@code q} o quadro local.
     */
    private static double[] walkerLook(CubeGeometry cube, double x, double z, double[] corner, int direction, double radius,
            double[] h, double[] q) {
        double[] s = new double[3];
        cube.toDirection(x, z, s);
        double cs = dot(s, corner);
        double[] t = cross(corner, s);
        double tn = norm(t);
        double arc = Math.acos(Math.max(-1, Math.min(1, cs))) * cube.radius();
        // vetor tangente à esfera em s que se afasta do canto
        double[] away = new double[3];
        for (int i = 0; i < 3; i++) {
            away[i] = s[i] * cs - corner[i];
        }
        double awayNorm = norm(away);
        double[] want = new double[3];
        for (int i = 0; i < 3; i++) {
            want[i] = direction * t[i] / tn - (arc - radius) / 40.0 * away[i] / awayNorm;
        }
        double wn = norm(want);
        for (int i = 0; i < 3; i++) {
            want[i] /= wn;
        }
        // passo no plano que leva a `want`: mínimos quadrados com o Jacobiano da face de (x, z)
        double[] j = new double[6];
        cube.jacobian(x, z, j);
        double m11 = j[0] * j[0] + j[1] * j[1] + j[2] * j[2];
        double m22 = j[3] * j[3] + j[4] * j[4] + j[5] * j[5];
        double m12 = j[0] * j[3] + j[1] * j[4] + j[2] * j[5];
        double r1 = j[0] * want[0] + j[1] * want[1] + j[2] * want[2];
        double r2 = j[3] * want[0] + j[4] * want[1] + j[5] * want[2];
        double det = m11 * m22 - m12 * m12;
        double hx = (m22 * r1 - m12 * r2) / det;
        double hz = (m11 * r2 - m12 * r1) / det;
        double hn = Math.hypot(hx, hz);
        h[0] = hx / hn;
        h[1] = hz / hn;
        cube.frame(x, z, q);
        double[] look = new double[3];
        for (int i = 0; i < 3; i++) {
            look[i] = h[0] * q[i] + h[1] * q[6 + i];
        }
        return look;
    }

    // ----------------------------------------------------------------------------------------- desempenho

    @Test
    void conversionsCostAtMost200NanosecondsEach() {
        double[] dir = new double[3];
        double[] back = new double[3];
        double sink = 0;
        long best = Long.MAX_VALUE;
        for (int round = 0; round < 7; round++) {
            long start = System.nanoTime();
            int count = 400_000;
            for (int k = 0; k < count; k++) {
                int f = k % 6;
                double x = TEST.centerX(f) + (k % 1999 - 999) * 2.0;
                double z = TEST.centerZ(f) + (k % 1777 - 888) * 2.0;
                TEST.toDirection(x, z, dir);
                TEST.fromDirection(dir[0], dir[1], dir[2], back);
                sink += back[1];
            }
            best = Math.min(best, (System.nanoTime() - start) / count / 2);
        }
        System.out.println("[F0] custo por conversão (melhor de 7 rodadas): " + best + " ns");
        assertTrue(sink != 0.5);
        assertTrue(best <= 200, "ns por conversão: " + best);
    }

    // ------------------------------------------------------------------------------------------- utilidades

    private static double edgeDistanceOn(CubeGeometry cube, int face, double[] plane) {
        return cube.faceSize() / 2.0 - Math.max(Math.abs(plane[0] - cube.centerX(face)), Math.abs(plane[1] - cube.centerZ(face)));
    }

    static void assertArrayClose(double[] expected, double[] actual, double tolerance) {
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], tolerance, "componente " + i);
        }
    }

    static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    static double norm(double[] a) {
        return Math.sqrt(dot(a, a));
    }

    static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static double angleDegrees(double[] a, double[] b) {
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot(a, b) / (norm(a) * norm(b))))));
    }

    /** Diferença entre dois ângulos em graus, em [-180, 180]. */
    static double angleDifference(double a, double b) {
        double d = (a - b) % 360.0;
        if (d > 180) {
            d -= 360;
        } else if (d < -180) {
            d += 360;
        }
        return d;
    }

    /** Rodrigues: gira v em torno do eixo unitário k pelo ângulo (rad). */
    private static double[] rotate(double[] v, double[] k, double angle) {
        double kn = norm(k);
        double[] u = {k[0] / kn, k[1] / kn, k[2] / kn};
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        double[] kxv = cross(u, v);
        double kv = dot(u, v);
        return new double[] {v[0] * c + kxv[0] * s + u[0] * kv * (1 - c), v[1] * c + kxv[1] * s + u[1] * kv * (1 - c),
            v[2] * c + kxv[2] * s + u[2] * kv * (1 - c)};
    }
}
