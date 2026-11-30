package com.spacehorizons.ship.spike.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.spacehorizons.ship.ShipCensus;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipSpecs;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.TransferPlanner;
import com.spacehorizons.space.flight.V3;

class AssistedFlightPilotTest {
    private static final ShipCensus TEST_SHIP_CENSUS = new ShipCensus(1, 4, 8, 400, 3, 4, 6_500);
    private static final RocketStats TEST_SHIP_STATS = ShipSpecs.statsFor(TEST_SHIP_CENSUS);
    private static final ShipCensus LUNAR_SHIP_CENSUS = new ShipCensus(1, 4, 32, 400, 3, 4, 6_500);
    private static final RocketStats STATS = ShipSpecs.statsFor(LUNAR_SHIP_CENSUS);
    private static final BodyPhysics MOON = BodyPhysics.of(SolarSystem.MOON);
    private static final int MAX_TICKS = 100_000;

    private record SimulationResult(
            boolean arrived,
            boolean refused,
            double missingDv,
            int ticks,
            double deltaVSpent,
            double lunarPeriapsisAltitude,
            double finalFuelMb) {
    }

    private static SimulationResult runSimulation(double startClock, double initialFuelMb, RocketStats stats) {
        ShipFlight.State state = ShipFlight.testState(startClock, initialFuelMb);
        AssistedFlightPilot pilot = new AssistedFlightPilot(SolarSystem.MOON, stats);
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            double clock = startClock + tick;
            ShipFlight.Command cmd = pilot.step(state, clock, 1.0);
            if (pilot.isRefused()) {
                System.out.printf(Locale.ROOT, "  REFUSED: required=%.3f, available=%.3f, missing=%.3f%n",
                        pilot.refusedRequiredDv(), pilot.refusedAvailableDv(), pilot.refusedMissingDv());
                return new SimulationResult(false, true, pilot.refusedMissingDv(), tick, 0.0, Double.NaN, state.fuelMb());
            }
            state = ShipFlight.step(state, cmd, stats, clock, 1.0);
            if (state.orbit().body() == SolarSystem.MOON) {
                Orbit lunarOrbit = Orbit.fromState(MOON.mu(), state.orbit().r(), state.orbit().v(), V3.ZERO);
                double periapsisAlt = lunarOrbit.periapsis() - MOON.radius();
                return new SimulationResult(true, false, 0.0, tick + 1, pilot.totalDeltaVSpent(), periapsisAlt, state.fuelMb());
            }
        }
        return new SimulationResult(false, false, 0.0, MAX_TICKS, pilot.totalDeltaVSpent(), Double.NaN, state.fuelMb());
    }

    private static double findOpenWindowClock(double startClock) {
        for (int t = 0; t < 20_000; t += 10) {
            double clock = startClock + t;
            ShipFlight.State s = ShipFlight.testState(clock, STATS.fuelCapacityMb());
            TransferPlanner.Plan plan = TransferPlanner.moon(s.orbit(), clock, 1.0);
            if (plan != null && plan.usable() && plan.burnNow()) {
                return clock;
            }
        }
        return startClock;
    }

    @Test
    void testShipStats() {
        double testDv = TEST_SHIP_STATS.deltaV(TEST_SHIP_STATS.fuelCapacityMb());
        double lunarDv = STATS.deltaV(STATS.fuelCapacityMb());
        System.out.printf(Locale.ROOT, "TestShip (8 tanks): dryMass=%.2f t, fuelCap=%.0f mB, deltaV=%.3f b/t%n",
                TEST_SHIP_STATS.dryMassT(), TEST_SHIP_STATS.fuelCapacityMb(), testDv);
        System.out.printf(Locale.ROOT, "LunarShip (16 tanks): dryMass=%.2f t, fuelCap=%.0f mB, deltaV=%.3f b/t%n",
                STATS.dryMassT(), STATS.fuelCapacityMb(), lunarDv);
        assertTrue(testDv > 11.0 && testDv < 14.0, "Expected test ship deltaV around 12.2 b/t, got " + testDv);
        assertTrue(lunarDv > 25.0, "Expected lunar ship deltaV > 25 b/t, got " + lunarDv);
    }

    @Test
    void case1OpenWindow() {
        double openClock = findOpenWindowClock(5_000.0);
        SimulationResult res = runSimulation(openClock, STATS.fuelCapacityMb(), STATS);
        System.out.printf(Locale.ROOT, "CASE 1 (Open Window, clock=%.0f): arrived=%s, ticks=%d, dvSpent=%.3f, periapsis=%.1f, fuel=%.1f%n",
                openClock, res.arrived(), res.ticks(), res.deltaVSpent(), res.lunarPeriapsisAltitude(), res.finalFuelMb());
        assertTrue(res.arrived(), "Should arrive at Moon SOI");
        assertTrue(res.lunarPeriapsisAltitude() > 0.0, "Periapsis should be above ground: " + res.lunarPeriapsisAltitude());
        assertTrue(res.finalFuelMb() > 0.0, "Final fuel should be > 0: " + res.finalFuelMb());
    }

    @Test
    void case2MoonInTheWay() {
        double clock = 5_000.0;
        SimulationResult res = runSimulation(clock, STATS.fuelCapacityMb(), STATS);
        System.out.printf(Locale.ROOT, "CASE 2 (Moon in the Way, clock=%.0f): arrived=%s, ticks=%d, dvSpent=%.3f, periapsis=%.1f, fuel=%.1f%n",
                clock, res.arrived(), res.ticks(), res.deltaVSpent(), res.lunarPeriapsisAltitude(), res.finalFuelMb());
        assertTrue(res.arrived(), "Should arrive at Moon SOI");
        assertTrue(res.lunarPeriapsisAltitude() > 0.0, "Periapsis should be above ground: " + res.lunarPeriapsisAltitude());
        assertTrue(res.finalFuelMb() > 0.0, "Final fuel should be > 0: " + res.finalFuelMb());
    }

    @Test
    void case3FuelAtLimit() {
        double openClock = findOpenWindowClock(5_000.0);
        double limitFuel = 110_000.0;
        SimulationResult res = runSimulation(openClock, limitFuel, STATS);
        System.out.printf(Locale.ROOT, "CASE 3 (Fuel at Limit, clock=%.0f, fuel0=%.0f): arrived=%s, refused=%s, ticks=%d, dvSpent=%.3f, periapsis=%.1f, fuel=%.1f%n",
                openClock, limitFuel, res.arrived(), res.refused(), res.ticks(), res.deltaVSpent(), res.lunarPeriapsisAltitude(), res.finalFuelMb());
        assertFalse(res.refused(), "Should not refuse at limit fuel");
        assertTrue(res.arrived(), "Should arrive at Moon SOI");
        assertTrue(res.lunarPeriapsisAltitude() > 0.0, "Periapsis should be above ground: " + res.lunarPeriapsisAltitude());
        assertTrue(res.finalFuelMb() > 0.0, "Final fuel should be > 0: " + res.finalFuelMb());
    }

    @Test
    void case4InsufficientFuelRefusedBeforeBurn() {
        double openClock = findOpenWindowClock(5_000.0);
        double lowFuel = TEST_SHIP_STATS.fuelCapacityMb();
        SimulationResult res = runSimulation(openClock, lowFuel, TEST_SHIP_STATS);
        System.out.printf(Locale.ROOT, "CASE 4 (Insufficient Fuel, clock=%.0f, fuel0=%.0f): refused=%s, missingDv=%.3f, ticks=%d, fuel=%.1f%n",
                openClock, lowFuel, res.refused(), res.missingDv(), res.ticks(), res.finalFuelMb());
        assertTrue(res.refused(), "Should refuse before burning");
        assertTrue(res.missingDv() > 0.0, "Should report missing deltaV > 0");
        assertEquals(0, res.ticks(), "Should refuse at tick 0 before any burn");
        assertEquals(lowFuel, res.finalFuelMb(), 1.0e-6, "No fuel should be burned");
    }
}
