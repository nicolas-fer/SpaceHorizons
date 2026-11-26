package com.spacehorizons.space;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpaceLimitsTest {
    private static final double LIMIT = 29_999_000.0;
    private static final double HEIGHT = 19_999_000.0;

    @Test
    void dentroDoLimite() {
        assertTrue(SpaceDimension.insideWorldLimit(0.0, 0.0, 0.0));
        assertTrue(SpaceDimension.insideWorldLimit(-1_000_000.0, SpaceDimension.Y_BIAS, 2_000_000.0));
    }

    @Test
    void naBorda() {
        assertTrue(SpaceDimension.insideWorldLimit(LIMIT, HEIGHT, LIMIT));
        assertTrue(SpaceDimension.insideWorldLimit(-LIMIT, -HEIGHT, -LIMIT));
    }

    @Test
    void foraDoLimite() {
        assertFalse(SpaceDimension.insideWorldLimit(LIMIT + 1.0, 0.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(-LIMIT - 1.0, 0.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, HEIGHT + 1.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, -HEIGHT - 1.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, 0.0, LIMIT + 1.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, 0.0, -LIMIT - 1.0));
    }

    @Test
    void saturnoForaJupiterDentro() {
        assertFalse(SpaceDimension.insideWorldLimit(Heliocentric.SATURN_ORBIT.radius(), 0.0, 0.0));
        assertTrue(SpaceDimension.insideWorldLimit(Heliocentric.JUPITER_ORBIT.radius(), 0.0, 0.0));
    }

    /** O caso existe: há instantes em que x e z cabem e só o y (o sx do espaço, mais o viés) passa do que o jogo aceita. */
    @Test
    void ySozinhoPassaDoLimiteNosCorposDistantes() {
        for (SolarSystem.Body body : new SolarSystem.Body[] {SolarSystem.JUPITER, SolarSystem.IO, SolarSystem.CALLISTO,
                SolarSystem.SATURN, SolarSystem.TITAN}) {
            assertTrue(onlyYOutside(body), body.planet().id().getPath());
        }
    }

    /** Os corpos de dentro (até Ceres) nunca passam: nada muda para as travessias até eles. */
    @Test
    void corposAteCeresSempreCabem() {
        for (SolarSystem.Body body : new SolarSystem.Body[] {SolarSystem.EARTH, SolarSystem.MOON, SolarSystem.MARS,
                SolarSystem.VENUS, SolarSystem.MERCURY, SolarSystem.CERES}) {
            double[] p = new double[3];
            for (double clock = 0.0; clock < 8_000_000.0; clock += 997.0) {
                dimensionPosition(body, clock, p);
                assertTrue(SpaceDimension.insideWorldLimit(p[0], p[1], p[2]), body.planet().id().getPath() + " em " + clock);
            }
        }
    }

    private static boolean onlyYOutside(SolarSystem.Body body) {
        double[] p = new double[3];
        // um ano de Saturno; o passo não é divisor do dia, então varre todas as horas
        for (double clock = 0.0; clock < 8_000_000.0; clock += 997.0) {
            dimensionPosition(body, clock, p);
            if (Math.abs(p[1]) > 20_000_000.0 && SpaceDimension.insideWorldLimit(p[0], 0.0, p[2])) {
                return true;
            }
        }
        return false;
    }

    private static void dimensionPosition(SolarSystem.Body body, double clock, double[] out) {
        double[] s = new double[3];
        body.positionAt(clock, s);
        SpaceDimension.fromSpace(s[0], s[1], s[2], out);
    }
}
