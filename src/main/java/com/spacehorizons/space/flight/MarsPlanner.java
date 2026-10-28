package com.spacehorizons.space.flight;

import org.jspecify.annotations.Nullable;

/**
 * Fachada do planejador Terra → Marte: delega ao {@link Planner#EARTH_TO_MARS} (o par Terra → Marte do {@link Planner} genérico). Os
 * tipos de resultado (Plan, Arrival, Correction, Status) moraram aqui e agora são do {@link Planner}.
 *
 * <p>A geometria, a previsão (esferas da física e Kepler) e a janela estão documentadas em {@link Planner}.
 */
public final class MarsPlanner {
    /** Prazo padrão da previsão da chegada (ticks). */
    public static final double DEFAULT_HORIZON = Planner.DEFAULT_HORIZON;
    /** Margem acima do Δv mínimo (blocos/tick) que o painel sugere. */
    public static final double INJECTION_MARGIN = Planner.INJECTION_MARGIN;
    /** Meia largura da janela de queima (graus de fase entre a Terra e Marte). */
    public static final double WINDOW_HALF_ANGLE_DEG = Planner.WINDOW_HALF_ANGLE_DEG;
    /** Excentricidade máxima da órbita baixa para o planejador valer. */
    public static final double MAX_ECCENTRICITY = Planner.MAX_ECCENTRICITY;

    private static final Planner PLANNER = Planner.EARTH_TO_MARS;

    private MarsPlanner() {
    }

    /** A previsão da chegada a Marte (ver {@link Planner#arrival}). */
    public static Planner.@Nullable Arrival arrival(FlightState s, double clock, double horizon) {
        return PLANNER.arrival(s, clock, horizon);
    }

    /** Erro de pontaria com sinal até Marte (ver {@link Planner#signedMiss}). */
    public static double signedMiss(FlightState s, double clock, double horizon) {
        return PLANNER.signedMiss(s, clock, horizon);
    }

    /** Correção de meio de curso até Marte (ver {@link Planner#correction}). */
    public static Planner.@Nullable Correction correction(FlightState s, double clock, double targetPeriapsisAltitude, boolean prograde,
            double maxDeltaV, double horizon) {
        return PLANNER.correction(s, clock, targetPeriapsisAltitude, prograde, maxDeltaV, horizon);
    }

    /** Δv da injeção para Marte (ver {@link Planner#injectionDeltaV}). */
    public static double injectionDeltaV(FlightState s, double clock, double targetPeriapsisAltitude, boolean prograde) {
        return PLANNER.injectionDeltaV(s, clock, targetPeriapsisAltitude, prograde);
    }

    /** Δv mínimo para sair da esfera da Terra (ver {@link Planner#escapeSpeedGap}). */
    static double escapeSpeedGap(FlightState s) {
        return PLANNER.escapeSpeedGap(s);
    }

    /** O plano da janela para Marte, com o relógio a taxa 1 (ver {@link Planner#plan(FlightState, double)}). */
    public static Planner.Plan plan(FlightState s, double clock) {
        return PLANNER.plan(s, clock, 1.0);
    }

    /** O plano da janela para Marte (ver {@link Planner#plan(FlightState, double, double)}). */
    public static Planner.Plan plan(FlightState s, double clock, double clockRate) {
        return PLANNER.plan(s, clock, clockRate);
    }

    /** A tabela de fase ideal da órbita baixa de raio {@code r1} (testes). */
    static Planner.Table table(double r1) {
        return PLANNER.table(r1);
    }
}
