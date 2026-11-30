package com.spacehorizons.ship.spike.air;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;

public final class ShipAirFloodFill {
    public record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    public enum Status {
        SEALED,
        LEAK,
        BLOCKED
    }

    public record Result(Status status, int volume, LongOpenHashSet cells, long elapsedNanos) {
        public boolean sealed() {
            return status == Status.SEALED;
        }
    }

    private static final int[][] FACES = {
        {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private ShipAirFloodFill() {
    }

    public static Result scan(ShipAirSpace space, Bounds bounds, int sx, int sy, int sz) {
        long startNanos = System.nanoTime();
        if (!bounds.contains(sx, sy, sz) || space.at(sx, sy, sz) != ShipAirSpace.Cell.AIR) {
            return new Result(Status.BLOCKED, 0, new LongOpenHashSet(), System.nanoTime() - startNanos);
        }

        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        long first = BlockPos.asLong(sx, sy, sz);
        seen.add(first);
        queue.enqueue(first);

        while (!queue.isEmpty()) {
            long packed = queue.dequeueLong();
            int x = BlockPos.getX(packed);
            int y = BlockPos.getY(packed);
            int z = BlockPos.getZ(packed);
            for (int[] f : FACES) {
                int nx = x + f[0];
                int ny = y + f[1];
                int nz = z + f[2];
                if (!bounds.contains(nx, ny, nz)) {
                    return new Result(Status.LEAK, seen.size(), seen, System.nanoTime() - startNanos);
                }
                ShipAirSpace.Cell cell = space.at(nx, ny, nz);
                if (cell == ShipAirSpace.Cell.WALL) {
                    continue;
                }
                if (cell == ShipAirSpace.Cell.VACUUM) {
                    return new Result(Status.LEAK, seen.size(), seen, System.nanoTime() - startNanos);
                }
                long next = BlockPos.asLong(nx, ny, nz);
                if (seen.add(next)) {
                    queue.enqueue(next);
                }
            }
        }

        return new Result(Status.SEALED, seen.size(), seen, System.nanoTime() - startNanos);
    }
}
