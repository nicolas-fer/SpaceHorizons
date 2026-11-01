package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * Júpiter e as quatro luas (F3 dos planetas distantes): a árvore de três níveis (sol → Júpiter → lua), os números da seção 1 do plano, a
 * esfera de cada lua contida na de Júpiter e a troca de esfera Júpiter ↔ lua (exata, só a origem muda).
 */
class JupiterLuasTest {
    private static final List<SolarSystem.Body> MOONS = List.of(SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO);
    private static final BodyPhysics JUPITER = BodyPhysics.of(SolarSystem.JUPITER);

    @Test
    void jupiterHasFiveEarthMassesAndThreeEarthRadii() {
        BodyPhysics earth = BodyPhysics.of(SolarSystem.EARTH);
        assertEquals(5.0, JUPITER.mu() / earth.mu(), 1e-9);
        assertEquals(3.0, JUPITER.radius() / earth.radius(), 1e-9);
        assertEquals(5.0 / 9.0, SolarSystem.JUPITER.planet().surfaceGravity(), 1e-9, "gravidade de superfície de 0,556 g");
        assertEquals(8_259_000.0, JUPITER.soiRadius(), 2_000.0, "esfera de influência da tabela 1.1");
        assertEquals(2_848_341.0, Heliocentric.JUPITER_ORBIT.period(), 2.0);
        assertSame(SolarSystem.SUN, SolarSystem.JUPITER.parent());
    }

    @Test
    void moonsHaveTheTableNumbers() {
        // raio, SOI, gravidade (tabela 1.1 do plano, ±1%)
        double[][] table = {{29_823, 134_900, 0.183}, {25_553, 167_300, 0.134}, {43_125, 419_400, 0.145}, {39_461, 648_700, 0.126}};
        for (int i = 0; i < MOONS.size(); i++) {
            SolarSystem.Body moon = MOONS.get(i);
            BodyPhysics p = BodyPhysics.of(moon);
            assertSame(SolarSystem.JUPITER, moon.parent());
            assertEquals(table[i][0], p.radius(), 0.01 * table[i][0], moon.planet().id().getPath());
            assertEquals(table[i][1], p.soiRadius(), 0.01 * table[i][1], moon.planet().id().getPath());
            assertEquals(table[i][2], moon.planet().surfaceGravity(), 1e-9);
        }
    }

    @Test
    void everyMoonSphereIsInsideJupitersAndTheMoonSpheresDoNotTouch() {
        double previousOuter = JUPITER.radius();
        for (SolarSystem.Body moon : MOONS) {
            BodyPhysics p = BodyPhysics.of(moon);
            double a = moon.referencePose().x();
            assertTrue(a + p.soiRadius() <= JUPITER.soiEnterRadius(), moon.planet().id().getPath() + " cabe na entrada (95%) da esfera de Júpiter");
            assertTrue(a - p.soiRadius() > JUPITER.radius(), "a esfera da lua fica longe da superfície de Júpiter");
            assertTrue(a - p.soiRadius() > previousOuter, "as esferas das luas não se tocam");
            previousOuter = a + p.soiRadius();
        }
    }

    @Test
    void synchronousDayIsTheOrbitalPeriod() {
        for (SolarSystem.Body moon : MOONS) {
            double period = BodyPhysics.of(SolarSystem.JUPITER).period(moon.referencePose().x());
            assertEquals(period, Planets.spec(moon.planet()).dayLengthTicks(), 1.0, moon.planet().id().getPath());
        }
        assertEquals(154_575.0, SolarSystem.IO_ORBIT.period(), 1.0);
    }

    @Test
    void moonsAreCubeSizedByTable1_1() {
        // C múltiplo de 64 e S = C/4 múltiplo de 16 (tabela 1.1 do plano do cubo)
        int[] circumference = {187_392, 160_576, 270_976, 247_936};
        for (int i = 0; i < MOONS.size(); i++) {
            assertEquals(circumference[i], MOONS.get(i).planet().circumferenceBlocks());
            assertEquals(0, circumference[i] % 64);
            CubeGeometry cube = PlanetGeometries.cubeOf(MOONS.get(i).planet(), WorldShape.CUBE);
            assertNotNull(cube, "a lua é cubo no preset do cubo");
            assertEquals(0, ((int) cube.faceSize()) % 16);
        }
    }

    @Test
    void jupiterIsNotABodyWithDimensionButIsInTheSky() {
        assertTrue(!SolarSystem.BODIES.contains(SolarSystem.JUPITER));
        assertTrue(SolarSystem.SKY_BODIES.contains(SolarSystem.JUPITER));
        for (SolarSystem.Body moon : MOONS) {
            assertTrue(SolarSystem.BODIES.contains(moon));
        }
        assertTrue(!Planets.hasSpec(SolarSystem.JUPITER.planet()));
    }

    /** O estado absoluto em H (posição e velocidade por tick) de um estado em J ou H. */
    private static V3[] absolute(FlightState s, double clock, double rate) {
        double[] c = new double[3];
        double[] cv = new double[3];
        s.body().heliocentricPositionAt(clock, c);
        s.body().heliocentricVelocityAt(clock, cv);
        return new V3[] {s.r().plus(V3.of(c)), s.v().plus(V3.of(cv).times(rate))};
    }

    @Test
    void sphereSwitchJupiterToMoonAndBackIsExact() {
        double clock = 1_000_000.0;
        for (SolarSystem.Body moon : MOONS) {
            double[] m = new double[3];
            moon.inertialPositionAt(clock, m);
            BodyPhysics mp = BodyPhysics.of(moon);
            // um ponto de Júpiter a 80% do raio de entrada da lua, na direção de fora
            V3 center = V3.of(m);
            V3 r = center.plus(center.unit().times(0.8 * mp.soiEnterRadius()));
            FlightState s = new FlightState(SolarSystem.JUPITER, r, new V3(3.0, 0.0, -4.0), 5_000, 0.0, 0.0);
            FlightState in = SoiTracker.update(s, clock, 1.0);
            assertSame(moon, in.body(), moon.planet().id().getPath());
            V3[] before = absolute(s, clock, 1.0);
            V3[] after = absolute(in, clock, 1.0);
            assertEquals(0.0, before[0].minus(after[0]).length(), 1e-6);
            assertEquals(0.0, before[1].minus(after[1]).length(), 1e-6);
            // longe (além de 105%) volta para Júpiter
            FlightState far = new FlightState(moon, center.unit().times(1.2 * mp.soiRadius()), new V3(1.0, 0.0, 0.0), 5_000, 0.0, 0.0);
            FlightState out = SoiTracker.update(far, clock, 1.0);
            assertSame(SolarSystem.JUPITER, out.body());
            assertEquals(0.0, absolute(far, clock, 1.0)[0].minus(absolute(out, clock, 1.0)[0]).length(), 1e-6);
        }
    }

    @Test
    void threeLevelPathFromTheSunToAMoon() {
        double clock = 123_456.0;
        double[] io = new double[3];
        SolarSystem.IO.heliocentricPositionAt(clock, io);
        FlightState sun = new FlightState(SolarSystem.SUN, V3.of(io).plus(new V3(1_000.0, 0.0, 0.0)), new V3(0, 0, 0), 5_000, 0.0, 0.0);
        FlightState first = SoiTracker.update(sun, clock, 1.0);
        assertSame(SolarSystem.JUPITER, first.body(), "o sol entrega a Júpiter");
        FlightState second = SoiTracker.update(first, clock, 1.0);
        assertSame(SolarSystem.IO, second.body(), "Júpiter entrega a Io");
        assertEquals(1_000.0, second.r().length(), 1e-6);
        assertSame(SolarSystem.IO, SoiTracker.dominantAt(inEarthSystem(V3.of(io).plus(new V3(1_000.0, 0.0, 0.0)), clock), clock),
                "o corpo dominante de um ponto perto de Io é Io");
    }

    private static V3 inEarthSystem(V3 h, double clock) {
        double[] earth = new double[3];
        Heliocentric.earthPosition(clock, earth);
        double[] out = new double[3];
        Heliocentric.toEarthSystem(clock, h.x() - earth[0], h.y() - earth[1], h.z() - earth[2], out);
        return V3.of(out);
    }

    @Test
    void earthToJupiterPlannerHasTheMeasuredBurnArcAndTheCaptureEstimateNearThePlan() {
        Planner p = Planner.EARTH_TO_JUPITER;
        assertSame(SolarSystem.JUPITER, p.destination());
        assertEquals(262_083.0, p.synodicPeriod(), 2.0);
        // a estimativa de captura no fim do arco (ψ = 270°) fica perto de 49,6 b/t do plano (é o teto da medida em jogo)
        double r = BodyPhysics.of(SolarSystem.EARTH).radius() + 5_600.0;
        Planner.Estimate e = p.estimate(r, 270.0);
        assertNotNull(e);
        assertEquals(52.9, e.captureDeltaV(), 1.0);
        assertTrue(Planner.DESTINATIONS.contains(p));
    }
}
