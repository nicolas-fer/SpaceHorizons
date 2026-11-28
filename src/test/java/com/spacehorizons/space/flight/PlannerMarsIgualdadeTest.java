package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/**
 * O planejador genérico com o par Terra → Marte: números de referência fixos, comparados pelo {@code toString} (cada {@code double} com
 * todos os dígitos) e pelo {@code double} exato (bit a bit).
 *
 * <p>Histórico: até a F1 rodada 2 os valores eram os do {@code MarsPlanner} de antes da generalização (commit 634bfe3), e a igualdade
 * provava que a generalização não mudou nada. Na rodada 3 a conversão I↔H ganhou o termo ω×r da rotação de I (a velocidade
 * heliocêntrica de quem sai da Terra mudou ~23 b/t a 875.000 blocos), e as referências foram remedidas com o código corrigido. O que
 * mudou: o plano da janela (fase ideal 46,6° → 55,7° em ψ ≈ 177°; tempo de voo 67.675 → 54.439 ticks), o Δv da injeção a 55.555 ticks
 * (33,76 → 36,40) e a tabela em ψ = 225° (fase 0,656 → 0,752 rad; voo 61.657 → 56.674 ticks). Pontos que antes tinham solução
 * arbitrária (ψ = 0 no relógio 0; chegada e correção em relógios fora da janela) foram trocados por pontos da janela (relógio
 * 13.640): fora da janela o solver não tem mais solução (NaN/null), o que é o comportamento certo. Na rodada 4 o arco de queima de
 * Marte passou de 165°–300° para 165°–272,5° (acima disso o solver não tem solução), então os dois últimos pontos do plano da janela
 * (a queima possível seguinte, em ψ = 275° e 281° antes) agora caem em ψ = 267° e 265°; o solver, a chegada, a correção e a tabela não mudaram.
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

    // antes da injeção, transferTicks vem do encontro do solver no ponto de queima (F3.M1.T17, 28/11/2026)
    @Test
    void theWindowPlanIsTheReference() {
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=35.960690115967054, idealPhaseDeg=55.73120248244962, phaseErrorDeg=-19.770512366482567, injectionDeltaV=30.63542804430425, transferTicks=48247.14628343298, timeToWindowTicks=6026.8964744025925, burnNow=false, burnAngleDeg=177.47958657657384]", MarsPlanner.plan(leo(N * 55_555.0 + 3.5, 0.0), 55_555.0, 1.0).toString());
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=68.6755685544722, idealPhaseDeg=28.840917206055707, phaseErrorDeg=39.83465134841651, injectionDeltaV=30.635428044304263, transferTicks=76116.60278963023, timeToWindowTicks=9806.056968597644, burnNow=false, burnAngleDeg=267.0534582837633]", MarsPlanner.plan(leo(N * 9_000.0 + 2.0, 0.0), 9_000.0, 1.0).toString());
        assertEquals("Plan[status=OK, prograde=true, currentPhaseDeg=74.29728539494137, idealPhaseDeg=NaN, phaseErrorDeg=NaN, injectionDeltaV=30.635428044304263, transferTicks=74340.32980998381, timeToWindowTicks=18994.60405252268, burnNow=false, burnAngleDeg=264.8974695269164]", MarsPlanner.plan(leo(N * 1_000.0 + 1.0, 0.0), 1_000.0, 1.0).toString());
    }

    @Test
    void theInjectionArrivalAndMissAreTheReference() {
        assertEquals(36.401844212517155, MarsPlanner.injectionDeltaV(leo(N * 55_555.0 + 3.5, 0.0), 55_555.0, 3_400.0, true), 0.0);
        assertEquals(30.538736149773015, MarsPlanner.injectionDeltaV(leo(N * 13_640.0, 0.0), 13_640.0, 3_400.0, true), 0.0);
        assertEquals("Arrival[ticksToEntry=74431.09852827623, ticksToPeriapsis=82702.32862974735, periapsisAltitude=81755.72229613985, relativeSpeed=56.60301583806039, bSigned=166958.8274206445, inclinationDeg=0.0]", MarsPlanner.arrival(leo(N * 13_640.0, 30.6), 13_640.0, MarsPlanner.DEFAULT_HORIZON).toString());
        assertEquals(124560.32738487868, MarsPlanner.signedMiss(leo(N * 55_555.0 + 2.0, 30.0), 55_555.0, MarsPlanner.DEFAULT_HORIZON), 0.0);
    }

    @Test
    void theCorrectionAndTheTableAreTheReference() {
        double c = 13_640.0;
        FlightState burned = leo(N * c, MarsPlanner.injectionDeltaV(leo(N * c, 0.0), c, 3_400.0, true));
        FlightState off = burned.withRV(burned.r(), burned.v().plus(burned.v().unit().times(0.05)));
        Kepler.State later = Kepler.propagate(EARTH.mu(), off.r(), off.v(), 400.0);
        assertEquals("Correction[deltaV=V3[x=-0.05010447652665662, y=-0.0, z=-0.01460995792544657], arrival=Arrival[ticksToEntry=74734.07066574802, ticksToPeriapsis=83243.57708079723, periapsisAltitude=3432.3614876681822, relativeSpeed=54.749006291734375, bSigned=87497.1575528709, inclinationDeg=0.0], iterations=1]", MarsPlanner.correction(off.withRV(later.r(), later.v()), c + 400.0, 3_400.0, true, 4.0,
                MarsPlanner.DEFAULT_HORIZON).toString());
        Planner.Table t = MarsPlanner.table(R0);
        assertEquals(0.7521707419797269, t.needed(Math.toRadians(225.0)), 0.0);
        assertEquals(56674.35944955385, t.transferTicks(Math.toRadians(225.0)), 0.0);
    }
}
