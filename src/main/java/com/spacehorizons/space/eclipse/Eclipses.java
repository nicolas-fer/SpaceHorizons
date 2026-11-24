package com.spacehorizons.space.eclipse;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * Eclipses de um planeta sobre as luas dele (D15, docs/PLANO_ECLIPSES.md): a fração do disco do sol que uma lua vê quando o planeta-pai passa na
 * frente. Java puro, sem Minecraft: lê só as posições de {@link SolarSystem} (em H, o sol na origem) e os raios dos corpos.
 *
 * <p>A conta é a de discos no céu da lua: o sol com raio angular {@code asin(R_sol / d_sol)} e o pai com {@code asin(R_pai / d_pai)}, separados
 * pelo ângulo entre as duas direções. A fração visível é {@code 1 − área da sobreposição / área do disco do sol}: 1 é sol pleno, 0 é umbra
 * (o pai cobre o sol inteiro), entre os dois é penumbra (eclipse parcial, ou anular se o pai fosse menor que o sol).
 */
public final class Eclipses {
    /**
     * A Lua da Terra também tem eclipse com a mesma conta? Desligado: é a opção do plano (seção 5), e ligar muda o rendimento do painel e o céu
     * da Lua, que hoje não têm eclipse.
     */
    public static final boolean EARTH_MOON_ECLIPSES = false;

    private Eclipses() {
    }

    /** A lua de Júpiter (ou a Lua, com {@link #EARTH_MOON_ECLIPSES}) tem eclipse do pai? Os outros corpos (planetas) não. */
    public static boolean appliesTo(SolarSystem.Body body) {
        if (body == null || body.parent() == null) {
            return false;
        }
        return body.parent() == SolarSystem.JUPITER || EARTH_MOON_ECLIPSES && body == SolarSystem.MOON;
    }

    /**
     * A fração do disco do sol que o corpo {@code body} vê em {@code clock} (relógio do espaço, ticks): 1 fora de eclipse e nos corpos sem
     * eclipse ({@link #appliesTo}), 0 na umbra, entre os dois na penumbra.
     */
    public static double sunVisibleFraction(SolarSystem.Body body, double clock) {
        if (!appliesTo(body)) {
            return 1.0;
        }
        double[] self = new double[3];
        double[] parent = new double[3];
        body.heliocentricPositionAt(clock, self);
        body.parent().heliocentricPositionAt(clock, parent);
        return sunVisibleFraction(new double[3], Heliocentric.SUN_RADIUS, parent, body.parent().planet().radius(), self);
    }

    /**
     * A conta geométrica pura: o sol (centro {@code sun}, raio {@code sunRadius}) visto de {@code observer} com o corpo ({@code occluder},
     * {@code occluderRadius}) na frente. Posições na mesma unidade dos raios. Dentro do corpo, 0.
     */
    public static double sunVisibleFraction(double[] sun, double sunRadius, double[] occluder, double occluderRadius, double[] observer) {
        double[] toSun = {sun[0] - observer[0], sun[1] - observer[1], sun[2] - observer[2]};
        double[] toOcc = {occluder[0] - observer[0], occluder[1] - observer[1], occluder[2] - observer[2]};
        double dSun = Math.sqrt(toSun[0] * toSun[0] + toSun[1] * toSun[1] + toSun[2] * toSun[2]);
        double dOcc = Math.sqrt(toOcc[0] * toOcc[0] + toOcc[1] * toOcc[1] + toOcc[2] * toOcc[2]);
        if (dOcc <= occluderRadius) {
            return 0.0;
        }
        if (dSun <= sunRadius) {
            return 1.0;
        }
        double rs = Math.asin(sunRadius / dSun);
        double ro = Math.asin(occluderRadius / dOcc);
        double cos = (toSun[0] * toOcc[0] + toSun[1] * toOcc[1] + toSun[2] * toOcc[2]) / (dSun * dOcc);
        double d = Math.acos(Math.max(-1.0, Math.min(1.0, cos)));
        return 1.0 - overlapArea(rs, ro, d) / (Math.PI * rs * rs);
    }

    /** Área da interseção de dois discos de raios {@code a} e {@code b} com os centros a distância {@code d}. */
    static double overlapArea(double a, double b, double d) {
        if (d >= a + b) {
            return 0.0;
        }
        if (d <= Math.abs(a - b)) {
            double small = Math.min(a, b);
            return Math.PI * small * small;
        }
        double ca = Math.max(-1.0, Math.min(1.0, (d * d + a * a - b * b) / (2.0 * d * a)));
        double cb = Math.max(-1.0, Math.min(1.0, (d * d + b * b - a * a) / (2.0 * d * b)));
        double kite = Math.sqrt(Math.max(0.0, (-d + a + b) * (d + a - b) * (d - a + b) * (d + a + b)));
        return a * a * Math.acos(ca) + b * b * Math.acos(cb) - 0.5 * kite;
    }

    /** Período orbital da lua em volta do pai (ticks de relógio): o de Kepler, o mesmo de {@code satellite} em {@link SolarSystem}. */
    public static double periodTicks(Heliocentric.SatelliteOrbit orbit) {
        return orbit.period();
    }

    /**
     * Intervalo entre dois eclipses da mesma lua (ticks): o período SINÓDICO {@code 2π / (n − n_pai)}, com {@code n} o movimento médio da lua
     * e {@code n_pai} o do pai em volta do sol. É maior que {@link #periodTicks}, porque a linha sol-pai também gira (prógrada, como a lua) e
     * a lua tem de alcançá-la.
     */
    public static double intervalTicks(Heliocentric.SatelliteOrbit orbit, Heliocentric.Orbit parentOrbit) {
        return 2.0 * Math.PI / (orbit.meanMotion() - parentOrbit.meanMotion());
    }

    /**
     * Duração de um eclipse passando pelo centro do disco (ticks), do primeiro ao último contato: {@code 2 (ro + rs) / k}, com {@code ro} e
     * {@code rs} os raios angulares do pai e do sol vistos da lua e {@code k = (n − n_pai) · (1 − r / (d_sol + r))} a taxa com que o ângulo
     * entre o pai e o sol varia: {@code n − n_pai} porque a linha sol-pai gira junto, e o fator de paralaxe porque o sol está a distância
     * finita. As órbitas das luas e a do pai são coplanares, então o eclipse é sempre central. É a conta da tabela do doc; a simulação por
     * {@link #sunVisibleFraction(SolarSystem.Body, double)} confere.
     */
    public static double centralDurationTicks(Heliocentric.SatelliteOrbit orbit, double parentRadius, Heliocentric.Orbit parentOrbit) {
        return 2.0 * (parentAngularRadius(orbit, parentRadius) + sunAngularRadius(orbit, parentOrbit)) / contactRate(orbit, parentOrbit);
    }

    /** Duração só da umbra (sol todo coberto) em ticks: {@code 2 (ro − rs) / k}, ou 0 se o pai parece menor que o sol. */
    public static double umbraDurationTicks(Heliocentric.SatelliteOrbit orbit, double parentRadius, Heliocentric.Orbit parentOrbit) {
        double span = parentAngularRadius(orbit, parentRadius) - sunAngularRadius(orbit, parentOrbit);
        return Math.max(0.0, 2.0 * span / contactRate(orbit, parentOrbit));
    }

    private static double parentAngularRadius(Heliocentric.SatelliteOrbit orbit, double parentRadius) {
        return Math.asin(parentRadius / orbit.radius());
    }

    private static double sunAngularRadius(Heliocentric.SatelliteOrbit orbit, Heliocentric.Orbit parentOrbit) {
        return Math.asin(Heliocentric.SUN_RADIUS / (parentOrbit.radius() + orbit.radius()));
    }

    private static double contactRate(Heliocentric.SatelliteOrbit orbit, Heliocentric.Orbit parentOrbit) {
        return (orbit.meanMotion() - parentOrbit.meanMotion()) * (1.0 - orbit.radius() / (parentOrbit.radius() + orbit.radius()));
    }
}
