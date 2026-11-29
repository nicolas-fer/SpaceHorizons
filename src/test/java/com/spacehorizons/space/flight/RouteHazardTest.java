package com.spacehorizons.space.flight;

import com.spacehorizons.space.SolarSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RouteHazardTest {
    @Test
    void detectsVenusCrossingBeforeMercuryAndCleanRoute() {
        Planner mercury = Planner.EARTH_TO_MERCURY;
        double clock = 10_000.0;
        V3 venusPos = SoiTracker.position(SolarSystem.VENUS, clock + 1_000.0);
        V3 r0 = venusPos.plus(new V3(BodyPhysics.of(SolarSystem.VENUS).soiEnterRadius() * 1.5, 0.0, 0.0));
        V3 vTowardVenus = venusPos.minus(r0).times(1.0 / 1_000.0);
        FlightState crossing = new FlightState(SolarSystem.SUN, r0, vTowardVenus, FuelLoad.EMPTY, 0.0, 0.0);

        long t0 = System.nanoTime();
        RouteHazard.Hazard h = RouteHazard.firstHazard(mercury, crossing, clock, 120_000.0, false);
        long dtNs = System.nanoTime() - t0;
        System.out.printf("RouteHazard.firstHazard cost: %.3f ms%n", dtNs / 1_000_000.0);

        assertNotNull(h, "Rota em direção a Vênus deve acusar cruzamento de esfera");
        assertEquals(SolarSystem.VENUS, h.body());

        // Rota na direção oposta (para fora do sistema solar) não cruza Vênus
        FlightState clean = new FlightState(SolarSystem.SUN, r0, r0.unit().times(50.0), FuelLoad.EMPTY, 0.0, 0.0);
        RouteHazard.Hazard cleanHazard = RouteHazard.firstHazard(mercury, clean, clock, 80_000.0, false);
        assertNull(cleanHazard, "Rota limpa não deve acusar cruzamento");
    }

    @Test
    void planTransferTicksMatchesArrivalWithinTwoPercentWhenBurnNow() {
        Planner mercury = Planner.EARTH_TO_MERCURY;
        BodyPhysics earth = BodyPhysics.of(SolarSystem.EARTH);
        double r = earth.radius() + 5_600.0;
        double v = Math.sqrt(earth.mu() / r);
        // Procura um clock onde burnNow seja true
        for (double clock = 0.0; clock < 300_000.0; clock += 1_000.0) {
            FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0.0, 0.0), new V3(0.0, 0.0, -v), FuelLoad.EMPTY, 0.0, 0.0);
            Planner.Plan plan = mercury.plan(s, clock, 1.0);
            if (plan.usable() && plan.burnNow()) {
                FlightState postBurn = s.withRV(s.r(), s.v().plus(s.v().unit().times(plan.injectionDeltaV())));
                Planner.Arrival arrival = mercury.arrival(postBurn, clock, mercury.horizon());
                if (arrival != null) {
                    double relDiff = Math.abs(plan.transferTicks() - arrival.ticksToEntry()) / arrival.ticksToEntry();
                    assertTrue(relDiff <= 0.02, "transferTicks (" + plan.transferTicks() + ") deve bater com arrival ("
                            + arrival.ticksToEntry() + ") em até 2%");
                    return;
                }
            }
        }
    }

    @Test
    void plannerOriginIsNotFlaggedAsHazard() {
        Planner mars = Planner.EARTH_TO_MARS;
        double clock = 10_000.0;
        V3 earthPos = SoiTracker.position(mars.origin(), clock + 1_000.0);
        V3 r0 = earthPos.plus(new V3(BodyPhysics.of(mars.origin()).soiEnterRadius() * 1.5, 0.0, 0.0));
        V3 vTowardOrigin = earthPos.minus(r0).times(1.0 / 1_000.0);
        FlightState towardOrigin = new FlightState(SolarSystem.SUN, r0, vTowardOrigin, FuelLoad.EMPTY, 0.0, 0.0);

        RouteHazard.Hazard h = RouteHazard.firstHazard(mars, towardOrigin, clock, 5_000.0, false);
        assertNull(h, "A origem do Planner não deve ser apontada como perigo");
    }
}
