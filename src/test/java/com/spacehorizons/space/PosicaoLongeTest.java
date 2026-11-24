package com.spacehorizons.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PosicaoLongeTest {
    private static final double SATURN_SUN_DISTANCE = 38_150_000.0;
    private static final double SATURN_LOW_ORBIT_RADIUS = 265_759.0;

    @Test
    void roundTripAt38MillionBlocksWithinTolerance() {
        double sx = SATURN_SUN_DISTANCE - 4_000_000.0;
        double sy = SATURN_LOW_ORBIT_RADIUS;
        double sz = 123_456.789;
        double clock = 730_000.5;

        double[] spaceDim = new double[3];
        SpaceDimension.fromSpace(sx, sy, sz, spaceDim);

        double[] backE = new double[3];
        SpaceDimension.toSpace(spaceDim[0], spaceDim[1], spaceDim[2], backE);

        double[] inertial = new double[3];
        InertialFrame.toInertial(clock, backE[0], backE[1], backE[2], inertial);

        long bitsX = Double.doubleToRawLongBits(inertial[0]);
        long bitsY = Double.doubleToRawLongBits(inertial[1]);
        long bitsZ = Double.doubleToRawLongBits(inertial[2]);

        double rx = Double.longBitsToDouble(bitsX);
        double ry = Double.longBitsToDouble(bitsY);
        double rz = Double.longBitsToDouble(bitsZ);

        double[] restoredE = new double[3];
        InertialFrame.toEarthFixed(clock, rx, ry, rz, restoredE);

        double dx = restoredE[0] - sx;
        double dy = restoredE[1] - sy;
        double dz = restoredE[2] - sz;
        double error = Math.sqrt(dx * dx + dy * dy + dz * dz);

        assertTrue(error < 0.01, "Expected round-trip error < 0.01 blocks, got " + error);
        assertEquals(4.0f, Math.ulp((float) SATURN_SUN_DISTANCE));
    }

    @Test
    void roundTripNearEarthHasNoRegression() {
        double sx = 109_304.0;
        double sy = -5_000.25;
        double sz = 12_345.5;
        double clock = 12_345.25;

        double[] spaceDim = new double[3];
        SpaceDimension.fromSpace(sx, sy, sz, spaceDim);

        double[] backE = new double[3];
        SpaceDimension.toSpace(spaceDim[0], spaceDim[1], spaceDim[2], backE);

        double[] inertial = new double[3];
        InertialFrame.toInertial(clock, backE[0], backE[1], backE[2], inertial);

        double[] restoredE = new double[3];
        InertialFrame.toEarthFixed(clock, inertial[0], inertial[1], inertial[2], restoredE);

        double dx = restoredE[0] - sx;
        double dy = restoredE[1] - sy;
        double dz = restoredE[2] - sz;
        double error = Math.sqrt(dx * dx + dy * dy + dz * dz);

        assertTrue(error < 1e-6, "Expected near-Earth round-trip error < 1e-6 blocks, got " + error);
    }
}
