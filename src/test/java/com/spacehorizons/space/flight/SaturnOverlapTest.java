package com.spacehorizons.space.flight;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaturnOverlapTest {

    @Test
    void saturnScaleAndSoiMatchPlan() {
        assertEquals(260_759.0, SolarSystem.SATURN_PLANET.radius(), 1.0);
        assertEquals(0.24, SolarSystem.SATURN_PLANET.surfaceGravity(), 0.005);

        double jupSoi = BodyPhysics.of(SolarSystem.JUPITER).soiRadius();
        double satSoi = BodyPhysics.of(SolarSystem.SATURN).soiRadius();
        assertEquals(8_259_067.0, jupSoi, 1_000.0);
        assertEquals(9_352_709.0, satSoi, 1_000.0);

        double minDist = Heliocentric.SATURN_ORBIT.radius() - Heliocentric.JUPITER_ORBIT.radius();
        assertEquals(17_336_000.0, minDist, 1.0);

        double overlap = (jupSoi + satSoi) - minDist;
        assertEquals(275_776.0, overlap, 2_000.0);

        double entrySum = 0.95 * jupSoi + 0.95 * satSoi;
        assertTrue(entrySum < minDist, "Esferas de entrada (95%) não podem se tocar");
    }

    @Test
    void dominantAtHasSingleSwitchPointInConjunction() {
        double dPhase = Heliocentric.SATURN_ORBIT.phase0() - Heliocentric.JUPITER_ORBIT.phase0();
        double dOmega = Heliocentric.JUPITER_ORBIT.meanMotion() - Heliocentric.SATURN_ORBIT.meanMotion();
        double period = 2.0 * Math.PI / dOmega;
        double conjunctionClock = ((dPhase / dOmega) % period + period) % period;

        V3 jup = SoiTracker.inEarthCenter(SolarSystem.JUPITER, conjunctionClock);
        V3 sat = SoiTracker.inEarthCenter(SolarSystem.SATURN, conjunctionClock);
        double dx = sat.x() - jup.x();
        double dz = sat.z() - jup.z();
        double dist = Math.hypot(dx, dz);
        double ux = dx / dist;
        double uz = dz / dist;

        SolarSystem.Body prev = null;
        int switches = 0;
        for (double d = 7_500_000.0; d <= 8_500_000.0; d += 10_000.0) {
            SolarSystem.Body dom = SoiTracker.dominantAt(new V3(jup.x() + ux * d, 0, jup.z() + uz * d), conjunctionClock);
            if (prev != null && dom != prev) {
                switches++;
            }
            prev = dom;
        }
        assertEquals(1, switches, "Deve haver exatamente um ponto de troca entre Júpiter e Saturno");
    }
}
