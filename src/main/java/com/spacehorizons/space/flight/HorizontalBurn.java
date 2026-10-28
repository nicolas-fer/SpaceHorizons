package com.spacehorizons.space.flight;

/**
 * A direção da queima que fecha a órbita no apoastro (docs/PLANO_NAVES.md, fase 2b, parte 2). Ela é horizontal, com uma componente vertical
 * que segura a altitude e mata a velocidade vertical durante a queima: {@code aUp = g(r) - vh²/r - 0,3·vv}, limitada a ±0,6 da aceleração.
 * Lógica pura, compartilhada pelo piloto de missão ({@code MissionPilot}) e pelo autoteste da circularização da nave.
 */
public final class HorizontalBurn {
    /** Peso da velocidade vertical na componente vertical do empuxo (mata a vertical sem dar um salto). */
    public static final double DAMPING = 0.3;
    /** Limite da componente vertical, em fração da aceleração cheia: a queima continua quase horizontal. */
    public static final double MAX_VERTICAL_FRACTION = 0.6;

    private HorizontalBurn() {
    }

    /**
     * Direção unitária do empuxo no estado ({@code r}, {@code v}), com {@code gravity} = g(r) e {@code accel} = aceleração cheia (blocos/tick²).
     * Sem velocidade horizontal a direção é a vertical limitada, o que só acontece parado.
     */
    public static V3 direction(V3 r, V3 v, double gravity, double accel) {
        V3 up = r.unit();
        double vv = v.dot(up);
        V3 horizontal = v.minus(up.times(vv));
        double vh = horizontal.length();
        double radius = r.length();
        double aUp = gravity - vh * vh / radius - DAMPING * vv;
        aUp = Math.max(-MAX_VERTICAL_FRACTION * accel, Math.min(MAX_VERTICAL_FRACTION * accel, aUp));
        double aH = Math.sqrt(Math.max(1.0e-12, accel * accel - aUp * aUp));
        return horizontal.unit().times(aH).plus(up.times(aUp)).unit();
    }
}
