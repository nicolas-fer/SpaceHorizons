package com.spacehorizons.client.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** O disco de Vênus e Mercúrio no céu: a fase (sombreado pela luz do sol) e a malha, sem GPU. */
class PlanetDiscTest {
    @Test
    void theSunsideIsFullyLitAndTheFarSideIsTheNightLevel() {
        assertEquals(1.0, PlanetDisc.brightness(0, 0, 1, 0, 0, 1), 1e-12);
        assertEquals(PlanetDisc.NIGHT, PlanetDisc.brightness(0, 0, -1, 0, 0, 1), 1e-12);
    }

    @Test
    void theTerminatorIsHalfLitAndSmooth() {
        // a normal perpendicular à luz (o meio do terminador): metade do brilho
        double half = PlanetDisc.brightness(1, 0, 0, 0, 0, 1);
        assertEquals(0.5, half, 0.05);
        double a = PlanetDisc.brightness(Math.sqrt(1 - 0.0004), 0, 0.02, 0, 0, 1);
        double b = PlanetDisc.brightness(Math.sqrt(1 - 0.0016), 0, 0.04, 0, 0, 1);
        assertTrue(a < b, "o brilho cresce ao longo do terminador");
    }

    @Test
    void theHaloEndsTransparentAndTheLimbIsOpaque() {
        int halo = PlanetDisc.color(0xFFFFFF, PlanetDisc.RING.length - 1, 0.0, new double[] {0, 0, 1});
        int limb = PlanetDisc.color(0xFFFFFF, 3, 0.0, new double[] {0, 0, 1});
        assertEquals(0, halo >>> 24);
        assertEquals(230, limb >>> 24);
    }

    @Test
    void theMeshHasTheCountTheBufferWasSizedFor() {
        assertEquals(PlanetDisc.SEGMENTS * 3 + (PlanetDisc.RING.length - 2) * PlanetDisc.SEGMENTS * 6, PlanetDisc.VERTEX_COUNT);
    }
}
