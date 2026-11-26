package com.spacehorizons.space.eclipse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/** Eclipses de Júpiter nas luas (D15): sol pleno, umbra, penumbra e a duração da tabela de docs/PLANO_ECLIPSES.md. */
class EclipsesTest {
    private static final double[] SUN = {0, 0, 0};
    private static final double SUN_R = 400_000;
    private static final double[] JUP = {20_000_000, 0, 0};
    private static final double JUP_R = 300_000;

    @Test
    void plenoSolQuandoOPaiNaoEstaNaFrente() {
        // a lua entre o sol e Júpiter: o sol inteiro, Júpiter atrás
        assertEquals(1.0, Eclipses.sunVisibleFraction(SUN, SUN_R, JUP, JUP_R, new double[] {19_000_000, 0, 0}), 1e-12);
        // a lua a 90 graus do eixo sol-Júpiter
        assertEquals(1.0, Eclipses.sunVisibleFraction(SUN, SUN_R, JUP, JUP_R, new double[] {20_000_000, 3_000_000, 0}), 1e-12);
    }

    @Test
    void umbraQuandoOPaiCobreOSolInteiro() {
        // atrás de Júpiter na reta sol-Júpiter: o disco de Júpiter (~12 graus) engole o do sol (~1 grau)
        assertEquals(0.0, Eclipses.sunVisibleFraction(SUN, SUN_R, JUP, JUP_R, new double[] {21_400_000, 0, 0}), 1e-12);
        // dentro do pai também é zero
        assertEquals(0.0, Eclipses.sunVisibleFraction(SUN, SUN_R, JUP, JUP_R, new double[] {20_100_000, 0, 0}), 1e-12);
    }

    @Test
    void penumbraDaUmaFracaoEntreZeroEUm() {
        double distance = 1_400_000;
        double sunDistance = JUP[0] + distance;
        double edge = Math.asin(JUP_R / distance);
        double sunAngular = Math.asin(SUN_R / sunDistance);
        // a borda de Júpiter sobre o centro do sol: perto de metade (a borda é quase reta frente ao disco do sol)
        assertEquals(0.5, visibleAtSeparation(edge, distance, sunDistance), 0.05);
        double thin = visibleAtSeparation(edge + sunAngular * 0.9, distance, sunDistance);
        assertTrue(thin > 0.9 && thin < 1.0, "só a ponta do disco coberta: " + thin);
        double deep = visibleAtSeparation(edge - sunAngular * 0.9, distance, sunDistance);
        assertTrue(deep > 0.0 && deep < 0.1, "quase tudo coberto: " + deep);
        assertEquals(1.0, visibleAtSeparation(edge + sunAngular * 1.01, distance, sunDistance), 1e-12, "fora do primeiro contato");
        assertEquals(0.0, visibleAtSeparation(edge - sunAngular * 1.01, distance, sunDistance), 1e-12, "dentro do último contato");
    }

    /** A fração com o centro do sol {@code separation} (rad) fora do centro de Júpiter, vista de uma lua a {@code distance} dele. */
    private static double visibleAtSeparation(double separation, double distance, double sunDistance) {
        double[] observer = {0, 0, 0};
        double[] occluder = {distance, 0, 0};
        double[] sun = {sunDistance * Math.cos(separation), 0, sunDistance * Math.sin(separation)};
        return Eclipses.sunVisibleFraction(sun, SUN_R, occluder, JUP_R, observer);
    }

    @Test
    void asLuasDeJupiterUsamAsPosicoesRealsDoSistema() {
        for (SolarSystem.Body moon : new SolarSystem.Body[] {SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO}) {
            assertTrue(Eclipses.appliesTo(moon));
        }
        double min = 1.0;
        double max = 0.0;
        boolean penumbra = false;
        for (double clock = 0; clock < Eclipses.periodTicks(SolarSystem.IO_ORBIT); clock += 50) {
            double f = Eclipses.sunVisibleFraction(SolarSystem.IO, clock);
            min = Math.min(min, f);
            max = Math.max(max, f);
            penumbra |= f > 0.0 && f < 1.0;
        }
        assertEquals(0.0, min, 1e-9, "Io entra na umbra");
        assertEquals(1.0, max, 1e-9, "Io tem sol pleno fora do eclipse");
        assertTrue(penumbra, "e passa pela penumbra");
        assertFalse(Eclipses.appliesTo(SolarSystem.EARTH));
        assertFalse(Eclipses.appliesTo(SolarSystem.JUPITER));
        assertFalse(Eclipses.appliesTo(SolarSystem.MARS));
        assertFalse(Eclipses.appliesTo(SolarSystem.MOON), "a Lua da Terra fica de fora (opção do plano)");
        assertEquals(1.0, Eclipses.sunVisibleFraction(SolarSystem.MARS, 12_345.0), 0.0);
        assertEquals(1.0, Eclipses.sunVisibleFraction(SolarSystem.EARTH, 12_345.0), 0.0);
    }

    /** A tabela do doc: período, intervalo entre eclipses, duração total (1º ao último contato) e da umbra, em ticks. */
    @Test
    void aTabelaDoDocConfereComAsOrbitasDoMod() {
        double jupiterRadius = SolarSystem.JUPITER.planet().radius();
        Heliocentric.Orbit jupiter = Heliocentric.JUPITER_ORBIT;
        Object[][] table = {
            {SolarSystem.IO_ORBIT, 154_575.0, 163_445.0, 13_681.0, 11_681.0},
            {SolarSystem.EUROPA_ORBIT, 310_167.0, 348_069.0, 19_635.0, 15_376.0},
            {SolarSystem.GANYMEDE_ORBIT, 625_003.0, 800_697.0, 31_520.0, 21_722.0},
            {SolarSystem.CALLISTO_ORBIT, 1_457_973.0, 2_986_838.0, 80_851.0, 44_304.0},
        };
        for (Object[] row : table) {
            Heliocentric.SatelliteOrbit orbit = (Heliocentric.SatelliteOrbit) row[0];
            assertEquals((double) row[1], Eclipses.periodTicks(orbit), 1.0);
            assertEquals((double) row[2], Eclipses.intervalTicks(orbit, jupiter), 1.0);
            assertEquals((double) row[3], Eclipses.centralDurationTicks(orbit, jupiterRadius, jupiter), 2.0);
            assertEquals((double) row[4], Eclipses.umbraDurationTicks(orbit, jupiterRadius, jupiter), 2.0);
        }
    }

    /** A simulação com as posições reais: o primeiro eclipse completo de Io dura o que a tabela diz (1%: Júpiter também anda em volta do sol). */
    @Test
    void aDuracaoDeUmEclipseDeIoConfereComATabela() {
        double step = 5.0;
        double end = 1.5 * Eclipses.periodTicks(SolarSystem.IO_ORBIT);
        double start = -1;
        double stop = -1;
        double umbraStart = -1;
        double umbraStop = -1;
        boolean wasInEclipse = Eclipses.sunVisibleFraction(SolarSystem.IO, 0.0) < 1.0;
        for (double clock = step; clock < end && stop < 0; clock += step) {
            double f = Eclipses.sunVisibleFraction(SolarSystem.IO, clock);
            boolean inEclipse = f < 1.0;
            if (inEclipse && !wasInEclipse) {
                start = clock;
            }
            if (start >= 0 && f == 0.0) {
                if (umbraStart < 0) {
                    umbraStart = clock;
                }
                umbraStop = clock;
            }
            if (!inEclipse && wasInEclipse && start >= 0) {
                stop = clock;
            }
            wasInEclipse = inEclipse;
        }
        assertTrue(start >= 0 && stop > start, "achou um eclipse completo de Io");
        assertEquals(13_681.0, stop - start, 13_681.0 * 0.01, "duração total do eclipse de Io (tabela do doc)");
        assertEquals(11_681.0, umbraStop - umbraStart, 11_681.0 * 0.01, "duração da umbra de Io (tabela do doc)");
    }
}
