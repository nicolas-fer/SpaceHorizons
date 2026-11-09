package com.spacehorizons.client.planetmesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;

/** F5 do cubo: a malha orbital pela esfera (carta fixa do cubo) e o deslizamento entre as cartas. */
class CubeMeshProjectionTest {
    private static final PlanetDefinition EARTH = Planets.EARTH;
    private static final double R = EARTH.radius();

    private CubeGeometry cube;

    @BeforeEach
    void cubeWorld() {
        WorldShape.set(WorldShape.CUBE);
        cube = PlanetGeometries.cubeOf(EARTH);
    }

    @AfterEach
    void back() {
        WorldShape.reset();
    }

    /** Câmeras de referência: centro da face 0, meio de uma aresta, canto e polo norte (centro da face 4). */
    private double[][] cameras() {
        double edge = cube.faceSize() / 2.0 - 1.0;
        return new double[][] {
            {cube.centerX(0), cube.centerZ(0)},
            {cube.centerX(0) + edge, cube.centerZ(0)},
            {cube.centerX(0) + edge, cube.centerZ(0) + edge},
            {cube.centerX(4), cube.centerZ(4)},
        };
    }

    private static final String[] NAMES = {"centro da face 0", "meio de uma aresta", "canto", "polo norte"};

    @Test
    void zeroWeightIsTheAzimuthalPlanePoint() {
        double[] xz = new double[2];
        for (double[] cam : cameras()) {
            PlanetMeshProjection.terrainPoint(EARTH, cam[0], cam[1], 0.3, 2.0, 0.0, xz);
            assertEquals(cam[0] + R * 0.3 * Math.cos(2.0), xz[0], 1e-9);
            assertEquals(cam[1] + R * 0.3 * Math.sin(2.0), xz[1], 1e-9);
        }
    }

    @Test
    void nadirIsTheCameraColumnAtAnyWeight() {
        double[] xz = new double[2];
        for (double[] cam : cameras()) {
            for (double w : new double[] {0.0, 0.4, 1.0}) {
                PlanetMeshProjection.terrainPoint(EARTH, cam[0], cam[1], 0.0, 0.0, w, xz);
                double[] dir = new double[3];
                cube.toDirection(cam[0], cam[1], dir);
                double[] expected = new double[3];
                cube.toDirection(xz[0], xz[1], expected);
                for (int i = 0; i < 3; i++) {
                    assertEquals(dir[i], expected[i], 1e-9);
                }
            }
        }
    }

    @Test
    void fixedChartIsAPureRotationOfTheSphere() {
        // a carta fixa é rígida: o ângulo entre duas direções do nadir é o mesmo no corpo-fixo
        for (double[] cam : cameras()) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cam[0], cam[1]);
            double[] a = new double[3];
            double[] b = new double[3];
            chart.fixedDirection(0.2, 0.7, a);
            chart.fixedDirection(0.5, 2.9, b);
            double dot = Math.max(-1.0, Math.min(1.0, a[0] * b[0] + a[1] * b[1] + a[2] * b[2]));
            double s1 = Math.sin(0.2);
            double s2 = Math.sin(0.5);
            double cameraDot = s1 * Math.cos(0.7) * s2 * Math.cos(2.9) + Math.cos(0.2) * Math.cos(0.5) + s1 * Math.sin(0.7) * s2 * Math.sin(2.9);
            assertEquals(cameraDot, dot, 1e-9);
            assertEquals(1.0, a[0] * a[0] + a[1] * a[1] + a[2] * a[2], 1e-12);
        }
    }

    @Test
    void fullWeightPointRoundTripsToTheFixedDirection() {
        double[] xz = new double[2];
        double[] back = new double[3];
        double[] fixed = new double[3];
        for (double[] cam : cameras()) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cam[0], cam[1]);
            for (double theta = 0.05; theta < 2.9; theta += 0.37) {
                for (double phi = 0.0; phi < 6.28; phi += 0.9) {
                    chart.terrainPoint(theta, phi, 1.0, xz);
                    cube.toDirection(xz[0], xz[1], back);
                    chart.fixedDirection(theta, phi, fixed);
                    for (int i = 0; i < 3; i++) {
                        assertEquals(fixed[i], back[i], 1e-9, "theta " + theta + " phi " + phi);
                    }
                    // o ponto é canônico: dentro da face, nunca na zona fantasma
                    assertTrue(!cube.isGhost(xz[0], xz[1]));
                }
            }
        }
    }

    @Test
    void blendIsContinuousInWeight() {
        double[] a = new double[2];
        double[] b = new double[2];
        for (double[] cam : cameras()) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cam[0], cam[1]);
            // dentro da zona fantasma (Gh = 8.192 na Terra): é onde a carta de chunks e a face estendida são a mesma
            double theta = 0.05;
            double phi = 1.1;
            double[] dirA = new double[3];
            double[] dirB = new double[3];
            for (double w = 0.0; w < 1.0; w += 0.01) {
                chart.terrainPoint(theta, phi, w, a);
                chart.terrainPoint(theta, phi, w + 0.01, b);
                cube.toDirection(a[0], a[1], dirA);
                cube.toDirection(b[0], b[1], dirB);
                double dot = Math.max(-1.0, Math.min(1.0, dirA[0] * dirB[0] + dirA[1] * dirB[1] + dirA[2] * dirB[2]));
                double step = Math.acos(dot) * R;
                // a distância total entre as duas cartas é de no máximo ~ 0,35·arco; cada passo de 0,01 de peso é uma fração dela
                assertTrue(step < 0.05 * R * theta, "salto " + step + " em w=" + w);
            }
        }
    }

    @Test
    void slipOfTheCubeIsHalfOfTheCylindersWorstCase() {
        // deslizamento: distância entre onde a carta azimutal (a de chunks e da faixa de LOD) e a fixa (a esfera) põem o terreno, como fração do
        // arco até o vértice, no pior ponto da calota visível (da borda do alcance da faixa de LOD ao horizonte da altitude)
        double[] altitudes = {1_000.0, 5_000.0, 15_000.0};
        StringBuilder report = new StringBuilder("\nDESLIZAMENTO (fração do arco; pior ponto da calota entre 2.048 blocos e o horizonte)\n");
        double worstCube = 0.0;
        double[][] cams = cameras();
        for (int c = 0; c < cams.length; c++) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cams[c][0], cams[c][1]);
            for (double altitude : altitudes) {
                double horizon = PlanetMeshGeometry.horizonDistance(R, altitude);
                double worst = 0.0;
                for (double arc = 2_048.0; arc <= horizon; arc += horizon / 40.0) {
                    for (double phi = 0.0; phi < 2.0 * Math.PI; phi += Math.PI / 36.0) {
                        worst = Math.max(worst, chart.slip(arc / R, phi) / arc);
                    }
                }
                worstCube = Math.max(worstCube, worst);
                report.append(String.format(Locale.ROOT, "  cubo %-20s alt %6.0f: horizonte %7.0f blocos, deslizamento máximo %5.1f%%%n", NAMES[c], altitude,
                        horizon, 100.0 * worst));
            }
        }
        // o cilindro a 70 graus de latitude (o caso do plano: 66%)
        WorldShape.reset();
        double lat70 = Math.toRadians(70.0) * R;
        PlanetMeshProjection.Chart cylinder = PlanetMeshProjection.Chart.of(EARTH, 0.0, lat70);
        double worstCylinder = 0.0;
        for (double altitude : altitudes) {
            double horizon = PlanetMeshGeometry.horizonDistance(R, altitude);
            double worst = 0.0;
            for (double arc = 2_048.0; arc <= horizon; arc += horizon / 40.0) {
                for (double phi = 0.0; phi < 2.0 * Math.PI; phi += Math.PI / 36.0) {
                    worst = Math.max(worst, cylinder.slip(arc / R, phi) / arc);
                }
            }
            worstCylinder = Math.max(worstCylinder, worst);
            report.append(String.format(Locale.ROOT, "  cilindro a 70 graus   alt %6.0f: horizonte %7.0f blocos, deslizamento máximo %5.1f%%%n", altitude, horizon, 100.0 * worst));
        }
        System.out.println(report);
        // centro de face e polo: ≤ 5%; aresta e canto: 29,3% de escala perto da câmera (o 0,707 da tabela 1.2), até ~43% no horizonte de 15.000
        assertTrue(worstCube <= 0.45, "deslizamento do cubo " + worstCube);
        assertTrue(worstCylinder > 0.65, "o cilindro a 70 graus passa de 65% (plano: 66%): " + worstCylinder);
        assertTrue(worstCylinder > 1.5 * worstCube, "o cilindro desliza bem mais que o cubo");
    }

    @Test
    void cylinderShaderFrameIsTheOldLatLonRotation() {
        WorldShape.reset();
        double camX = 123_456.0;
        double camZ = 40_000.0;
        PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, camX, camZ);
        float[] frame = new float[9];
        chart.shaderFrame(frame);
        double lat0 = camZ / R;
        double lon0 = camX / R;
        double sinLat0 = Math.sin(lat0);
        double cosLat0 = Math.cos(lat0);
        double sinLon0 = Math.sin(lon0);
        double cosLon0 = Math.cos(lon0);
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 100; i++) {
            double dx = random.nextGaussian();
            double dy = random.nextGaussian();
            double dz = random.nextGaussian();
            // a conta que o shader antigo fazia
            double ux = dx;
            double uy = dy * sinLat0 + dz * cosLat0;
            double uz = dy * cosLat0 - dz * sinLat0;
            double ox = ux * cosLon0 + uz * sinLon0;
            double oy = uy;
            double oz = uz * cosLon0 - ux * sinLon0;
            assertEquals(ox, dx * frame[0] + dy * frame[3] + dz * frame[6], 1e-5);
            assertEquals(oy, dx * frame[1] + dy * frame[4] + dz * frame[7], 1e-5);
            assertEquals(oz, dx * frame[2] + dy * frame[5] + dz * frame[8], 1e-5);
        }
    }

    @Test
    void cubeShaderFrameIsTheBodyFixedBasisInZyxOrder() {
        for (double[] cam : cameras()) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cam[0], cam[1]);
            float[] frame = new float[9];
            chart.shaderFrame(frame);
            double[] fixed = new double[3];
            chart.fixedDirection(0.3, 1.2, fixed);
            double s = Math.sin(0.3);
            double dx = s * Math.cos(1.2);
            double dy = Math.cos(0.3);
            double dz = s * Math.sin(1.2);
            // o shader devolve (z, y, x) do corpo-fixo
            assertEquals(fixed[2], dx * frame[0] + dy * frame[3] + dz * frame[6], 1e-6);
            assertEquals(fixed[1], dx * frame[1] + dy * frame[4] + dz * frame[7], 1e-6);
            assertEquals(fixed[0], dx * frame[2] + dy * frame[5] + dz * frame[8], 1e-6);
        }
    }

    @Test
    void gapBetweenMeshAndChunksIsZeroInsideTheNearRadius() {
        // dentro do alcance de chunks e faixa de LOD o peso é 0: a malha amostra exatamente o ponto do plano que o chunk mostra (vão horizontal 0)
        double near = 2_048.0;
        double[] xz = new double[2];
        for (double[] cam : cameras()) {
            PlanetMeshProjection.Chart chart = PlanetMeshProjection.Chart.of(EARTH, cam[0], cam[1]);
            for (double arc = 16.0; arc <= near; arc += 128.0) {
                for (double altitude : new double[] {1_000.0, 5_000.0, 15_000.0}) {
                    double w = PlanetMeshProjection.weight(R, altitude, arc, near);
                    assertEquals(0.0, w, 0.0);
                    chart.terrainPoint(arc / R, 0.8, w, xz);
                    assertEquals(cam[0] + arc * Math.cos(0.8), xz[0], 1e-9);
                    assertEquals(cam[1] + arc * Math.sin(0.8), xz[1], 1e-9);
                }
            }
        }
    }
}
