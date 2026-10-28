package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * O {@link Planner} para os destinos internos (Vênus e Mercúrio) e os números que o plano (docs/PLANO_PLANETAS_DISTANTES.md, seção 2) previa.
 * Os valores medidos aqui são do planejador com a física do jogo; onde diferem da estimativa do plano, o teste fixa o valor medido e o
 * plano registra a diferença (seção "F1, rodada 2: resultado").
 */
class PlannerInternosTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final double R0 = EARTH.radius() + 5_600.0;
    private static final double N = Math.sqrt(EARTH.mu() / (R0 * R0 * R0));

    private static FlightState leo(double psi, double extra) {
        V3 pos = new V3(R0 * Math.cos(psi), 0.0, R0 * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(R0) + extra), 0.0, 0.0);
    }

    /** O primeiro relógio (a partir de 0, passo de 10 ticks) em que o plano manda queimar, com a nave em N·clock. */
    private static double firstWindow(Planner p) {
        for (double clock = 0.0; clock < 700_000; clock += 10) {
            if (p.plan(leo(N * clock, 0.0), clock).burnNow()) {
                return clock;
            }
        }
        throw new AssertionError("nenhuma janela em 700.000 ticks");
    }

    @Test
    void synodicPeriodsMatchThePlan() {
        // plano, seção 2.4: Vênus 382.992 ticks; Mercúrio 76.101; Marte pela fórmula do Heliocentric
        assertEquals(382_992.0, Planner.EARTH_TO_VENUS.synodicPeriod(), 1.0);
        assertEquals(76_101.0, Planner.EARTH_TO_MERCURY.synodicPeriod(), 1.0);
        assertEquals(Heliocentric.synodicPeriod(), Planner.EARTH_TO_MARS.synodicPeriod(), 1e-6);
    }

    @Test
    void theIdealPhaseAtTheBurnPointIsTheMeasuredOne() {
        // medido na rodada 4 (margem mínima da injeção de 0,05 b/t, termo ω×r da rotação de I): Vênus 317,4° (−42,6°) em ψ = 0; Mercúrio 44,5° em ψ = 30°
        // (rodada 3, margem zero: 311,4° e 12,0°; plano de Hohmann: 54° atrás e 108° à frente)
        Planner.Estimate venus = Planner.EARTH_TO_VENUS.estimate(R0, 0.0);
        Planner.Estimate mercury = Planner.EARTH_TO_MERCURY.estimate(R0, 30.0);
        assertNotNull(venus);
        assertNotNull(mercury);
        assertEquals(317.4, venus.idealPhaseDeg(), 0.5);
        assertEquals(44.5, mercury.idealPhaseDeg(), 0.5);
        assertEquals(44_185.0, venus.transferTicks(), 500.0);
        assertEquals(68_913.0, mercury.transferTicks(), 500.0);
    }

    @Test
    void theFirstWindowsOpenWhereTheMeasuredArcSaysAndAreNotTheHohmannOnes() {
        double venus = firstWindow(Planner.EARTH_TO_VENUS);
        double mercury = firstWindow(Planner.EARTH_TO_MERCURY);
        assertEquals(740.0, venus, 20.0); // rodada 3 (margem zero): 520; antes do ω×r: 970
        assertEquals(16_510.0, mercury, 20.0); // rodada 3: 47.680; antes do ω×r: 1.920
        // a janela de Vênus e a de Mercúrio caem no arco medido (Vênus de −42,5° a 55°; Mercúrio de 27,5° a 57,5°)
        Planner.Plan pv = Planner.EARTH_TO_VENUS.plan(leo(N * venus, 0.0), venus);
        Planner.Plan pm = Planner.EARTH_TO_MERCURY.plan(leo(N * mercury, 0.0), mercury);
        assertTrue(pv.burnAngleDeg() <= 55.0 || pv.burnAngleDeg() >= 317.5, "ψ de Vênus = " + pv.burnAngleDeg());
        assertTrue(pm.burnAngleDeg() >= 27.5 && pm.burnAngleDeg() <= 57.5, "ψ de Mercúrio = " + pm.burnAngleDeg());
    }

    @Test
    void theInjectionIsWithinFifteenPercentOfThePlanForBothInnerPlanets() {
        // plano, seção 2.2: injeção de Vênus ~29 e de Mercúrio ~32 (raw com desconto de apoastro)
        double venus = firstWindow(Planner.EARTH_TO_VENUS);
        double mercury = firstWindow(Planner.EARTH_TO_MERCURY);
        double dvVenus = Planner.EARTH_TO_VENUS.plan(leo(N * venus, 0.0), venus).injectionDeltaV();
        double dvMercury = Planner.EARTH_TO_MERCURY.plan(leo(N * mercury, 0.0), mercury).injectionDeltaV();
        assertTrue(Math.abs(dvVenus / 29.0 - 1.0) <= 0.15, "Δv de injeção de Vênus = " + dvVenus);
        assertTrue(Math.abs(dvMercury / 32.0 - 1.0) <= 0.15, "Δv de injeção de Mercúrio = " + dvMercury);
    }

    @Test
    void theHeliocentricExitOfMercuryIsTheHohmannOne() {
        // plano, seção 2.2: v∞ de saída de Mercúrio 26,5 pelo Hohmann (a estimativa do arco, com o ω×r, dá 38,0; antes da correção, 26,5)
        Planner.Estimate e = Planner.EARTH_TO_MERCURY.estimate(R0, 30.0);
        assertNotNull(e);
        assertEquals(38.0, e.departureVinf(), 0.5);
        assertEquals(26.5, Planner.EARTH_TO_MERCURY.hohmannDepartureVinf(), 0.1);
    }

    @Test
    void theArrivalSpeedAndTheCaptureAreTheMeasuredOnes() {
        // rodada 4: o v∞ de chegada agora usa a velocidade do destino no ponto do cruzamento (antes, a do relógio, em outra fase: Marte saía com 117
        // e Mercúrio com 97). Vênus: v∞ de chegada 50 a 64 e captura de 44 a 51 b/t no arco (o plano previa 34,6: a estimativa de Hohmann parte de
        // uma chegada lenta, e o termo ω×r da saída da Terra põe ~38 b/t de v∞ de saída, não 8,8). Mercúrio: 53 a 118 e 38 a 94 b/t.
        Planner.Estimate v = Planner.EARTH_TO_VENUS.estimate(R0, 2.5);
        Planner.Estimate m = Planner.EARTH_TO_MERCURY.estimate(R0, 42.5);
        assertNotNull(v);
        assertNotNull(m);
        assertEquals(64.0, v.arrivalVinf(), 1.0);
        assertEquals(50.6, v.captureDeltaV(), 1.0);
        assertEquals(97.3, m.arrivalVinf(), 1.5);
        assertEquals(75.1, m.captureDeltaV(), 1.5);
        Planner.Estimate mars = Planner.EARTH_TO_MARS.estimate(R0, 225.0);
        assertNotNull(mars);
        assertEquals(71.2, mars.arrivalVinf(), 1.0);
    }

    @Test
    void aBurnInTheWindowReachesTheSphereOfVenus() {
        // propagação pura (Kepler e SoiTracker, sem cliente): a partida na janela entra na esfera de Vênus, em tempo perto do estimado
        double clock = firstWindow(Planner.EARTH_TO_VENUS);
        Planner.Plan plan = Planner.EARTH_TO_VENUS.plan(leo(N * clock, 0.0), clock);
        FlightState burned = leo(N * clock, plan.injectionDeltaV());
        Planner.Arrival a = Planner.EARTH_TO_VENUS.arrival(burned, clock, Planner.DEFAULT_HORIZON);
        assertNotNull(a, "a partida na janela de Vênus não chega à esfera");
        assertTrue(a.ticksToEntry() > 0.75 * plan.transferTicks() && a.ticksToEntry() < 1.25 * plan.transferTicks(),
                "ticks até a esfera = " + a.ticksToEntry() + ", estimativa = " + plan.transferTicks());
    }

    @Test
    void theInnerInjectionMarginIsSolvedAndMarsKeepsItsFixedOne() {
        // a margem da injeção sai do v∞ de Hohmann: Vênus (8,8) não chega ao alvo com a física do jogo (margem zero, v∞ 14,9; ver o plano)
        assertFalse(Double.isNaN(Planner.EARTH_TO_VENUS.injectionMargin(R0)));
        assertEquals(1.0, Planner.EARTH_TO_MARS.injectionMargin(R0), 0.0, "Marte mantém a margem fixa de 1 b/t");
    }

    @Test
    void theOriginMustBeTheEarthAndTheDestinationMustOrbitTheSun() {
        assertThrows(IllegalArgumentException.class, () -> new Planner(SolarSystem.MARS, SolarSystem.VENUS, 0, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new Planner(SolarSystem.EARTH, SolarSystem.MOON, 0, 10, true));
    }
}
