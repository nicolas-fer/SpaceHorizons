package com.spacehorizons.space;

/**
 * O sistema solar centrado no sol: as órbitas dos planetas em volta do sol (circulares, coplanares, em escala comprimida)
 * e a ponte entre o referencial HELIOCÊNTRICO (H) e o do sistema Terra-Lua (I). Java puro, sem estado.
 *
 * <h2>Os dois referenciais</h2>
 * <ul>
 *   <li><b>H, heliocêntrico</b>: a origem é o sol e os eixos não giram. É onde o foguete é integrado quando o corpo
 *       dominante é o Sol ou um planeta, e onde as órbitas são círculos keplerianos. Os planetas andam no sentido de +X
 *       para +Z (o mesmo da rotação da Terra e da órbita da Lua, o "prógrado").</li>
 *   <li><b>I, o do sistema Terra-Lua</b> (o de {@code InertialFrame}): a origem é a Terra e o sol fica FIXO em −X. É o
 *       referencial das dimensões, da Lua e da física do foguete dentro da esfera da Terra, e NÃO muda: o céu do dia na
 *       Terra e as fases da Lua continuam exatamente como eram. Em relação a H ele gira junto com a linha Terra-sol, uma
 *       volta por ano: {@code v_I = Ry(θ_T)·v_H}, com {@code θ_T} o ângulo da Terra em H. Dentro da esfera da Terra esse
 *       giro é desprezado (os eixos valem como inerciais, como valiam com o sol parado); na troca de esfera os vetores só
 *       giram por {@code Ry(±θ_T)} e a velocidade ganha o termo ω×r de I ({@link #earthSystemFrameTerm}), que é a rotação de I.</li>
 * </ul>
 *
 * <h2>Uma órbita por planeta</h2>
 * Cada planeta do sol tem um {@link Orbit}: raio, fase no relógio 0 e sentido do giro próprio. O período e o movimento médio
 * saem do raio e de {@link #MU_SUN} (Kepler). A Terra e Marte são os primeiros; Vênus e Mercúrio entraram na F1 dos planetas
 * distantes ({@code docs/PLANO_PLANETAS_DISTANTES.md}). Todo planeta anda no mesmo sentido (prógrado) em H; só o giro
 * próprio pode ser retrógrado (Vênus, D13).
 *
 * <h2>A escala (decisão de design, ver {@code docs/PLANO_TIERS.md}, seção 11)</h2>
 * Não há distâncias reais: o ano da Terra tem {@link #EARTH_PERIOD_TICKS} ticks (10 dias do jogo), a Terra orbita a
 * {@link #EARTH_ORBIT_RADIUS} blocos do sol e os outros planetas a razão real da distância (Marte 1,524 vez isso), com o
 * período que a lei de Kepler dá ({@link #MARS_PERIOD_TICKS}, 1,881 ano). O parâmetro gravitacional do sol sai desses dois:
 * {@link #MU_SUN}. A esfera de influência de Laplace da Terra fica com ~834.000 blocos, a menor que ainda contém a órbita da
 * Lua (600.000 mais a esfera dela).
 */
public final class Heliocentric {
    /** Raio da órbita da Terra em torno do sol (blocos): 38 raios da Terra do mod (na vida real são 23.500). */
    public static final double EARTH_ORBIT_RADIUS = 4_000_000.0;

    /** Razão real entre as órbitas de Marte e da Terra (1,524 UA). */
    public static final double MARS_TO_EARTH_ORBIT = 1.524;

    /** Raio da órbita de Marte (blocos). */
    public static final double MARS_ORBIT_RADIUS = MARS_TO_EARTH_ORBIT * EARTH_ORBIT_RADIUS;

    /** Período da órbita da Terra (ticks): o ano do jogo, 10 dias de 24.000 ticks. */
    public static final double EARTH_PERIOD_TICKS = 240_000.0;

    /** Parâmetro gravitacional do sol (blocos³/tick²): o que dá à Terra o período {@link #EARTH_PERIOD_TICKS} no raio dela. */
    public static final double MU_SUN = 4.0 * Math.PI * Math.PI * EARTH_ORBIT_RADIUS * EARTH_ORBIT_RADIUS * EARTH_ORBIT_RADIUS
            / (EARTH_PERIOD_TICKS * EARTH_PERIOD_TICKS);

    /** Movimento médio da Terra em torno do sol (rad por tick de relógio). */
    public static final double EARTH_MEAN_MOTION = Math.sqrt(MU_SUN / (EARTH_ORBIT_RADIUS * EARTH_ORBIT_RADIUS * EARTH_ORBIT_RADIUS));

    /** Movimento médio de Marte (rad por tick de relógio). */
    public static final double MARS_MEAN_MOTION = Math.sqrt(MU_SUN / (MARS_ORBIT_RADIUS * MARS_ORBIT_RADIUS * MARS_ORBIT_RADIUS));

    /** Período da órbita de Marte (ticks): ~451.500, 1,881 ano. */
    public static final double MARS_PERIOD_TICKS = 2.0 * Math.PI / MARS_MEAN_MOTION;

    /** Raio do sol para a física (blocos): quem passa abaixo dele é queimado. Não tem relação com o tamanho do disco no céu. */
    public static final double SUN_RADIUS = 400_000.0;

    /** Ângulo da Terra em H no relógio 0 (rad). Em H a Terra gira de +X para +Z; escolhido 0 para H = I no relógio 0. */
    public static final double EARTH_PHASE0 = 0.0;

    /** Ângulo de Marte em H no relógio 0 (rad): fixa o relógio em que a janela de lançamento abre (docs/PLANO_TIERS.md, seção 11). */
    public static final double MARS_PHASE0 = Math.toRadians(75.0);

    /** Fase de Júpiter em H no relógio 0 (graus). Escolhida com o {@code Planner} da F3 (ver {@code docs/PLANO_PLANETAS_DISTANTES.md}). */
    public static final double JUPITER_PHASE0_DEGREES = 163.0;

    /** Fase de Saturno em H no relógio 0 (graus). Escolhida com o {@code Planner} da S1 (ver {@code docs/PLANO_SATURNO.md}). */
    public static final double SATURN_PHASE0_DEGREES = 111.0;

    /**
     * Órbita de Vênus (F1 dos planetas distantes). Raio a 0,723 UA (razão real, 2.892.000 blocos); período de Kepler de 147.543
     * ticks (6,1 dias do jogo). Fase no relógio 0: a fase ideal do Hohmann para a Terra é Vênus 54° ATRÁS da Terra no lançamento
     * (Δ = −54°); a fase inicial −63,5° faz essa fase cair em t = 10.000 ticks, dentro da faixa de primeira janela do plano
     * (5.000 a 15.000). Giro próprio retrógrado (D13).
     */
    public static final Orbit VENUS_ORBIT = new Orbit(2_892_000.0, Math.toRadians(-63.5), -1);

    /**
     * Órbita de Mercúrio (F1 dos planetas distantes). Raio a 0,387 UA (1.548.000 blocos); período de Kepler de 57.780 ticks (2,4
     * dias do jogo). Fase no relógio 0: a fase ideal do Hohmann é Mercúrio 108° À FRENTE da Terra (Δ = +108°); a fase inicial
     * +61° faz essa fase cair em t = 10.000 ticks. Giro próprio prógrado.
     */
    public static final Orbit MERCURY_ORBIT = new Orbit(1_548_000.0, Math.toRadians(61.0), 1);

    /**
     * Órbita de Júpiter (F3 dos planetas distantes). Raio a 5,203 UA (20.812.000 blocos); período de Kepler de 2.848.341 ticks (118,7 dias do
     * jogo). Fase no relógio 0 provisória (ajustada com o {@code Planner} da F3 para a primeira janela cair cedo). Giro próprio prógrado.
     */
    public static final Orbit JUPITER_ORBIT = new Orbit(20_812_000.0, Math.toRadians(JUPITER_PHASE0_DEGREES), 1);

    /**
     * Órbita de Saturno (S1 de {@code docs/PLANO_SATURNO.md}). Raio a 9,537 UA (38.148.000 blocos); período de Kepler de 7.068.527 ticks
     * (294,5 dias do jogo). Giro próprio prógrado.
     */
    public static final Orbit SATURN_ORBIT = new Orbit(38_148_000.0, Math.toRadians(SATURN_PHASE0_DEGREES), 1);

    /**
     * Órbita de Ceres (F4 dos planetas distantes). Raio a 2,77 UA (11.080.000 blocos); período de Kepler de ~1.106.000 ticks (46 dias do jogo).
     * Fase no relógio 0: a fase ideal do Hohmann é Ceres 79° à frente da Terra (plano, seção 2.4); 90,7° faz essa fase cair em t = 10.000.
     * Giro próprio prógrado.
     */
    public static final Orbit CERES_ORBIT = new Orbit(11_080_000.0, Math.toRadians(90.7), 1);

    /**
     * Órbita do corpo de TESTE do cubo-esfera ({@code SolarSystem.CUBETEST}): o raio da Terra, do lado oposto do sol (fase 180° à frente
     * da Terra). Fica a 8.000.000 blocos da Terra, longe de qualquer outro corpo.
     */
    public static final Orbit CUBETEST_ORBIT = new Orbit(EARTH_ORBIT_RADIUS, EARTH_PHASE0 + Math.PI, 1);

    /**
     * Órbita circular de uma LUA em volta do planeta-pai, no referencial do pai (J: origem no planeta, eixos paralelos aos de H, sem giro): raio
     * (blocos), fase no relógio 0 (rad) e o μ do pai (blocos³/tick²). O período e o movimento médio saem de Kepler com esse μ. O sentido é o
     * prógrado (de +X para +Z), como o dos planetas.
     */
    public record SatelliteOrbit(double radius, double phase0, double parentMu) {
        /** Movimento médio (rad por tick de relógio): {@code sqrt(μ_pai / r³)}. */
        public double meanMotion() {
            return Math.sqrt(parentMu / (radius * radius * radius));
        }

        /** Período (ticks de relógio): {@code 2π / movimento médio}. */
        public double period() {
            return 2.0 * Math.PI / meanMotion();
        }

        /** Velocidade circular (blocos por tick de relógio). */
        public double speed() {
            return radius * meanMotion();
        }

        /** Ângulo da lua em J (rad, sem reduzir) no relógio {@code clock}. */
        public double angle(double clock) {
            return phase0 + meanMotion() * clock;
        }

        /** Posição relativa ao pai (em J). out = {x, y, z}. */
        public void position(double clock, double[] out) {
            circle(radius, angle(clock), out);
        }

        /** Velocidade relativa ao pai (blocos por tick de RELÓGIO). out = {vx, vy, vz}. */
        public void velocity(double clock, double[] out) {
            circleVelocity(radius, meanMotion(), angle(clock), out);
        }
    }

    /** A órbita da Terra em H (raio e fase de {@link #EARTH_PHASE0}, giro prógrado). */
    public static final Orbit EARTH_ORBIT = new Orbit(EARTH_ORBIT_RADIUS, EARTH_PHASE0, 1);

    /** A órbita de Marte em H (raio e fase de {@link #MARS_PHASE0}, giro prógrado). */
    public static final Orbit MARS_ORBIT = new Orbit(MARS_ORBIT_RADIUS, MARS_PHASE0, 1);

    private Heliocentric() {
    }

    /**
     * Órbita circular de um planeta em torno do sol, em H: raio (blocos), fase no relógio 0 (rad) e sentido do giro próprio
     * ({@code +1} prógrado, {@code −1} retrógrado). O movimento médio sai de Kepler com {@link #MU_SUN}.
     */
    public record Orbit(double radius, double phase0, int spin) {
        /** Movimento médio (rad por tick de relógio): {@code sqrt(μ_sol / r³)}. */
        public double meanMotion() {
            return Math.sqrt(MU_SUN / (radius * radius * radius));
        }

        /** Período (ticks de relógio): {@code 2π / movimento médio}. */
        public double period() {
            return 2.0 * Math.PI / meanMotion();
        }

        /** Velocidade circular (blocos por tick de relógio): {@code r · movimento médio}. */
        public double speed() {
            return radius * meanMotion();
        }

        /** Ângulo do planeta em H (rad, sem reduzir a 2π) no relógio {@code clock}. */
        public double angle(double clock) {
            return phase0 + meanMotion() * clock;
        }
    }

    /** Ângulo da Terra em H (rad, sem reduzir a 2π) no relógio {@code clock}. */
    public static double earthAngle(double clock) {
        return EARTH_ORBIT.angle(clock);
    }

    /** Ângulo de Marte em H (rad, sem reduzir) no relógio {@code clock}. */
    public static double marsAngle(double clock) {
        return MARS_ORBIT.angle(clock);
    }

    /** Posição da Terra em H. out = {x, y, z}. */
    public static void earthPosition(double clock, double[] out) {
        position(EARTH_ORBIT, clock, out);
    }

    /** Velocidade da Terra em H (blocos por tick de RELÓGIO). */
    public static void earthVelocity(double clock, double[] out) {
        velocity(EARTH_ORBIT, clock, out);
    }

    /** Posição de Marte em H. out = {x, y, z}. */
    public static void marsPosition(double clock, double[] out) {
        position(MARS_ORBIT, clock, out);
    }

    /** Velocidade de Marte em H (blocos por tick de RELÓGIO). */
    public static void marsVelocity(double clock, double[] out) {
        velocity(MARS_ORBIT, clock, out);
    }

    /** Posição de um planeta em H (círculo de {@code orbit} no instante {@code clock}). out = {x, y, z}. */
    public static void position(Orbit orbit, double clock, double[] out) {
        circle(orbit.radius(), orbit.angle(clock), out);
    }

    /** Velocidade de um planeta em H (blocos por tick de RELÓGIO). out = {vx, vy, vz}. */
    public static void velocity(Orbit orbit, double clock, double[] out) {
        circleVelocity(orbit.radius(), orbit.meanMotion(), orbit.angle(clock), out);
    }

    private static void circle(double radius, double angle, double[] out) {
        out[0] = radius * Math.cos(angle);
        out[1] = 0.0;
        out[2] = radius * Math.sin(angle);
    }

    private static void circleVelocity(double radius, double rate, double angle, double[] out) {
        out[0] = -radius * rate * Math.sin(angle);
        out[1] = 0.0;
        out[2] = radius * rate * Math.cos(angle);
    }

    /** Velocidade circular da Terra em torno do sol (blocos/tick), ~104,7. */
    public static double earthSpeed() {
        return EARTH_ORBIT.speed();
    }

    /** Velocidade circular de Marte em torno do sol (blocos/tick), ~84,8. */
    public static double marsSpeed() {
        return MARS_ORBIT.speed();
    }

    // ------------------------------------------------------------------ H <-> I

    /** Vetor de H para I (o sistema Terra-Lua) no relógio {@code clock}: {@code Ry(θ_T)·v}. {@code out} não pode ser a entrada. */
    public static void toEarthSystem(double clock, double x, double y, double z, double[] out) {
        double t = earthAngle(clock);
        double c = Math.cos(t);
        double s = Math.sin(t);
        out[0] = c * x + s * z;
        out[1] = y;
        out[2] = -s * x + c * z;
    }

    /**
     * Termo de arrasto do referencial I para um ponto FIXO em I: a velocidade que I dá, por tick de jogo, a um ponto parado nele
     * ({@code ω × r}, com {@code ω = movimento médio da Terra} e a rotação de I no sentido de {@link #toEarthSystem}). Em H, a
     * velocidade de um ponto que anda {@code v_I} em I é {@code v_E + Ry(−θ_T)·(v_I + termo)}; o termo é em I.
     * {@code clockRate} converte a taxa do relógio em taxa por tick de jogo. out = {vx, vy, vz}.
     */
    public static void earthSystemFrameTerm(double clock, double clockRate, double x, double z, double[] out) {
        double w = EARTH_MEAN_MOTION * clockRate;
        out[0] = -w * z;
        out[1] = 0.0;
        out[2] = w * x;
    }

    /** Vetor de I para H: {@code Ry(−θ_T)·v}. */
    public static void fromEarthSystem(double clock, double x, double y, double z, double[] out) {
        double t = earthAngle(clock);
        double c = Math.cos(t);
        double s = Math.sin(t);
        out[0] = c * x - s * z;
        out[1] = y;
        out[2] = s * x + c * z;
    }

    /** Posição de um planeta em I (relativa à Terra, nos eixos do sistema Terra-Lua). */
    public static void inEarthSystem(Orbit orbit, double clock, double[] out) {
        double[] p = new double[3];
        double[] e = new double[3];
        position(orbit, clock, p);
        earthPosition(clock, e);
        toEarthSystem(clock, p[0] - e[0], p[1] - e[1], p[2] - e[2], out);
    }

    /** Posição de Marte em I (relativa à Terra, nos eixos do sistema Terra-Lua). */
    public static void marsInEarthSystem(double clock, double[] out) {
        inEarthSystem(MARS_ORBIT, clock, out);
    }

    /** Distância Terra-Marte (blocos). */
    public static double earthMarsDistance(double clock) {
        double[] m = new double[3];
        marsInEarthSystem(clock, m);
        return Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
    }

    /** Ângulo de fase heliocêntrico (rad, em [0, 2π)): quanto Marte está À FRENTE da Terra na órbita. */
    public static double marsPhaseAhead(double clock) {
        double a = marsAngle(clock) - earthAngle(clock);
        a %= 2.0 * Math.PI;
        return a < 0.0 ? a + 2.0 * Math.PI : a;
    }

    /** Período sinódico Terra-Marte (ticks): de uma janela de lançamento à seguinte, ~512.000. */
    public static double synodicPeriod() {
        return 2.0 * Math.PI / (EARTH_MEAN_MOTION - MARS_MEAN_MOTION);
    }
}
