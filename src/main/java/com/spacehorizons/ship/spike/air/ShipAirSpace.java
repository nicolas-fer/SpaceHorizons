package com.spacehorizons.ship.spike.air;

import com.spacehorizons.ship.block.ShipAirlockBlock;
import com.spacehorizons.ship.block.ShipWindowBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface ShipAirSpace {
    enum Cell {
        WALL,
        AIR,
        VACUUM
    }

    Cell at(int x, int y, int z);

    static ShipAirSpace fromServerLevel(ServerLevel level, ShipAirFloodFill.Bounds bounds) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            if (!bounds.contains(x, y, z)) {
                return Cell.VACUUM;
            }
            cursor.set(x, y, z);
            if (!level.isLoaded(cursor)) {
                return Cell.VACUUM;
            }
            BlockState state = level.getBlockState(cursor);
            Block block = state.getBlock();
            if (block instanceof ShipWindowBlock) {
                return Cell.WALL;
            }
            if (block instanceof ShipAirlockBlock) {
                return state.getValue(ShipAirlockBlock.OPEN) ? Cell.AIR : Cell.WALL;
            }
            if (Block.isShapeFullBlock(state.getCollisionShape(level, cursor))) {
                return Cell.WALL;
            }
            return Cell.AIR;
        };
    }
}
