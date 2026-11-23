package com.spacehorizons.ship;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.Zones;

class ShipAscentTest {
    private static final PlanetDefinition EARTH = SolarSystem.EARTH.planet();

    @Test
    void leavesEarlyAt1500AboveTerrain() {
        double terrain = EARTH.seaLevel() + 100.0;
        double y = terrain + 1500.0;
        assertTrue(ShipAscent.shouldLeave(EARTH, y, terrain));
    }

    @Test
    void doesNotLeaveBelowAltitudeFloor() {
        double terrain = EARTH.seaLevel() - 1000.0;
        double y = EARTH.seaLevel() + 900.0;
        assertFalse(ShipAscent.shouldLeave(EARTH, y, terrain));
    }

    @Test
    void alwaysLeavesAtAbsoluteExitAltitude() {
        double y = Zones.exitAltitude(EARTH) + EARTH.seaLevel() + 1.0;
        double terrain = y - 100.0;
        assertTrue(ShipAscent.shouldLeave(EARTH, y, terrain));
    }
}
