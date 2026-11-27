package com.spacehorizons.client.planetmesh;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class LodBandGuardTest {
    @Test
    void anEmptyBuildHasNoGeometry() {
        assertFalse(LodBandGuard.hasGeometry(0, ByteBuffer.allocate(0)));
        assertFalse(LodBandGuard.hasGeometry(0, ByteBuffer.allocate(20)));
        assertFalse(LodBandGuard.hasGeometry(1, ByteBuffer.allocate(0)));
        assertTrue(LodBandGuard.hasGeometry(1, ByteBuffer.allocate(20)));
        assertFalse(LodBandGuard.hasMesh(ByteBuffer.allocate(0), ByteBuffer.allocate(20)));
        assertFalse(LodBandGuard.hasMesh(ByteBuffer.allocate(20), ByteBuffer.allocate(0)));
        ByteBuffer spent = ByteBuffer.allocate(20);
        spent.position(spent.limit());
        assertFalse(LodBandGuard.hasMesh(spent, ByteBuffer.allocate(20)));
        assertTrue(LodBandGuard.hasMesh(ByteBuffer.allocate(20), ByteBuffer.allocate(12)));
    }

    @Test
    void anErrorBlocksOnlyUntilTheWorldChanges() {
        LodBandGuard guard = new LodBandGuard();
        Object first = new Object();
        assertFalse(guard.blocked(first));
        guard.trip();
        assertTrue(guard.blocked(first));
        assertTrue(guard.blocked(first), "não tenta de novo a cada quadro");
        assertFalse(guard.blocked(new Object()), "outra dimensão religa");
    }

    @Test
    void clearingUnblocksTheSameWorld() {
        LodBandGuard guard = new LodBandGuard();
        Object world = new Object();
        guard.blocked(world);
        guard.trip();
        guard.clear();
        assertFalse(guard.blocked(world));
    }
}
