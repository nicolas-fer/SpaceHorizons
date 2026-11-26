package com.spacehorizons.worldgen;

import java.util.EnumSet;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.Planets;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Refaz os heightmaps de chunks de planeta salvos antes de os blocos do mod entrarem nas tags de heightmap. */
@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class PlanetHeightmapFix {
    private PlanetHeightmapFix() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || Planets.forLevel(level).isEmpty()) {
            return;
        }
        ChunkAccess chunk = event.getChunk();
        if (chunk.getHighestFilledSectionIndex() < 0) {
            return;
        }
        // o OCEAN_FLOOR entra por causa das colunas com água, onde o NO_LEAVES (que conta fluido) não acusa nada.
        // O MOTION_BLOCKING só fica velho junto com o NO_LEAVES.
        if (!isStale(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES) && !isStale(chunk, Heightmap.Types.OCEAN_FLOOR)) {
            return;
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Heightmap.Types.MOTION_BLOCKING,
                Heightmap.Types.WORLD_SURFACE,
                Heightmap.Types.OCEAN_FLOOR));
        chunk.markUnsaved();
        SpaceHorizons.LOGGER.debug("Heightmaps refeitos no chunk {} de {}", chunk.getPos(), level.dimension());
    }

    private static boolean isStale(ChunkAccess chunk, Heightmap.Types type) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        return PlanetHeightmapCheck.stale(
                (x, z) -> chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z),
                (x, z) -> chunk.getHeight(type, x, z),
                (x, y, z) -> type.isOpaque().test(chunk.getBlockState(pos.set(minX + x, y, minZ + z))));
    }
}
