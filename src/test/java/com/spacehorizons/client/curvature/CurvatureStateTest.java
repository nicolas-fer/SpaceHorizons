package com.spacehorizons.client.curvature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CurvatureStateTest {
    @Test
    void cloudsKeepTheFullRangeUpToTheLayerAndFadeAway() {
        assertEquals(128, CurvatureState.cloudRangeAt(0.0, 128));
        assertEquals(128, CurvatureState.cloudRangeAt(150.0, 128));
        assertEquals(64, CurvatureState.cloudRangeAt(200.0, 128));
        assertEquals(32, CurvatureState.cloudRangeAt(300.0, 128));
        assertEquals(0, CurvatureState.cloudRangeAt(800.0, 128), "de cima, sem nuvem");
        assertEquals(0, CurvatureState.cloudRangeAt(1.0e7, 128));
        for (double altitude = 0.0; altitude < 1_000.0; altitude += 10.0) {
            assertTrue(CurvatureState.cloudRangeAt(altitude + 10.0, 128) <= CurvatureState.cloudRangeAt(altitude, 128));
        }
    }
}
