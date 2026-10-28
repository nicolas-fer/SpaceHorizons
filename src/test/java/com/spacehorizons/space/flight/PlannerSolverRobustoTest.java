package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/**
 * O solver da injeção ({@link Planner#injectionDeltaV}) varrido ao longo do arco de queima de Marte, Vênus e Mercúrio (F1, rodada 4). Na
 * rodada 3 o solver caía, no fim do arco de Marte, numa RAIZ FALSA: Δv de 29,83 b/t com periastro de −52.271 e 284.571 ticks de voo (a nave
 * passa longe de Marte), sem avisar. Aqui, para cada ponto da órbita baixa (ψ), com a fase do destino no ideal da tabela e a ±2° (a
 * largura da janela) e em vários relógios (a Lua no caminho tira uma parte deles): todo Δv devolvido tem a chegada conferida (entra na esfera do
 * destino, no sentido pedido, a menos de {@link Planner#AIM_TOLERANCE} do raio do alvo e no tempo da tabela), e o ponto sem solução devolve NaN.
 */
class PlannerSolverRobustoTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final double R0 = EARTH.radius() + 5_600.0;

    private static FlightState leo(double psi, double extra) {
        V3 pos = new V3(R0 * Math.cos(psi), 0.0, R0 * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(R0) + extra), 0.0, 0.0);
    }

    /** O relógio (de 0 a um período sinódico, passo de 5 ticks) em que a fase do destino fica mais perto de {@code phase} (rad). */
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

    /** Resultado da varredura: pontos testados, com solução, e a primeira violação (vazia se não houve). */
    private record Sweep(int points, int solved, int centerPoints, int centerSolved, String violation) {
    }

    private static Sweep sweep(Planner p, double startDeg, double endDeg, double stepDeg, double altitude) {
        Planner.Table table = p.table(R0);
        BodyPhysics dest = BodyPhysics.of(p.destination());
        int points = 0;
        int solved = 0;
        int centerPoints = 0;
        int centerSolved = 0;
        String violation = "";
        for (double psiDeg = startDeg; psiDeg <= endDeg + 1.0e-9; psiDeg += stepDeg) {
            double psi = Math.toRadians(psiDeg);
            double ideal = table.needed(psi);
            assertTrue(!Double.isNaN(ideal), "o arco tem fase ideal em ψ = " + psiDeg);
            for (double offsetDeg : new double[] {-2.0, 0.0, 2.0}) {
                double base = clockForPhase(p, ideal + Math.toRadians(offsetDeg));
                assertTrue(!Double.isNaN(base), "relógio da fase em ψ = " + psiDeg);
                boolean anySolved = false;
                for (int k = 0; k < 3; k++) {
                    double clock = base + k * p.synodicPeriod();
                    double dv = p.injectionDeltaV(leo(psi, 0.0), clock, altitude, true);
                    points++;
                    if (Double.isNaN(dv)) {
                        continue;
                    }
                    solved++;
                    anySolved = true;
                    Planner.Arrival a = p.arrival(leo(psi, dv), clock, Planner.DEFAULT_HORIZON);
                    String where = String.format("%s ψ=%.1f fase%+.0f° relógio=%.0f dv=%.3f", p.destination().planet().id().getPath(), psiDeg, offsetDeg, clock, dv);
                    String problem = null;
                    if (a == null) {
                        problem = "sem chegada";
                    } else if (!a.prograde()) {
                        problem = "chegada retrógrada";
                    } else if (Math.abs(a.periapsisAltitude() - altitude) > Planner.AIM_TOLERANCE * (dest.radius() + altitude)) {
                        problem = "periastro " + a.periapsisAltitude() + " longe do alvo " + altitude;
                    } else if (a.ticksToEntry() > 1.6 * table.transferTicks(psi)) {
                        problem = "voo de " + a.ticksToEntry() + " ticks contra " + table.transferTicks(psi) + " da tabela";
                    }
                    if (problem != null && violation.isEmpty()) {
                        violation = where + ": " + problem;
                    }
                }
                if (offsetDeg == 0.0) {
                    centerPoints++;
                    if (anySolved) {
                        centerSolved++;
                    }
                }
            }
        }
        return new Sweep(points, solved, centerPoints, centerSolved, violation);
    }

    @Test
    void marsHasNoFalseRootAlongTheBurnArc() {
        Sweep s = sweep(Planner.EARTH_TO_MARS, 165.0, 272.5, 5.0, 3_400.0);
        assertEquals("", s.violation(), s.toString());
        // no centro da janela, em 3 relógios (a Lua tira alguns), todo ponto do arco tem solução
        assertEquals(s.centerPoints(), s.centerSolved(), s.toString());
        assertTrue(s.solved() > 0.8 * s.points(), s.toString());
    }

    @Test
    void venusHasNoFalseRootAlongTheBurnArc() {
        Sweep s = sweep(Planner.EARTH_TO_VENUS, -42.5, 55.0, 5.0, Planner.CAPTURE_ALTITUDE);
        assertEquals("", s.violation(), s.toString());
        assertEquals(s.centerPoints(), s.centerSolved(), s.toString());
        assertTrue(s.solved() > 0.8 * s.points(), s.toString());
    }

    @Test
    void mercuryHasNoFalseRootAlongTheBurnArc() {
        Sweep s = sweep(Planner.EARTH_TO_MERCURY, 27.5, 57.5, 5.0, Planner.CAPTURE_ALTITUDE);
        assertEquals("", s.violation(), s.toString());
        assertEquals(s.centerPoints(), s.centerSolved(), s.toString());
        assertTrue(s.solved() > 0.7 * s.points(), s.toString());
    }

    @Test
    void theFalseRootsOfTheOldMarsSolverNowComeBackAsNoSolution() {
        // rodada 3: ψ = 280° no relógio 9.040 devolvia Δv de 29,83 b/t com periastro de −52.271 e 284.571 ticks; ψ = 285° no relógio 2.610,
        // 29,97 b/t e periastro de −53.183. Esses pontos estão fora do arco (que termina em 272,5°) e o solver não tem mais raiz neles.
        for (double[] point : new double[][] {{280.0, 9_040.0}, {285.0, 2_610.0}, {290.0, 506_450.0}, {300.0, 473_390.0}}) {
            double dv = Planner.EARTH_TO_MARS.injectionDeltaV(leo(Math.toRadians(point[0]), 0.0), point[1], 3_400.0, true);
            if (!Double.isNaN(dv)) {
                Planner.Arrival a = Planner.EARTH_TO_MARS.arrival(leo(Math.toRadians(point[0]), dv), point[1], Planner.DEFAULT_HORIZON);
                assertNotNull(a, "ψ = " + point[0]);
                assertTrue(Math.abs(a.periapsisAltitude() - 3_400.0) <= Planner.AIM_TOLERANCE * (BodyPhysics.of(SolarSystem.MARS).radius() + 3_400.0),
                        "ψ = " + point[0] + ": periastro " + a.periapsisAltitude());
            }
        }
        // o ponto exato da raiz falsa (ψ = 280°, relógio 9.040) devolve NaN
        assertTrue(Double.isNaN(Planner.EARTH_TO_MARS.injectionDeltaV(leo(Math.toRadians(280.0), 0.0), 9_040.0, 3_400.0, true)));
    }

    @Test
    void venusAndMercuryTablesHaveNoHolesInsideTheirArcs() {
        // sem a margem mínima da injeção, o apoastro da fuga de Vênus caía exatamente na borda da esfera da Terra e a tabela tinha buracos
        for (Planner p : new Planner[] {Planner.EARTH_TO_VENUS, Planner.EARTH_TO_MERCURY, Planner.EARTH_TO_MARS}) {
            Planner.Table table = p.table(R0);
            double start = p == Planner.EARTH_TO_VENUS ? -42.5 : p == Planner.EARTH_TO_MERCURY ? 27.5 : 165.0;
            double end = p == Planner.EARTH_TO_VENUS ? 55.0 : p == Planner.EARTH_TO_MERCURY ? 57.5 : 272.5;
            for (double psi = start; psi <= end + 1.0e-9; psi += 2.5) {
                assertTrue(!Double.isNaN(table.needed(Math.toRadians(psi))), p.destination().planet().id().getPath() + " ψ = " + psi);
            }
            assertTrue(Double.isNaN(table.needed(Math.toRadians(end + 5.0))));
            assertTrue(Double.isNaN(table.needed(Math.toRadians(start - 5.0))));
        }
        assertEquals(Planner.MIN_INNER_MARGIN, Planner.EARTH_TO_VENUS.injectionMargin(R0), 1.0e-9);
    }
}
