package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/**
 * O planejador genérico com o par Terra → Marte dá EXATAMENTE os números do {@code MarsPlanner} de antes da generalização (commit 634bfe3).
 * Os valores esperados foram medidos com o código anterior, em relógios e pontos de queima diferentes. Os resultados em registro são
 * comparados pelo {@code toString} (cada {@code double} com todos os dígitos) e os escalares pelo {@code double} exato: a igualdade é bit a bit.
 */
class PlannerMarsIgualdadeTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final double R0 = EARTH.radius() + 5_600.0;
    private static final double N = Math.sqrt(EARTH.mu() / (R0 * R0 * R0));

    private static FlightState leo(double psi, double extra) {
        V3 pos = new V3(R0 * Math.cos(psi), 0.0, R0 * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(R0) + extra), 0.0, 0.0);
    }

    @Test
    void theWindowPlanIsTheSameAsBefore() {
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=35.960690115967054, idealPhaseDeg=46.57732815926092, phaseErrorDeg=-10.616638043293872, injectionDeltaV=30.63542804430425, transferTicks=67675.12265774031, timeToWindowTicks=6175.0988467239695, burnNow=false, burnAngleDeg=184.35508011814383]", MarsPlanner.plan(leo(N * 55_555.0 + 3.5, 0.0), 55_555.0, 1.0).toString());
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=68.6755685544722, idealPhaseDeg=28.44376152680532, phaseErrorDeg=40.231807027666896, injectionDeltaV=30.635428044304263, transferTicks=127061.88149802404, timeToWindowTicks=2692.3430971716357, burnNow=false, burnAngleDeg=297.0297682884079]", MarsPlanner.plan(leo(N * 9_000.0 + 2.0, 0.0), 9_000.0, 1.0).toString());
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=74.29728539494137, idealPhaseDeg=NaN, phaseErrorDeg=NaN, injectionDeltaV=30.635428044304263, transferTicks=122166.30470478292, timeToWindowTicks=11905.590576483743, burnNow=false, burnAngleDeg=296.01969512183086]", MarsPlanner.plan(leo(N * 1_000.0 + 1.0, 0.0), 1_000.0, 1.0).toString());
    }

    @Test
    void theInjectionArrivalAndMissAreTheSameAsBefore() {
        assertEquals(33.763189885124525, MarsPlanner.injectionDeltaV(leo(N * 55_555.0 + 3.5, 0.0), 55_555.0, 3_400.0, true), 0.0);
        assertEquals(37.547177311882386, MarsPlanner.injectionDeltaV(leo(0.0, 0.0), 0.0, 3_400.0, true), 0.0);
        assertEquals("Arrival[ticksToEntry=62841.252625211324, ticksToPeriapsis=68000.3325969097, periapsisAltitude=277561.3418890216, relativeSpeed=71.63353891675024, bSigned=352061.1508288392, inclinationDeg=0.0]", MarsPlanner.arrival(leo(N * 9_000.0 + 5.0, 40.0), 9_000.0, MarsPlanner.DEFAULT_HORIZON).toString());
        assertEquals(175842.0875392403, MarsPlanner.signedMiss(leo(N * 55_555.0 + 2.0, 30.0), 55_555.0, MarsPlanner.DEFAULT_HORIZON), 0.0);
    }

    @Test
    void theCorrectionAndTheTableAreTheSameAsBefore() {
        double c = 7_000.0;
        FlightState burned = leo(N * c, MarsPlanner.injectionDeltaV(leo(N * c, 0.0), c, 3_400.0, true));
        FlightState off = burned.withRV(burned.r(), burned.v().plus(burned.v().unit().times(0.05)));
        Kepler.State later = Kepler.propagate(EARTH.mu(), off.r(), off.v(), 400.0);
        assertEquals("Correction[deltaV=V3[x=-0.02146187616210726, y=-0.0, z=-0.05276191625373314], arrival=Arrival[ticksToEntry=87417.45305417286, ticksToPeriapsis=99452.97477778418, periapsisAltitude=3366.123653357172, relativeSpeed=36.854575468180926, bSigned=121016.77700975903, inclinationDeg=0.0], iterations=2]", MarsPlanner.correction(off.withRV(later.r(), later.v()), c + 400.0, 3_400.0, true, 4.0,
                MarsPlanner.DEFAULT_HORIZON).toString());
        Planner.Table t = MarsPlanner.table(R0);
        assertEquals(0.6557023145448542, t.needed(Math.toRadians(225.0)), 0.0);
        assertEquals(61657.14203536199, t.transferTicks(Math.toRadians(225.0)), 0.0);
    }
}
