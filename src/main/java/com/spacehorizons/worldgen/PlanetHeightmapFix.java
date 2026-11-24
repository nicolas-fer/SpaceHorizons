package com.spacehorizons.worldgen;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.Planets;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class PlanetHeightmapFix {
    private PlanetHeightmapFix() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || Planets.forLevel(level).isEmpty()) {
            return;
        }
        ChunkAccess chunk = event.getChunk();
        int maxSection = chunk.getHighestFilledSectionIndex();
        if (maxSection < 0) {
            return;
        }
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        int minY = level.getMinY();
        int motion = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        if (motion > minY + 1 || chunk.getBlockState(new BlockPos(minX, minY + 2, minZ)).isAir()) {
            return;
        }
        Heightmap motionNoLeaves = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        Heightmap motionBlocking = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
        Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE);
        Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR);
        int topY = Math.min(level.getMaxY(), minY + (maxSection + 1) * 16 - 1);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int y = topY; y >= minY; y--) {
                    pos.set(minX + lx, y, minZ + lz);
                    var state = chunk.getBlockState(pos);
                    motionNoLeaves.update(lx, y, lz, state);
                    motionBlocking.update(lx, y, lz, state);
                    worldSurface.update(lx, y, lz, state);
                    oceanFloor.update(lx, y, lz, state);
                }
            }
        }
        chunk.markUnsaved();
    }
}
