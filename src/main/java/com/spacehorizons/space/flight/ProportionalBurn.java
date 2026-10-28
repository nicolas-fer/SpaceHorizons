package com.spacehorizons.space.flight;

/**
 * O corte proporcional de uma queima (docs/PLANO_NAVES.md, fase 2b, parte 2). A queima liga e desliga não corta direito: com o acelerador
 * cheio a órbita passa do alvo e fica excêntrica. Aqui o acelerador cai com o Δv que falta: {@code acelerador = Δv restante / (aceleração
 * cheia × folga)}. Assim a queima nunca tira mais do que falta, e o que sobra cai a cada tick pela fração {@code 1 - 1/folga}. Lógica pura.
 */
public final class ProportionalBurn {
    /** Folga, em ticks: com o acelerador cheio, o Δv restante cabe nesse tempo; abaixo disso o acelerador cai. */
    public static final double FOLGA_TICKS = 10.0;
    /** Δv restante (blocos/tick) abaixo do qual a queima para: o que sobra não muda a órbita (excentricidade bem abaixo de 0,001). */
    public static final double STOP_DV = 0.01;

    private ProportionalBurn() {
    }

    /** Acelerador (0 a 1) que queima o Δv restante em {@code folgaTicks} ticks, com aceleração cheia {@code accelFull} (blocos/tick²). */
    public static double throttle(double remainingDv, double accelFull, double folgaTicks) {
        if (!(remainingDv > 0.0) || !(accelFull > 0.0) || !(folgaTicks > 0.0)) {
            return 0.0;
        }
        return Math.min(1.0, remainingDv / (accelFull * folgaTicks));
    }

    /** Δv (blocos/tick) que um tick com o acelerador {@code throttle} tira do restante. */
    public static double appliedDv(double accelFull, double throttle) {
        return accelFull * Math.max(0.0, Math.min(1.0, throttle));
    }

    /**
     * Ticks estimados até o Δv restante cair abaixo de {@code stop} com o corte proporcional: a parte cheia (até o Δv caber na folga) e a
     * cauda, em que cada tick tira {@code 1/folga} do que resta. Infinito sem aceleração.
     */
    public static double ticksEstimate(double remainingDv, double accelFull, double folgaTicks, double stop) {
        if (!(accelFull > 0.0)) {
            return Double.POSITIVE_INFINITY;
        }
        if (!(remainingDv > stop)) {
            return 0.0;
        }
        double cap = accelFull * folgaTicks;
        double full = Math.max(0.0, remainingDv - cap) / accelFull;
        double left = Math.min(remainingDv, cap);
        double tail = Math.log(stop / left) / Math.log(1.0 - 1.0 / folgaTicks);
        return full + Math.max(0.0, tail);
    }

    /** Escala (blocos) da lei do periastro: o acelerador é a distância ao alvo dividida por ela. */
    public static final double PERI_SCALE_EARTH = 400.0;
    /** Piso do acelerador na lei do periastro: abaixo disto a queima não converge no tempo do teste. */
    public static final double PERI_MIN_THROTTLE = 0.15;
    /** Excentricidade abaixo da qual a queima para (o periastro já está praticamente no apoastro). */
    public static final double ECCENTRICITY_DONE = 0.008;

    /**
     * Acelerador da queima do periastro: {@code clamp((alvo − periastro) / escala, 0,15, 1)}, com a distância em blocos até o alvo. Na
     * circularização o alvo é o próprio apoastro: a queima segue até o periastro chegar nele.
     */
    public static double periapsisThrottle(double gapToTarget, double scale) {
        if (!(gapToTarget > 0.0) || !(scale > 0.0)) {
            return 0.0;
        }
        return Math.max(PERI_MIN_THROTTLE, Math.min(1.0, gapToTarget / scale));
    }
}
