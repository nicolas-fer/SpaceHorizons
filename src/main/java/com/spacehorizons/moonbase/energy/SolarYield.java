package com.spacehorizons.moonbase.energy;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.eclipse.Eclipses;

/**
 * Rendimento do painel solar pela distância ao sol (F5 dos planetas distantes, seção 3.9 do plano): a luz cai com o quadrado da distância, então
 * o painel rende {@code (r_Terra / r)²} do que rende na Terra: ~190% em Vênus (0,72 UA), ~43% em Marte, ~13% em Ceres (2,77 UA) e ~3,7% em
 * Júpiter e nas luas dele (5,2 UA). Uma lua vale o rendimento do planeta que ela orbita (a distância ao sol é a do planeta). No espaço aberto
 * (sem planeta) o rendimento é 1, como o sol sempre alto que o painel já via ali. O rendimento tem teto de {@link #MAX} (decisão do usuário,
 * 02/11/2026): Mercúrio daria ~667% e quebraria a economia de energia, então fica em 300%.
 */
public final class SolarYield {
    /** Teto do rendimento: 3 vezes o da Terra. */
    public static final double MAX = 3.0;

    private SolarYield() {
    }

    /** O rendimento para um raio de órbita em volta do sol (blocos): {@code (raio da Terra / raio)²}, até {@link #MAX}. */
    public static double forOrbitRadius(double orbitRadius) {
        double earth = SolarSystem.EARTH.orbit().radius();
        return orbitRadius <= 0.0 ? 1.0 : Math.min(MAX, (earth / orbitRadius) * (earth / orbitRadius));
    }

    /** O rendimento no corpo {@code body}: o da órbita dele em volta do sol, ou a do pai dele se ele é uma lua. */
    public static double forBody(SolarSystem.Body body) {
        SolarSystem.Body b = body;
        while (b != null && b.orbit() == null) {
            b = b.parent();
        }
        return b == null ? 1.0 : forOrbitRadius(b.orbit().radius());
    }

    /**
     * O rendimento no corpo {@code body} no relógio do espaço {@code clock}: o {@link #forBody(SolarSystem.Body)} vezes a fração do disco do sol
     * que o corpo vê ({@link Eclipses}, D15). Zero na umbra de Júpiter sobre uma lua dele; fora de eclipse (e em qualquer corpo sem eclipse) é
     * igual ao {@code forBody(body)}.
     */
    public static double forBody(SolarSystem.Body body, double clock) {
        return forBody(body) * Eclipses.sunVisibleFraction(body, clock);
    }
}
