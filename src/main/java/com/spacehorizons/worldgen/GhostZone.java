package com.spacehorizons.worldgen;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;

import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * Decisão D12 do plano do cubo-esfera: a zona fantasma (o terreno da face vizinha visto no quadro desta face, além da aresta) é
 * só para olhar. Nela nada se quebra, coloca ou nasce: o que o jogador construísse ali a face vizinha jamais veria. Vale nos
 * dois lados (cliente e servidor), para o cliente nem mostrar o bloco sumindo.
 */
public final class GhostZone {
    private GhostZone() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, event -> {
            if (blocks(event.getLevel(), event.getPos().getX(), event.getPos().getZ())) {
                event.setCanceled(true);
                event.setNotifyClient(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, event -> {
            if (blocks(event.getLevel(), event.getPos().getX(), event.getPos().getZ())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(FinalizeSpawnEvent.class, event -> {
            com.spacehorizons.SpaceHorizons.LOGGER.info("[CUBO] FinalizeSpawnEvent em ({}, {}), nível {}", event.getX(), event.getZ(), event.getLevel().getLevel().dimension().identifier());
            if (blocks(event.getLevel().getLevel(), event.getX(), event.getZ())) {
                com.spacehorizons.SpaceHorizons.LOGGER.info("[CUBO] nascimento recusado na zona fantasma em ({}, {})", event.getX(), event.getZ());
                event.setSpawnCancelled(true);
            }
        });
    }

    /** O bloco (ou o ponto) está na zona fantasma de um cubo-esfera? Falso em qualquer outro mundo. */
    public static boolean blocks(Object levelAccessor, double x, double z) {
        if (!(levelAccessor instanceof Level level)) {
            return false;
        }
        var planet = Planets.forLevel(level);
        if (planet.isEmpty()) {
            return false;
        }
        CubeGeometry cube = PlanetGeometries.cubeOf(planet.get());
        return cube != null && cube.isGhost(x + 0.5, z + 0.5);
    }
}
