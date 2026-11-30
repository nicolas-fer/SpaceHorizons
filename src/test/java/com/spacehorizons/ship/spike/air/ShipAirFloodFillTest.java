package com.spacehorizons.ship.spike.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class ShipAirFloodFillTest {
    private static final class FakeWorld implements ShipAirSpace {
        private final Set<Long> walls = new HashSet<>();
        private final Set<Long> windows = new HashSet<>();
        private final Set<Long> airlocksClosed = new HashSet<>();
        private final Set<Long> airlocksOpen = new HashSet<>();

        void setWall(int x, int y, int z) {
            walls.add(BlockPos.asLong(x, y, z));
        }

        void clearBlock(int x, int y, int z) {
            long p = BlockPos.asLong(x, y, z);
            walls.remove(p);
            windows.remove(p);
            airlocksClosed.remove(p);
            airlocksOpen.remove(p);
        }

        void setWindow(int x, int y, int z) {
            clearBlock(x, y, z);
            windows.add(BlockPos.asLong(x, y, z));
        }

        void setAirlock(int x, int y, int z, boolean open) {
            clearBlock(x, y, z);
            if (open) {
                airlocksOpen.add(BlockPos.asLong(x, y, z));
            } else {
                airlocksClosed.add(BlockPos.asLong(x, y, z));
            }
        }

        @Override
        public Cell at(int x, int y, int z) {
            long p = BlockPos.asLong(x, y, z);
            if (walls.contains(p) || windows.contains(p) || airlocksClosed.contains(p)) {
                return Cell.WALL;
            }
            if (airlocksOpen.contains(p)) {
                return Cell.AIR;
            }
            return Cell.AIR;
        }
    }

    private static FakeWorld buildHollowBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        FakeWorld world = new FakeWorld();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ) {
                        world.setWall(x, y, z);
                    }
                }
            }
        }
        return world;
    }

    @Test
    void holeInHullLeaksAndPluggingSeals() {
        ShipAirFloodFill.Bounds bounds = new ShipAirFloodFill.Bounds(0, 0, 0, 15, 15, 15);
        FakeWorld world = buildHollowBox(2, 2, 2, 8, 8, 8);
        world.clearBlock(5, 5, 2);

        ShipAirFloodFill.Result leaked = ShipAirFloodFill.scan(world, bounds, 5, 5, 5);
        assertEquals(ShipAirFloodFill.Status.LEAK, leaked.status());
        assertFalse(leaked.sealed());

        world.setWall(5, 5, 2);
        ShipAirFloodFill.Result sealed = ShipAirFloodFill.scan(world, bounds, 5, 5, 5);
        assertEquals(ShipAirFloodFill.Status.SEALED, sealed.status());
        assertTrue(sealed.sealed());
        assertEquals(125, sealed.volume());
    }

    @Test
    void airlockOpenLeaksAndClosedSeals() {
        ShipAirFloodFill.Bounds bounds = new ShipAirFloodFill.Bounds(0, 0, 0, 15, 15, 15);
        FakeWorld world = buildHollowBox(2, 2, 2, 8, 8, 8);
        world.setWindow(5, 5, 8);
        world.setAirlock(5, 4, 2, true);

        ShipAirFloodFill.Result openResult = ShipAirFloodFill.scan(world, bounds, 5, 5, 5);
        assertEquals(ShipAirFloodFill.Status.LEAK, openResult.status());
        assertFalse(openResult.sealed());

        world.setAirlock(5, 4, 2, false);
        ShipAirFloodFill.Result closedResult = ShipAirFloodFill.scan(world, bounds, 5, 5, 5);
        assertEquals(ShipAirFloodFill.Status.SEALED, closedResult.status());
        assertTrue(closedResult.sealed());
        assertEquals(125, closedResult.volume());
    }

    @Test
    void hollow64CubeCompletesUnder50Ms() {
        ShipAirFloodFill.Bounds bounds = new ShipAirFloodFill.Bounds(0, 0, 0, 63, 63, 63);
        ShipAirSpace space = (x, y, z) -> {
            if (x == 0 || x == 63 || y == 0 || y == 63 || z == 0 || z == 63) {
                return ShipAirSpace.Cell.WALL;
            }
            return ShipAirSpace.Cell.AIR;
        };

        // Warmup JIT
        ShipAirFloodFill.scan(space, bounds, 32, 32, 32);

        ShipAirFloodFill.Result result = ShipAirFloodFill.scan(space, bounds, 32, 32, 32);
        double elapsedMs = result.elapsedNanos() / 1_000_000.0;
        System.out.printf("S8 64x64x64 hollow hull: status=%s volume=%d time=%.2f ms%n",
                result.status(), result.volume(), elapsedMs);

        assertEquals(ShipAirFloodFill.Status.SEALED, result.status());
        assertEquals(62 * 62 * 62, result.volume());
        assertTrue(elapsedMs < 50.0, "Expected < 50 ms, got " + elapsedMs + " ms");
    }
}
