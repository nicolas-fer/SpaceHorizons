package com.spacehorizons.space;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.flight.BodyPhysics;

/**
 * F1 dos planetas distantes: as órbitas heliocêntricas generalizadas (um {@link Heliocentric.Orbit} por planeta) não mudam a Terra
 * nem Marte, e Vênus e Mercúrio saem com os números de {@code docs/PLANO_PLANETAS_DISTANTES.md}, seção 1.1.
 */
class OrbitasPlanetasTest {
    /** Posições da Terra e de Marte antes da generalização (valores do código de antes, em H, I e E). */
    @Test
    void earthAndMarsAreTheSameAsBeforeTheGeneralization() {
        double[] p = new double[3];
        Heliocentric.earthPosition(12_345.5, p);
        assertArrayEquals(new double[] {3792890.153602182, 0.0, 1270426.8112361364}, p, 1e-6);
        Heliocentric.earthPosition(500_000.0, p);
        assertArrayEquals(new double[] {3464101.615137757, 0.0, 1999999.9999999963}, p, 1e-6);
        Heliocentric.marsPosition(12_345.5, p);
        assertArrayEquals(new double[] {547951.8765295624, 0.0, 6071323.145823135}, p, 1e-6);
        Heliocentric.marsPosition(500_000.0, p);
        assertArrayEquals(new double[] {-2444689.8852499607, 0.0, 5584326.939296851}, p, 1e-6);
        Heliocentric.marsInEarthSystem(12_345.5, p);
        assertArrayEquals(new double[] {-1552126.754682738, 0.0, 5582932.255979821}, p, 1e-6);
        Heliocentric.marsInEarthSystem(500_000.0, p);
        assertArrayEquals(new double[] {-3325000.075352911, 0.0, 6058513.935093855}, p, 1e-6);
    }

    @Test
    void marsPosesAreTheSameAsBeforeTheGeneralization() {
        // pose inercial (H): centro e rotação do corpo
        SolarSystem.Pose inertial = SolarSystem.MARS.inertialPoseAt(12_345.5);
        assertEquals(547951.8765295624, inertial.x(), 1e-6);
        assertEquals(6071323.145823135, inertial.z(), 1e-6);
        assertArrayEquals(new double[] {0.9668880804196133, 0.0, 0.25520078358515164, 0.0, 1.0, 0.0,
                -0.25520078358515164, 0.0, 0.9668880804196133}, inertial.rotation(), 1e-12);
        // pose em E (a que o céu usa): posição real relativa à Terra e rotação
        SolarSystem.Pose earthFixed = SolarSystem.MARS.poseAt(12_345.5);
        assertEquals(-5353861.176062378, earthFixed.x(), 1e-6);
        assertEquals(-2216844.72729009, earthFixed.z(), 1e-6);
        assertArrayEquals(new double[] {0.44381625176935185, 0.0, -0.8961178129383454, 0.0, 1.0, 0.0,
                0.8961178129383454, 0.0, 0.44381625176935185}, earthFixed.rotation(), 1e-12);
    }

    @Test
    void venusAndMercuryPeriodsAreKeplersWithThePlanTable() {
        assertEquals(147_543.0, Heliocentric.VENUS_ORBIT.period(), 1.0);
        assertEquals(57_780.0, Heliocentric.MERCURY_ORBIT.period(), 1.0);
        assertEquals(2_892_000.0, Heliocentric.VENUS_ORBIT.radius(), 0.0);
        assertEquals(1_548_000.0, Heliocentric.MERCURY_ORBIT.radius(), 0.0);
        // o sentido do giro próprio: Vênus retrógrado (D13), Mercúrio prógrado
        assertEquals(-1, Heliocentric.VENUS_ORBIT.spin());
        assertEquals(1, Heliocentric.MERCURY_ORBIT.spin());
    }

    /** Fase inicial: a fase ideal de Hohmann cai em t = 10.000 (Vênus −54° da Terra, Mercúrio +108°). */
    @Test
    void venusAndMercuryPhasesPutTheIdealWindowNearTheTenThousandthTick() {
        double venus = Math.toDegrees(Heliocentric.VENUS_ORBIT.angle(10_000) - Heliocentric.EARTH_ORBIT.angle(10_000));
        double mercury = Math.toDegrees(Heliocentric.MERCURY_ORBIT.angle(10_000) - Heliocentric.EARTH_ORBIT.angle(10_000));
        assertEquals(305.9, ((venus % 360) + 360) % 360, 0.2, "Vênus 54° atrás da Terra");
        assertEquals(108.3, ((mercury % 360) + 360) % 360, 0.2, "Mercúrio 108° à frente da Terra");
    }

    @Test
    void venusPhysicsFromThePlan() {
        BodyPhysics venus = BodyPhysics.of(SolarSystem.VENUS);
        BodyPhysics earth = BodyPhysics.of(SolarSystem.EARTH);
        assertEquals(0.815, venus.mu() / earth.mu(), 0.001);
        assertEquals(99_078.0, venus.radius(), 1.0);
        assertEquals(0.903, SolarSystem.VENUS.planet().surfaceGravity(), 0.0);
        assertEquals(555_500.0, venus.soiRadius(), 1_100.0, "0,2%");
        assertSame(SolarSystem.SUN, SolarSystem.VENUS.parent());
    }

    @Test
    void mercuryPhysicsFromThePlan() {
        BodyPhysics mercury = BodyPhysics.of(SolarSystem.MERCURY);
        BodyPhysics earth = BodyPhysics.of(SolarSystem.EARTH);
        assertEquals(0.0553, mercury.mu() / earth.mu(), 0.0003);
        assertEquals(39_938.0, mercury.radius(), 1.0);
        assertEquals(0.377, SolarSystem.MERCURY.planet().surfaceGravity(), 0.0);
        assertEquals(101_400.0, mercury.soiRadius(), 1_000.0, "1%");
        assertSame(SolarSystem.SUN, SolarSystem.MERCURY.parent());
    }

    @Test
    void venusAndMercuryAreSurfaceBodies() {
        // com dimensão e zona (F2): em BODIES, como Marte; o sol segue de fora
        assertTrue(SolarSystem.BODIES.contains(SolarSystem.VENUS));
        assertTrue(SolarSystem.BODIES.contains(SolarSystem.MERCURY));
        assertFalse(SolarSystem.BODIES.contains(SolarSystem.SUN));
    }

    @Test
    void theTreeIsReadFromTheBodies() {
        assertSame(SolarSystem.SUN, SolarSystem.EARTH.parent());
        assertSame(SolarSystem.SUN, SolarSystem.MARS.parent());
        assertSame(SolarSystem.EARTH, SolarSystem.MOON.parent());
        assertEquals(java.util.List.of(SolarSystem.EARTH, SolarSystem.MARS, SolarSystem.MERCURY, SolarSystem.VENUS, SolarSystem.CERES, SolarSystem.JUPITER, SolarSystem.SATURN),
                SolarSystem.childrenOf(SolarSystem.SUN));
        assertEquals(java.util.List.of(SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO),
                SolarSystem.childrenOf(SolarSystem.JUPITER));
        assertEquals(java.util.List.of(SolarSystem.TITAN, SolarSystem.ENCELADUS), SolarSystem.childrenOf(SolarSystem.SATURN));
        assertEquals(java.util.List.of(SolarSystem.MOON), SolarSystem.childrenOf(SolarSystem.EARTH));
        assertEquals(java.util.List.of(), SolarSystem.childrenOf(SolarSystem.MOON));
    }

    @Test
    void titanOrbitsSaturnAndNotJupiter() {
        double clock = 123_456.0;
        SolarSystem.Pose titan = SolarSystem.TITAN.poseAt(clock);
        SolarSystem.Pose saturn = SolarSystem.SATURN.poseAt(clock);
        double distTitanSaturn = Math.hypot(titan.x() - saturn.x(), titan.z() - saturn.z());
        assertEquals(SolarSystem.TITAN_ORBIT.radius(), distTitanSaturn, 1.0);

        SolarSystem.Pose io = SolarSystem.IO.poseAt(clock);
        SolarSystem.Pose jupiter = SolarSystem.JUPITER.poseAt(clock);
        double distIoJupiter = Math.hypot(io.x() - jupiter.x(), io.z() - jupiter.z());
        assertEquals(SolarSystem.IO_ORBIT.radius(), distIoJupiter, 1.0);
    }
}
