package com.spacehorizons.survival.suit;

/**
 * Regras puras do calor (sem Minecraft), testáveis sem iniciar o jogo: o dano de quem anda sem o traje térmico onde a temperatura de
 * superfície do planeta passa de {@link #DANGER_CELSIUS} (Vênus o tempo todo, Mercúrio de dia). Todas as constantes de balanceamento ficam aqui.
 *
 * <p>A temperatura do ambiente segue o sol: a do dia com o sol bem alto, a da noite com ele abaixo do horizonte, e uma transição suave
 * entre os dois (o terminador de Mercúrio não esquenta de uma vez). O dano é o do tipo {@code spacehorizons:heat} (passa pela armadura,
 * como o do vácuo), a cada {@link #DAMAGE_INTERVAL_TICKS} ticks, e cresce com a temperatura.
 */
public final class SuitHeat {
    /** Temperatura (°C) a partir da qual o ambiente fere quem não tem o traje térmico. */
    public static final double DANGER_CELSIUS = 60.0;
    /** Intervalo entre danos de calor: 20 ticks (1 s). */
    public static final int DAMAGE_INTERVAL_TICKS = 20;
    /** Dano mínimo de cada golpe (meio coração); 1 ponto a 260 °C, 2 a 460 °C. */
    public static final float MIN_DAMAGE = 1.0F;
    /** Dano máximo de cada golpe. */
    public static final float MAX_DAMAGE = 3.0F;
    /** Seno da altura do sol abaixo do qual vale a temperatura da noite, e acima do qual vale a do dia (transição suave entre os dois). */
    public static final double SUN_NIGHT = -0.05;
    public static final double SUN_DAY = 0.30;

    private SuitHeat() {
    }

    /**
     * Temperatura do ambiente (°C) para o seno da altura do sol {@code sunSin}: a da noite até {@link #SUN_NIGHT}, a do dia a partir de
     * {@link #SUN_DAY}, interpolada (suavizada) no meio. Onde dia e noite são iguais (Vênus) é sempre essa temperatura.
     */
    public static double ambient(double day, double night, double sunSin) {
        double t = Math.max(0.0, Math.min(1.0, (sunSin - SUN_NIGHT) / (SUN_DAY - SUN_NIGHT)));
        double smooth = t * t * (3.0 - 2.0 * t);
        return night + (day - night) * smooth;
    }

    /**
     * O jogador sofre o calor? Só com a regra de jogo ligada, fora do criativo/espectador, abrigado de nada (sala selada e pressurizada) e sem o
     * traje térmico completo, onde o ambiente passa de {@link #DANGER_CELSIUS}.
     */
    public static boolean exposed(boolean enabled, boolean exempt, boolean sheltered, SuitPieces thermal, double ambientCelsius) {
        return enabled && !exempt && !sheltered && !thermal.protectsFromCold() && ambientCelsius >= DANGER_CELSIUS;
    }

    /** Dano de calor neste tick: a cada {@link #DAMAGE_INTERVAL_TICKS} ticks, de {@link #MIN_DAMAGE} a {@link #MAX_DAMAGE} conforme a temperatura. */
    public static float damageAt(double ambientCelsius, int tickCount) {
        if (ambientCelsius < DANGER_CELSIUS || Math.floorMod(tickCount, DAMAGE_INTERVAL_TICKS) != 0) {
            return 0.0F;
        }
        double scaled = MIN_DAMAGE + (ambientCelsius - DANGER_CELSIUS - 200.0) / 200.0;
        return (float) Math.max(MIN_DAMAGE, Math.min(MAX_DAMAGE, scaled));
    }
}
