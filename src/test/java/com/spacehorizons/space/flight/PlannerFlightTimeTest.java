package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

class PlannerFlightTimeTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final double R0 = EARTH.radius() + 5_600.0;
    private static final double PERIAPSIS_ALT = 3_400.0;

    private record BurnWindow(FlightState state, double clock, Planner.Plan plan) {
    }

    private static FlightState leo(double psi) {
        V3 pos = new V3(R0 * Math.cos(psi), 0.0, R0 * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(R0)), 0.0, 0.0);
    }

    private static BurnWindow findBurnNow(Planner planner, FlightState initial, double startClock, int maxSteps) {
        FlightState state = initial;
        double clock = startClock;
        for (int step = 0; step < maxSteps; step++) {
            Planner.Plan plan = planner.plan(state, clock);
            if (plan.usable() && plan.burnNow()) {
                return new BurnWindow(state, clock, plan);
            }
            double dt = 10.0;
            if (plan.usable() && Double.isFinite(plan.timeToWindowTicks()) && plan.timeToWindowTicks() > 1.0) {
                dt = plan.timeToWindowTicks();
            }
            Kepler.State next = Kepler.propagate(EARTH.mu(), state.r(), state.v(), dt);
            state = new FlightState(SolarSystem.EARTH, next.r(), next.v(), 0.0, 0.0);
            clock += dt;
        }
        fail("Janela burnNow não encontrada em " + maxSteps + " passos para " + planner.destination());
        return null;
    }

    private static void assertTransferMatchesArrival(Planner planner, BurnWindow w, String label) {
        V3 vBurn = w.state().v().times(1.0 + w.plan().injectionDeltaV() / w.state().v().length());
        FlightState burned = new FlightState(SolarSystem.EARTH, w.state().r(), vBurn, 0.0, 0.0);
        Planner.Arrival arrival = planner.arrival(burned, w.clock(), planner.horizon());
        assertNotNull(arrival, label + ": arrival nulo em clock=" + w.clock());
        double relDiff = Math.abs(w.plan().transferTicks() - arrival.ticksToEntry()) / arrival.ticksToEntry();
        assertTrue(relDiff <= 0.02,
                String.format(Locale.ROOT, "%s: transferTicks=%.1f vs ticksToEntry=%.1f (desvio=%.2f%%)",
                        label, w.plan().transferTicks(), arrival.ticksToEntry(), relDiff * 100.0));
    }

    @Test
    void tempoDeVooDepoisDaInjecaoBateComArrival() {
        BurnWindow mars = findBurnNow(Planner.EARTH_TO_MARS, leo(0.0), 0.0, 200);
        assertTransferMatchesArrival(Planner.EARTH_TO_MARS, mars, "Marte");

        BurnWindow venus = findBurnNow(Planner.EARTH_TO_VENUS, leo(0.0), 0.0, 200);
        assertTransferMatchesArrival(Planner.EARTH_TO_VENUS, venus, "Vênus");

        BurnWindow merc1 = findBurnNow(Planner.EARTH_TO_MERCURY, leo(0.0), 0.0, 200);
        assertTransferMatchesArrival(Planner.EARTH_TO_MERCURY, merc1, "Mercúrio-1");

        BurnWindow merc2 = null;
        boolean firstIsShort = merc1.plan().transferTicks() < 95_000.0;
        for (int deg = 0; deg < 360 && merc2 == null; deg += 30) {
            double startClock = merc1.clock() + 1_000.0;
            for (int attempt = 0; attempt < 20; attempt++) {
                BurnWindow candidate = findBurnNow(Planner.EARTH_TO_MERCURY, leo(Math.toRadians(deg)), startClock, 200);
                boolean candidateIsShort = candidate.plan().transferTicks() < 95_000.0;
                if (firstIsShort != candidateIsShort) {
                    merc2 = candidate;
                    break;
                }
                startClock = candidate.clock() + 1_000.0;
            }
        }
        assertNotNull(merc2, "Segundo encontro de Mercúrio (~82k vs ~107k ticks) não encontrado");
        assertTransferMatchesArrival(Planner.EARTH_TO_MERCURY, merc2, "Mercúrio-2");
    }

    @Test
    void desvioPreInjecaoMercurio() {
        Planner planner = Planner.EARTH_TO_MERCURY;
        double maxDiffPct = 0.0;
        int measured = 0;
        for (double clock = 0.0; clock < planner.synodicPeriod() && measured < 10; clock += 500.0) {
            FlightState s = leo(0.0);
            Planner.Plan plan = planner.plan(s, clock);
            if (!plan.usable() || plan.burnNow() || !Double.isFinite(plan.timeToWindowTicks()) || plan.timeToWindowTicks() <= 0.0) {
                continue;
            }
            double clockBurn = clock + plan.timeToWindowTicks();
            Kepler.State prop = Kepler.propagate(EARTH.mu(), s.r(), s.v(), plan.timeToWindowTicks());
            FlightState sBurn = new FlightState(SolarSystem.EARTH, prop.r(), prop.v(), 0.0, 0.0);
            double dv = planner.injectionDeltaV(sBurn, clockBurn, PERIAPSIS_ALT, true);
            if (Double.isNaN(dv)) {
                continue;
            }
            V3 vBurn = sBurn.v().times(1.0 + dv / sBurn.v().length());
            FlightState burned = new FlightState(SolarSystem.EARTH, sBurn.r(), vBurn, 0.0, 0.0);
            Planner.Arrival arrival = planner.arrival(burned, clockBurn, planner.horizon());
            if (arrival == null) {
                continue;
            }
            double diffPct = Math.abs(plan.transferTicks() - arrival.ticksToEntry()) / arrival.ticksToEntry() * 100.0;
            if (diffPct > maxDiffPct) {
                maxDiffPct = diffPct;
            }
            measured++;
        }
        assertTrue(measured > 0, "Nenhuma amostra pré-injeção válida encontrada para Mercúrio");
        System.out.printf(Locale.ROOT, "MEDIDA preinjecao=%.2f%%%n", maxDiffPct);
        assertTrue(maxDiffPct <= 10.0, String.format(Locale.ROOT, "Desvio pré-injeção em Mercúrio: %.2f%% (> 10%%)", maxDiffPct));
    }

    @Test
    void custoFirstHazardEInjectionDeltaV() {
        Planner planner = Planner.EARTH_TO_MARS;
        BurnWindow w = findBurnNow(planner, leo(0.0), 0.0, 200);
        FlightState s = w.state();
        double clock = w.clock();
        V3 vBurn = s.v().times(1.0 + w.plan().injectionDeltaV() / s.v().length());
        FlightState postBurnEarth = new FlightState(SolarSystem.EARTH, s.r(), vBurn, 0.0, 0.0);

        double halfTicks = w.plan().transferTicks() * 0.5;
        double[] earthPos = new double[3];
        double[] earthVel = new double[3];
        SolarSystem.EARTH.positionAt(clock, earthPos);
        SolarSystem.EARTH.velocityAt(clock, earthVel);
        V3 rSun = new V3(earthPos[0], earthPos[1], earthPos[2]).plus(s.r());
        V3 vSun = new V3(earthVel[0], earthVel[1], earthVel[2]).plus(vBurn);
        Kepler.State sunHalf = Kepler.propagate(BodyPhysics.of(SolarSystem.SUN).mu(), rSun, vSun, halfTicks);
        FlightState postBurnSun = new FlightState(SolarSystem.SUN, sunHalf.r(), sunHalf.v(), 0.0, 0.0);
        double clockSun = clock + halfTicks;

        for (int i = 0; i < 10; i++) {
            RouteHazard.firstHazard(planner, postBurnEarth, clock, w.plan().transferTicks(), true);
            RouteHazard.firstHazard(planner, postBurnSun, clockSun, halfTicks, true);
            planner.injectionDeltaV(s, clock, PERIAPSIS_ALT, true);
        }

        int runs = 50;
        long t0 = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            RouteHazard.firstHazard(planner, postBurnEarth, clock, w.plan().transferTicks(), true);
        }
        long t1 = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            RouteHazard.firstHazard(planner, postBurnSun, clockSun, halfTicks, true);
        }
        long t2 = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            planner.injectionDeltaV(s, clock, PERIAPSIS_ALT, true);
        }
        long t3 = System.nanoTime();

        double avgEarthMs = (t1 - t0) / (runs * 1_000_000.0);
        double avgSunMs = (t2 - t1) / (runs * 1_000_000.0);
        double avgDvMs = (t3 - t2) / (runs * 1_000_000.0);
        System.out.printf(Locale.ROOT, "MEDIDA firstHazard terra=%.3f ms sol=%.3f ms%n", avgEarthMs, avgSunMs);
        System.out.printf(Locale.ROOT, "MEDIDA injectionDeltaV=%.3f ms%n", avgDvMs);
    }
}
