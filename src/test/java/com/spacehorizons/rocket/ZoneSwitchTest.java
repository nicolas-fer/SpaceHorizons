package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.flight.FrameBridge.Local;

/**
 * As regras da troca de dimensão: entrar devagar a 1.200 sobre o terreno (ou à força a 600), sair cedo se rápido e alto,
 * histerese em velocidade e em altura.
 */
class ZoneSwitchTest {
    @Test
    void horizontalSpeedIgnoresTheVerticalComponent() {
        assertEquals(5.0, ZoneSwitch.horizontalSpeed(new Local(0, 0, 0, 3.0, -90.0, 4.0)), 1e-12);
    }

    @Test
    void theEnterHeightsAre1200AndForced600OnEarthAndScaleWithTheBody() {
        assertEquals(1_200.0, ZoneSwitch.enterHeight(Planets.EARTH), 1e-9);
        assertEquals(600.0, ZoneSwitch.forceEnterHeight(Planets.EARTH), 1e-9);
        assertEquals(300.0, ZoneSwitch.enterHeight(Planets.MOON), 1e-9);
        assertEquals(150.0, ZoneSwitch.forceEnterHeight(Planets.MOON), 1e-9);
    }

    @Test
    void aSlowRocketOnlyEntersBelow1200AboveTheTerrain() {
        assertFalse(ZoneSwitch.canEnter(Planets.EARTH, 3_900.0, 0.0), "a 3.900 ainda fica no espaço");
        assertFalse(ZoneSwitch.canEnter(Planets.EARTH, 1_200.1, 0.0));
        assertTrue(ZoneSwitch.canEnter(Planets.EARTH, 1_200.0, 0.0));
        assertTrue(ZoneSwitch.canEnter(Planets.EARTH, 1_200.0, ZoneSwitch.ENTER_MAX_HORIZONTAL));
        assertFalse(ZoneSwitch.canEnter(Planets.EARTH, 1_200.0, ZoneSwitch.ENTER_MAX_HORIZONTAL + 0.1));
    }

    @Test
    void aFastRocketIsForcedInBelow600AboveTheTerrain() {
        assertFalse(ZoneSwitch.canEnter(Planets.EARTH, 600.1, 90.0));
        assertTrue(ZoneSwitch.canEnter(Planets.EARTH, 600.0, 90.0));
        assertTrue(ZoneSwitch.canEnter(Planets.EARTH, -5.0, 90.0));
    }

    @Test
    void leavesEarlyOnlyWhenHighAndWellAboveTheTerrain() {
        double h = ZoneSwitch.leaveHeight(Planets.EARTH);
        assertEquals(1_500.0, h, 1e-9);
        assertTrue(ZoneSwitch.shouldLeaveEarly(Planets.EARTH, 1_500.0, h), "em qualquer velocidade");
        assertFalse(ZoneSwitch.shouldLeaveEarly(Planets.EARTH, 999.0, h), "baixo (altitude) não sai");
        assertFalse(ZoneSwitch.shouldLeaveEarly(Planets.EARTH, 1_500.0, h - 1.0), "perto do terreno não sai");
        assertTrue(ZoneSwitch.mayLeaveEarly(Planets.EARTH, 1_000.0));
        assertFalse(ZoneSwitch.mayLeaveEarly(Planets.EARTH, 999.0));
    }

    @Test
    void thereIsAGapBetweenTheLeaveAndEnterHeightsSoTheRocketDoesNotFlipFlop() {
        for (var planet : new com.spacehorizons.planet.PlanetDefinition[] {Planets.EARTH, Planets.MARS, Planets.MOON}) {
            double enter = ZoneSwitch.enterHeight(planet);
            double leave = ZoneSwitch.leaveHeight(planet);
            assertTrue(enter < leave, planet.id().toString());
            // entre as duas, nem sai (já está dentro) nem entra devagar (já está fora)
            double between = (enter + leave) / 2.0;
            assertFalse(ZoneSwitch.shouldLeaveEarly(planet, com.spacehorizons.space.flight.Zones.exitAltitude(planet), between), planet.id().toString());
            assertFalse(ZoneSwitch.canEnter(planet, between, 0.0), planet.id().toString());
            // quem acabou de sair na altura mínima não volta na hora
            assertFalse(ZoneSwitch.canEnter(planet, leave, 0.0), planet.id().toString());
        }
    }

    @Test
    void leaveHeightsOfTheBodiesMatchThePlan() {
        assertEquals(1_500.0, ZoneSwitch.leaveHeight(Planets.EARTH), 1e-9);
        assertEquals(375.0, ZoneSwitch.leaveHeight(Planets.MOON), 1e-9);
        // Marte ~800 (o plano diz "~")
        assertEquals(800.0, ZoneSwitch.leaveHeight(Planets.MARS), 100.0);
    }

    @Test
    void theAltitudeFloorNeverDominatesTheHeightAboveTerrainSoTheLeaveDoesNotDependOnTheSpeed() {
        // sobre terreno ao nível do mar, a altura de saída já passa do piso de altitude: quem manda é a altura sobre o terreno
        for (var planet : new com.spacehorizons.planet.PlanetDefinition[] {Planets.EARTH, Planets.MARS, Planets.MOON}) {
            double floor = ZoneSwitch.LEAVE_MIN_ALTITUDE_FRACTION * com.spacehorizons.space.flight.Zones.exitAltitude(planet);
            assertTrue(ZoneSwitch.leaveHeight(planet) >= floor, planet.id().toString());
            assertTrue(ZoneSwitch.leaveHeight(planet) < com.spacehorizons.space.flight.Zones.exitAltitude(planet), planet.id().toString());
        }
    }

    @Test
    void aRocketForcedInFastDoesNotLeaveRightAway() {
        // entrou à força a 600 sobre o terreno, rápido: a saída antecipada só vale acima de 1.500 sobre o terreno
        for (double height = 0.0; height < ZoneSwitch.leaveHeight(Planets.EARTH); height += 50.0) {
            assertFalse(ZoneSwitch.shouldLeaveEarly(Planets.EARTH, 1_200.0 + height, height), "altura " + height);
        }
    }

    @Test
    void preloadsOnlyAtLoadableSpeeds() {
        assertTrue(ZoneSwitch.shouldPreload(10.0));
        assertTrue(ZoneSwitch.shouldPreload(50.0));
        assertFalse(ZoneSwitch.shouldPreload(50.1));
        assertFalse(ZoneSwitch.shouldPreload(90.0));
    }
}
