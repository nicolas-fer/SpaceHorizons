package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/** As rotas do painel (F5): Ceres como destino do sol e as luas de Júpiter encadeando Terra → Júpiter → lua. */
class PlannerRotasTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final double R0 = EARTH.radius() + 5_600.0;

    private static FlightState leo(double psi, double extra) {
        V3 pos = new V3(R0 * Math.cos(psi), 0.0, R0 * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(R0) + extra), 0.0, 0.0);
    }

    private static double clockForPhase(Planner p, double phase) {
        double best = Double.NaN;
        double bestError = Double.POSITIVE_INFINITY;
        for (double c = 0.0; c < p.synodicPeriod(); c += 5.0) {
            double error = Math.abs(Planner.wrapPi(p.phaseAhead(c) - phase));
            if (error < bestError) {
                bestError = error;
                best = c;
            }
        }
        return best;
    }

    @Test
    void asRotasDoPainelNaOrdemDaTeclaDeDestino() {
        List<SolarSystem.Body> targets = Planner.ROUTES.stream().map(Planner.Route::target).toList();
        assertEquals(List.of(SolarSystem.MARS, SolarSystem.VENUS, SolarSystem.MERCURY, SolarSystem.JUPITER, SolarSystem.CERES, SolarSystem.IO,
                SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO, SolarSystem.SATURN, SolarSystem.TITAN, SolarSystem.ENCELADUS), targets);
        assertEquals(Planner.ROUTES.size(), Planner.DESTINATIONS.size());
        assertSame(Planner.EARTH_TO_CERES, Planner.destinationAt(4));
        assertSame(Planner.routeAt(4).first(), Planner.destinationAt(4));
        assertSame(Planner.routeAt(16).target(), Planner.routeAt(4).target(), "o índice dá a volta");
    }

    @Test
    void umaLuaEncadeiaTerraJupiterELua() {
        for (int i = 5; i <= 8; i++) {
            Planner.Route route = Planner.routeAt(i);
            assertTrue(route.viaPlanet());
            assertEquals(2, route.legs().size());
            assertSame(Planner.EARTH_TO_JUPITER, route.legs().get(0));
            Planner moon = route.legs().get(1);
            assertTrue(moon.isMoonLeg());
            assertSame(route.target(), moon.destination());
            assertSame(SolarSystem.JUPITER, moon.destination().parent());
        }
        assertFalse(Planner.routeAt(4).viaPlanet());
        assertEquals(1, Planner.routeAt(0).legs().size());
    }

    @Test
    void oSolverDaInjecaoParaCeresAcertaOPeriastroEmTodoOArcoDeQueima() {
        Planner p = Planner.EARTH_TO_CERES;
        Planner.Table table = p.table(R0);
        BodyPhysics ceres = BodyPhysics.of(SolarSystem.CERES);
        for (double psiDeg = 150.0; psiDeg <= 205.0 + 1.0e-9; psiDeg += 5.0) {
            double ideal = table.needed(Math.toRadians(psiDeg));
            assertTrue(!Double.isNaN(ideal), "fase ideal em ψ = " + psiDeg);
            for (double offset : new double[] {-2.0, 0.0, 2.0}) {
                double clock = clockForPhase(p, ideal + Math.toRadians(offset));
                double dv = p.injectionDeltaV(leo(Math.toRadians(psiDeg), 0.0), clock, 3_400.0, true);
                assertTrue(!Double.isNaN(dv), "sem solução em ψ = " + psiDeg + ", fase " + offset);
                assertEquals(30.64, dv, 0.5, "Δv da injeção");
                Planner.Arrival a = p.arrival(leo(Math.toRadians(psiDeg), dv), clock, p.horizon());
                assertNotNull(a, "chegada em ψ = " + psiDeg);
                assertTrue(a.prograde());
                assertEquals(3_400.0, a.periapsisAltitude(), Planner.AIM_TOLERANCE * (ceres.radius() + 3_400.0));
                assertTrue(a.ticksToEntry() > 100_000.0 && a.ticksToEntry() < 1.6 * table.transferTicks(Math.toRadians(psiDeg)), "voo de " + a.ticksToEntry());
            }
        }
        assertTrue(Double.isNaN(table.needed(Math.toRadians(215.0))));
        assertTrue(Double.isNaN(table.needed(Math.toRadians(140.0))));
    }

    @Test
    void oPlanoParaCeresTemJanelaEDeltaVSugerido() {
        Planner p = Planner.EARTH_TO_CERES;
        double n = Math.sqrt(EARTH.mu() / (R0 * R0 * R0));
        double found = Double.NaN;
        for (double clock = 0.0; clock < 1_200_000.0; clock += 20.0) {
            Planner.Plan plan = p.plan(leo(0.5 * Math.PI + n * clock, 0.0), clock);
            double psi = Math.toDegrees(0.5 * Math.PI + n * clock) % 360.0;
            if (plan.burnNow() && Math.abs(plan.phaseErrorDeg()) <= 1.0 && psi >= 160.0 && psi <= 195.0) {
                assertTrue(plan.usable());
                assertEquals(30.6, plan.injectionDeltaV(), 0.3);
                assertTrue(plan.transferTicks() > 110_000.0 && plan.transferTicks() < 170_000.0, "voo " + plan.transferTicks());
                found = clock;
                break;
            }
        }
        assertTrue(!Double.isNaN(found), "uma janela de Ceres em 1.200.000 ticks");
    }
}
