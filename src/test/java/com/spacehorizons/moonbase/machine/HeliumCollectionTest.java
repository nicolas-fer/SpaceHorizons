package com.spacehorizons.moonbase.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightConstants;

/** A regra do coletor de hélio-3 (D12): onde coleta (órbita baixa de Júpiter, e só ali) e a taxa, o custo e o tanque. */
class HeliumCollectionTest {
    private static final double LOW_ORBIT = 5_000.0;

    @Test
    void collectsInLowJupiterOrbit() {
        assertTrue(HeliumCollection.collects(SolarSystem.JUPITER, LOW_ORBIT), "a órbita baixa do plano (5.000) coleta");
        assertTrue(HeliumCollection.collects(SolarSystem.JUPITER, 0.0), "rente ao raio ainda é atmosfera");
    }

    @Test
    void ceilingIsTheBodyExitAltitudeScaledByRadius() {
        double expected = FlightConstants.EXIT_ALTITUDE_EARTH * SolarSystem.JUPITER.planet().radius() / SolarSystem.EARTH.planet().radius();
        assertEquals(expected, HeliumCollection.ceilingAltitude(), 1.0e-6);
        assertEquals(BodyPhysics.of(SolarSystem.JUPITER).exitAltitude(), HeliumCollection.ceilingAltitude(), 0.0);
        assertTrue(HeliumCollection.ceilingAltitude() > LOW_ORBIT, "a órbita baixa do plano cabe");
        assertEquals(15_000.0, HeliumCollection.ceilingAltitude(), 100.0, "3 raios da Terra x 5.000");
    }

    @Test
    void doesNotCollectAboveTheCeilingOrBelowTheSurface() {
        double ceiling = HeliumCollection.ceilingAltitude();
        assertTrue(HeliumCollection.collects(SolarSystem.JUPITER, ceiling));
        assertFalse(HeliumCollection.collects(SolarSystem.JUPITER, ceiling + 1.0));
        assertFalse(HeliumCollection.collects(SolarSystem.JUPITER, 200_000.0), "cruzeiro alto dentro da esfera de Júpiter");
        assertFalse(HeliumCollection.collects(SolarSystem.JUPITER, -1.0), "abaixo do raio não é órbita");
    }

    @Test
    void collectsInLowSaturnOrbit() {
        assertTrue(HeliumCollection.collects(SolarSystem.SATURN, LOW_ORBIT), "a órbita baixa de Saturno (5.000) coleta");
        assertTrue(HeliumCollection.collects(SolarSystem.SATURN, 0.0), "rente ao raio de Saturno ainda é atmosfera");
        double saturnCeiling = HeliumCollection.ceilingAltitude(SolarSystem.SATURN);
        assertEquals(12_500.0, saturnCeiling, 100.0, "2,5 raios da Terra x 5.000");
        assertTrue(HeliumCollection.collects(SolarSystem.SATURN, saturnCeiling));
        assertFalse(HeliumCollection.collects(SolarSystem.SATURN, saturnCeiling + 1.0));
        assertFalse(HeliumCollection.collects(SolarSystem.SATURN, -1.0));
    }

    @Test
    void doesNotCollectAnywhereButJupiterAndSaturn() {
        for (SolarSystem.Body body : SolarSystem.BODIES) {
            if (body != SolarSystem.JUPITER && body != SolarSystem.SATURN) {
                assertFalse(HeliumCollection.collects(body, LOW_ORBIT), body.planet().id() + " não tem coleta");
            }
        }
        assertFalse(HeliumCollection.collects(SolarSystem.EARTH, LOW_ORBIT));
        assertFalse(HeliumCollection.collects(SolarSystem.IO, LOW_ORBIT), "dentro da esfera de uma lua o corpo dominante é a lua");
        assertFalse(HeliumCollection.collects(SolarSystem.TITAN, LOW_ORBIT), "dentro da esfera de Titã o corpo dominante é Titã");
        assertFalse(HeliumCollection.collects(SolarSystem.SUN, LOW_ORBIT), "cruzeiro entre planetas");
    }

    @Test
    void workingTickGainsTheRateAndSpendsThePower() {
        HeliumCollection.Step step = HeliumCollection.advance(true, 100, 1_000);
        assertEquals(MachineStatus.WORKING, step.status());
        assertEquals(100 + HeliumCollection.PER_TICK_MB, step.tankMb());
        assertEquals(1_000 - HeliumCollection.POWER_PER_TICK, step.energy());
        assertEquals(HeliumCollection.PER_TICK_MB, step.gained());
    }

    @Test
    void outsideTheZoneNothingChanges() {
        HeliumCollection.Step step = HeliumCollection.advance(false, 100, 1_000);
        assertEquals(MachineStatus.WRONG_PLANET, step.status());
        assertEquals(100, step.tankMb());
        assertEquals(1_000, step.energy(), "não gasta energia fora de Júpiter");
        assertEquals(0, step.gained());
    }

    @Test
    void withoutPowerNothingIsCollected() {
        HeliumCollection.Step step = HeliumCollection.advance(true, 100, HeliumCollection.POWER_PER_TICK - 1);
        assertEquals(MachineStatus.NO_POWER, step.status());
        assertEquals(100, step.tankMb());
        assertEquals(HeliumCollection.POWER_PER_TICK - 1, step.energy());
    }

    @Test
    void fullTankStopsAndNeverOverflows() {
        assertEquals(MachineStatus.OUTPUT_FULL, HeliumCollection.advance(true, HeliumCollection.TANK_CAPACITY_MB, 1_000).status());
        HeliumCollection.Step last = HeliumCollection.advance(true, HeliumCollection.TANK_CAPACITY_MB - 1, 1_000);
        assertEquals(HeliumCollection.TANK_CAPACITY_MB, last.tankMb(), "só entra o que cabe");
        assertEquals(1, last.gained());
    }

    @Test
    void rateOverATankFill() {
        int tank = 0;
        int energy = EnergyMathCapacity.BIG;
        int ticks = 0;
        while (tank < 1_000) {
            HeliumCollection.Step step = HeliumCollection.advance(true, tank, energy);
            tank = step.tankMb();
            energy = step.energy();
            ticks++;
        }
        assertEquals(1_000 / HeliumCollection.PER_TICK_MB, ticks, "um galão (1.000 mB) pede 500 ticks");
        assertEquals(EnergyMathCapacity.BIG - ticks * HeliumCollection.POWER_PER_TICK, energy);
    }

    /** Uma bateria grande o bastante para não faltar energia no teste de taxa. */
    private static final class EnergyMathCapacity {
        static final int BIG = 1_000_000;
    }
}
