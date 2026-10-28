package com.spacehorizons.space.flight;

/**
 * A queima que circulariza no apoastro (docs/PLANO_NAVES.md, fase 2b, parte 2). O alvo é o raio do apoastro NO INÍCIO da queima, menos uma
 * margem de {@link #MARGIN_FRACTION} do raio: fica congelado. Recalculado a cada tick o alvo foge junto com o apoastro (a queima passa do
 * circular e o apoastro salta para o outro lado), e o periastro nunca chega nele. O acelerador cai com o erro do periastro até o alvo,
 * em relação ao erro do começo da queima. A queima para quando a excentricidade ficar abaixo de {@link #ECCENTRICITY_DONE}, quando o
 * periastro chegar ao raio atual menos a margem, ou quando a excentricidade subir {@link #ECCENTRICITY_RISE} acima do menor valor visto
 * (a queima já passou do circular). Lógica pura: o estado (alvo, escala e o menor e) fica no objeto.
 */
public final class CircularBurn {
    /** Margem do alvo, em fração do raio do apoastro. */
    public static final double MARGIN_FRACTION = 0.005;
    /** Piso do acelerador: abaixo disto a queima não converge no tempo do teste. */
    public static final double MIN_THROTTLE = 0.15;
    /** Excentricidade abaixo da qual a queima para. */
    public static final double ECCENTRICITY_DONE = 0.008;
    /** Subida da excentricidade, acima do menor valor visto, que faz a queima parar (a órbita já passou do circular). */
    public static final double ECCENTRICITY_RISE = 0.002;

    private final double target;
    private final double scale;
    private double minEccentricity = Double.POSITIVE_INFINITY;

    private CircularBurn(double target, double scale) {
        this.target = target;
        this.scale = scale;
    }

    /**
     * Começa a queima com o apoastro {@code rApo} e o periastro {@code rPeri0} (ambos raios, a partir do centro do corpo). O alvo do
     * periastro é {@code rApo · (1 − MARGIN_FRACTION)}; a escala é a distância inicial até o alvo.
     */
    public static CircularBurn start(double rApo, double rPeri0) {
        double target = rApo * (1.0 - MARGIN_FRACTION);
        return new CircularBurn(target, Math.max(1.0, target - rPeri0));
    }

    /** Raio do periastro que a queima quer alcançar (congelado). */
    public double target() {
        return target;
    }

    /** Acelerador (0,15 a 1) para o periastro {@code rPeri}: {@code clamp((alvo − periastro) / escala)}; zero quando já passou do alvo. */
    public double throttle(double rPeri) {
        if (rPeri >= target) {
            return 0.0;
        }
        return Math.max(MIN_THROTTLE, Math.min(1.0, (target - rPeri) / scale));
    }

    /**
     * Confere a parada com a excentricidade {@code e}, o periastro {@code rPeri} e o raio atual {@code r}. Guarda o menor e visto.
     * Devolve true quando a queima deve parar.
     */
    public boolean done(double e, double rPeri, double r) {
        minEccentricity = Math.min(minEccentricity, e);
        return e < ECCENTRICITY_DONE
                || e > minEccentricity + ECCENTRICITY_RISE
                || rPeri >= r * (1.0 - MARGIN_FRACTION);
    }

    /** Menor excentricidade vista até agora (para o registro). */
    public double minEccentricity() {
        return minEccentricity;
    }
}
