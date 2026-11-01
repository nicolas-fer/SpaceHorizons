package com.spacehorizons.planet.geometry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetMath;
import com.spacehorizons.planet.Planets;

/**
 * O cilindro de hoje sob a interface {@link PlanetGeometry}: tem de dar exatamente o que {@link PlanetMath} dá (bit a bit), porque
 * o terreno dos planetas existentes continua chamando {@code PlanetMath} direto.
 */
class CylinderGeometryTest {
    private static final PlanetDefinition[] PLANETS = {Planets.EARTH, Planets.MOON, Planets.MARS};

    @Test
    void directionIsTheSameBitForBitAsPlanetMath() {
        Random random = new Random(1);
        double[] a = new double[3];
        double[] b = new double[3];
        for (PlanetDefinition planet : PLANETS) {
            CylinderGeometry geometry = new CylinderGeometry(planet);
            assertEquals(1, geometry.faceCount());
            assertEquals(planet.radius(), geometry.radius(), 0);
            for (int k = 0; k < 200_000; k++) {
                double x = (random.nextDouble() * 2 - 1) * planet.circumferenceBlocks();
                double z = (random.nextDouble() * 2 - 1) * planet.maxLatitudeBlocks();
                geometry.toDirection(x, z, a);
                PlanetMath.unitSphere(planet, x, z, b);
                assertEquals(Double.doubleToLongBits(b[0]), Double.doubleToLongBits(a[0]));
                assertEquals(Double.doubleToLongBits(b[1]), Double.doubleToLongBits(a[1]));
                assertEquals(Double.doubleToLongBits(b[2]), Double.doubleToLongBits(a[2]));
            }
        }
    }

    @Test
    void roundTripAndWrapMatchPlanetMath() {
        Random random = new Random(2);
        double[] dir = new double[3];
        double[] out = new double[3];
        for (PlanetDefinition planet : PLANETS) {
            CylinderGeometry geometry = new CylinderGeometry(planet);
            double half = planet.halfCircumference();
            for (int k = 0; k < 50_000; k++) {
                int x = random.nextInt(planet.circumferenceBlocks()) - (int) half;
                int z = random.nextInt(2 * planet.maxLatitudeBlocks()) - planet.maxLatitudeBlocks();
                geometry.toDirection(x, z, dir);
                geometry.fromDirection(dir[0], dir[1], dir[2], out);
                assertEquals(x, out[1], 1e-3);
                assertEquals(z, out[2], 1e-3);
                double[] normalized = new double[2];
                geometry.normalize(x + 3.0 * planet.circumferenceBlocks(), z, normalized);
                assertEquals(PlanetMath.wrapX(planet, x), normalized[0], 1e-6);
                assertEquals(z, normalized[1], 0);
            }
        }
    }

    @Test
    void crossingIsTheSeamWrap() {
        PlanetDefinition planet = Planets.MOON;
        CylinderGeometry geometry = new CylinderGeometry(planet);
        double half = planet.halfCircumference();
        assertNull(geometry.crossing(half - 1, 10));
        Crossing east = geometry.crossing(half + 2.5, 10);
        assertNotNull(east);
        assertEquals(-half + 2.5, east.x(), 1e-9);
        assertEquals(10, east.z(), 0);
        Crossing west = geometry.crossing(-half - 2.5, -10);
        assertNotNull(west);
        assertEquals(half - 2.5, west.x(), 1e-9);
        assertEquals(0.0, west.turnDegrees(), 0);
        assertEquals(37.0f, east.rotateYaw(37.0f), 1e-4);
        assertTrue(!geometry.isGhost(half + 5, 0));
        assertEquals(half - 100, geometry.edgeDistance(100, 0), 0);
    }

    @Test
    void jacobianAndFrameAgreeWithNumericDerivatives() {
        Random random = new Random(3);
        double[] j = new double[6];
        double[] q = new double[9];
        double[] p = new double[3];
        double[] m = new double[3];
        for (PlanetDefinition planet : PLANETS) {
            CylinderGeometry geometry = new CylinderGeometry(planet);
            double r = planet.radius();
            double h = 0.05;
            for (int k = 0; k < 2_000; k++) {
                double x = (random.nextDouble() * 2 - 1) * planet.circumferenceBlocks() / 2;
                double z = (random.nextDouble() * 2 - 1) * planet.maxLatitudeBlocks();
                geometry.jacobian(x, z, j);
                geometry.toDirection(x + h, z, p);
                geometry.toDirection(x - h, z, m);
                for (int i = 0; i < 3; i++) {
                    assertEquals((p[i] - m[i]) / (2 * h) * r, j[i] * r, 1e-6);
                }
                geometry.toDirection(x, z + h, p);
                geometry.toDirection(x, z - h, m);
                for (int i = 0; i < 3; i++) {
                    assertEquals((p[i] - m[i]) / (2 * h) * r, j[3 + i] * r, 1e-6);
                }
                // no cilindro o quadro é a grade normalizada: leste = ∂/∂x normalizado, norte = ∂/∂z (já unitário)
                geometry.frame(x, z, q);
                double eastNorm = Math.sqrt(j[0] * j[0] + j[1] * j[1] + j[2] * j[2]);
                for (int i = 0; i < 3; i++) {
                    assertEquals(j[i] / eastNorm, q[i], 1e-9);
                    assertEquals(j[3 + i] * r, q[6 + i], 1e-9);
                }
            }
        }
    }
}
