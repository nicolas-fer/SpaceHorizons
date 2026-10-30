package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.SolarSystem;

/**
 * F2 dos planetas distantes, rodada 1: Vênus e Mercúrio como corpos com superfície. A atmosfera densa de Vênus (D4, densidade 4) no arrasto,
 * no calor e no paraquedas; Mercúrio sem ar; a zona de espaço de cada um (saída e entrada com histerese) e a temperatura registrada.
 */
class VenusMercurySurfaceTest {
    private static final BodyPhysics VENUS = BodyPhysics.of(SolarSystem.VENUS);
    private static final BodyPhysics MERCURY = BodyPhysics.of(SolarSystem.MERCURY);
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);

    @Test
    void theBodiesUseTheCatalogPlanets() {
        assertSame(Planets.VENUS, SolarSystem.VENUS.planet());
        assertSame(Planets.MERCURY, SolarSystem.MERCURY.planet());
        assertEquals(0.903, Planets.VENUS.surfaceGravity(), 0.0);
        assertEquals(0.377, Planets.MERCURY.surfaceGravity(), 0.0);
        assertEquals(622_528, Planets.VENUS.circumferenceBlocks());
        assertEquals(250_944, Planets.MERCURY.circumferenceBlocks());
    }

    @Test
    void theDayLengthsOfThePhysicsMatchTheJson() {
        assertEquals(SolarSystem.VENUS_DAY_TICKS, Planets.spec(Planets.VENUS).dayLengthTicks(), 0.0);
        assertEquals(SolarSystem.MERCURY_DAY_TICKS, Planets.spec(Planets.MERCURY).dayLengthTicks(), 0.0);
    }

    @Test
    void venusAirIsFourTimesTheEarthsAtTheGroundAndThinsOutWithAltitude() {
        assertEquals(4.0, VENUS.surfaceDensity(), 0.0);
        assertEquals(4.0, VENUS.dragDensity(0.0), 1e-12);
        assertEquals(4.0, VENUS.dragDensity(300.0), 1e-12, "cheia até a altitude base");
        double mid = VENUS.dragDensity(1_650.0);
        assertTrue(mid > 0.0 && mid < 4.0, "densidade em 1.650 = " + mid);
        assertEquals(0.0, VENUS.dragDensity(3_000.0), 1e-12, "sem ar na espessura");
        assertEquals(0.0, VENUS.dragDensity(5_000.0), 1e-12);
        // a curva só desce
        double prev = Double.MAX_VALUE;
        for (double alt = 0; alt <= 3_000; alt += 100) {
            double d = VENUS.dragDensity(alt);
            assertTrue(d <= prev + 1e-12, "densidade sobe em " + alt);
            prev = d;
        }
        assertEquals(1.0, EARTH.dragDensity(0.0), 1e-12);
        assertEquals(4.0, VENUS.dragDensity(0.0) / EARTH.dragDensity(0.0), 1e-12);
    }

    @Test
    void venusDragIsFourTimesTheEarthsForTheSameRocketAndSpeed() {
        double k0 = 0.01;
        V3 v = new V3(0, 0, 10);
        double earth = FlightIntegrator.applyDrag(v, k0, EARTH.dragDensity(0.0)).length();
        double venus = FlightIntegrator.applyDrag(v, k0, VENUS.dragDensity(0.0)).length();
        assertTrue(venus < earth, "mais arrasto em Vênus");
        // 1/(1 + k·ρ·v): com ρ 4 o desconto de 1 tick é o de ρ 1 com o k0 quadruplicado
        assertEquals(FlightIntegrator.applyDrag(v, 4.0 * k0, 1.0).length(), venus, 1e-12);
    }

    @Test
    void theParachuteLandsSoftlyOnVenusAndSlowerThanOnEarth() {
        double k0 = FlightConstants.G0 / (FlightConstants.PARACHUTE_TERMINAL_SPEED * FlightConstants.PARACHUTE_TERMINAL_SPEED);
        double terminal = Math.sqrt(VENUS.surfaceGravity() / (k0 * VENUS.dragDensity(0.0)));
        assertEquals(0.2375, terminal, 0.002, "velocidade terminal com o paraquedas em Vênus");
        assertTrue(terminal < FlightConstants.LANDING_MAX_VERTICAL);
        assertTrue(terminal < FlightConstants.PARACHUTE_TERMINAL_SPEED, "mais lento que na Terra (0,5 b/t)");
    }

    @Test
    void theParachuteOpensInVenusAirAndNotInMercurysVacuum() {
        assertTrue(FlightIntegrator.canDeployParachute(VENUS.dragDensity(100.0), 5.0));
        assertFalse(FlightIntegrator.canDeployParachute(MERCURY.dragDensity(0.0), 5.0));
        assertFalse(FlightIntegrator.canDeployParachute(VENUS.dragDensity(100.0), 20.0), "rápido demais");
    }

    @Test
    void mercuryHasNoAir() {
        assertFalse(MERCURY.atmosphere().present());
        assertEquals(0.0, MERCURY.dragDensity(0.0), 0.0);
        assertEquals(0.0, MERCURY.dragDensity(500.0), 0.0);
        assertTrue(VENUS.atmosphere().present());
        assertFalse(Planets.spec(Planets.VENUS).atmosphere().air().orElseThrow().breathable());
    }

    @Test
    void heatGrowsWithVenusDensityAtTheSameSpeed() {
        double earth = FlightIntegrator.stepHeat(0.0, EARTH.dragDensity(0.0), 60.0);
        double venus = FlightIntegrator.stepHeat(0.0, VENUS.dragDensity(0.0), 60.0);
        assertTrue(venus > earth, "calor " + venus + " contra " + earth);
        assertEquals(0.0, FlightIntegrator.stepHeat(0.0, MERCURY.dragDensity(0.0), 60.0), 0.0);
    }

    @Test
    void theSpaceZoneOfEachBodyScalesWithItsRadius() {
        assertEquals(5_000.0, Zones.exitAltitude(Planets.EARTH), 1e-9);
        assertEquals(5_000.0 * Planets.VENUS.radius() / Planets.EARTH.radius(), Zones.exitAltitude(Planets.VENUS), 1e-9);
        assertEquals(4_749.0, Zones.exitAltitude(Planets.VENUS), 2.0);
        assertEquals(1_914.0, Zones.exitAltitude(Planets.MERCURY), 2.0);
        assertEquals(Zones.exitAltitude(Planets.VENUS), VENUS.exitAltitude(), 1e-9);
        assertEquals(Zones.exitAltitude(Planets.MERCURY), MERCURY.exitAltitude(), 1e-9);
        // a zona cabe na esfera de influência, e a atmosfera de Vênus cabe na zona
        assertTrue(VENUS.exitAltitude() < VENUS.soiRadius());
        assertTrue(MERCURY.exitAltitude() < MERCURY.soiRadius());
        assertTrue(Planets.spec(Planets.VENUS).atmosphere().air().orElseThrow().thickness() < VENUS.exitAltitude());
    }

    @Test
    void crossingTheZoneBoundaryHasHysteresis() {
        for (SolarSystem.Body body : new SolarSystem.Body[] {SolarSystem.VENUS, SolarSystem.MERCURY}) {
            double exit = Zones.exitAltitude(body.planet());
            int sea = body.planet().seaLevel();
            assertFalse(Zones.shouldLeave(body.planet(), sea + exit - 1.0), body.planet().id().toString());
            assertTrue(Zones.shouldLeave(body.planet(), sea + exit + 1.0), body.planet().id().toString());
            double clock = 123_456.0;
            double[] c = new double[3];
            body.positionAt(clock, c);
            V3 center = V3.of(c);
            double radius = body.planet().radius();
            assertSame(body, Zones.shouldEnter(clock, center.plus(new V3(radius + 100.0, 0, 0))));
            assertSame(body, Zones.shouldEnter(clock, center.plus(new V3(radius + 0.79 * exit, 0, 0))));
            // entre 0,8 e 1 da altitude de saída o foguete que está no espaço NÃO entra (histerese)
            assertNull(Zones.shouldEnter(clock, center.plus(new V3(radius + 0.9 * exit, 0, 0))));
            assertNull(Zones.shouldEnter(clock, center.plus(new V3(radius + 1.5 * exit, 0, 0))));
        }
    }

    @Test
    void surfaceTemperaturesAreRecorded() {
        var venus = Planets.spec(Planets.VENUS).temperature().orElseThrow();
        assertEquals(464.0, venus.day(), 0.0);
        assertEquals(464.0, venus.night(), 0.0);
        var mercury = Planets.spec(Planets.MERCURY).temperature().orElseThrow();
        assertEquals(430.0, mercury.day(), 0.0);
        assertEquals(-180.0, mercury.night(), 0.0);
        assertTrue(Planets.spec(Planets.MARS).temperature().isEmpty());
    }

    @Test
    void theSunLooksBiggerFromMercuryThanFromVenusAndTheEarth() {
        double mercury = SpaceSun.sunScaleOf(SolarSystem.MERCURY);
        double venus = SpaceSun.sunScaleOf(SolarSystem.VENUS);
        assertTrue(mercury > venus && venus > 1.0, "Mercúrio " + mercury + ", Vênus " + venus);
        assertEquals(1.0, SpaceSun.sunScaleOf(SolarSystem.EARTH), 0.0);
        assertEquals(1.0, SpaceSun.sunScaleOf(SolarSystem.MARS), 0.0);
        assertEquals(1.0, SpaceSun.sunScaleOf(SolarSystem.MOON), 0.0);
    }
}
