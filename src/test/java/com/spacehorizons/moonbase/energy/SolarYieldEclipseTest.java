package com.spacehorizons.moonbase.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.eclipse.Eclipses;

/** O painel solar com o eclipse de Júpiter (D15): zero na umbra, o de sempre fora do eclipse. */
class SolarYieldEclipseTest {
    @Test
    void oPainelZeraNaUmbraEFicaIntactoForaDoEclipse() {
        SolarSystem.Body io = SolarSystem.IO;
        double base = SolarYield.forBody(io);
        boolean umbra = false;
        boolean full = false;
        boolean partial = false;
        for (double clock = 0; clock < 160_000; clock += 25) {
            double fraction = Eclipses.sunVisibleFraction(io, clock);
            double yield = SolarYield.forBody(io, clock);
            assertEquals(base * fraction, yield, 1e-12);
            if (fraction == 0.0) {
                umbra = true;
                assertEquals(0.0, yield, 0.0, "umbra: o painel não gera");
            } else if (fraction == 1.0) {
                full = true;
                assertEquals(base, yield, 0.0, "fora do eclipse: o rendimento de sempre");
            } else {
                partial = true;
                assertTrue(yield > 0.0 && yield < base, "penumbra: entre zero e o rendimento");
            }
        }
        assertTrue(umbra && full && partial, "um período de Io tem sol pleno, penumbra e umbra");
    }

    @Test
    void foraDasLuasDeJupiterNadaMuda() {
        for (SolarSystem.Body body : new SolarSystem.Body[] {SolarSystem.EARTH, SolarSystem.MOON, SolarSystem.MARS, SolarSystem.VENUS,
                SolarSystem.MERCURY, SolarSystem.CERES, SolarSystem.JUPITER}) {
            for (double clock : new double[] {0.0, 33_333.0, 99_000.5, 250_000.0}) {
                assertEquals(SolarYield.forBody(body), SolarYield.forBody(body, clock), 0.0);
            }
        }
    }
}
