package com.spacehorizons.client.devtest;

import com.spacehorizons.client.space.RingMesh;
import com.spacehorizons.client.space.RingRenderer;

public final class SaturnRingDevtest {
    private SaturnRingDevtest() {
    }

    public static void checkConstants() {
        if (Math.abs(RingMesh.INNER_RATIO - 1.24) >= 1e-6) {
            throw new AssertionError("saturnring: inner ratio != 1.24");
        }
        if (Math.abs(RingMesh.OUTER_RATIO - 2.27) >= 1e-6) {
            throw new AssertionError("saturnring: outer ratio != 2.27");
        }
        if (Math.abs(RingRenderer.TILT_DEGREES - 26.7) >= 1e-6) {
            throw new AssertionError("saturnring: tilt != 26.7 deg");
        }
        if (RingMesh.SEGMENTS < 128) {
            throw new AssertionError("saturnring: segments < 128");
        }
    }
}
