package com.spacehorizons.client.devtest;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.spacehorizons.SpaceHorizons;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Autoteste {@code rochas} (docs/PALETA_ROCHAS.md): em cada corpo, os blocos do topo do chão em volta do jogador são da paleta
 * de rochas e areias do mod (ou gelo e neve, onde o gelo de água faz sentido), não blocos da Terra.
 */
final class RochasDevtest {
    private static final String TAG = "[AUTOTEST] ROCHAS ";
    /** Blocos da Terra que continuam valendo nos corpos: gelo de água e neve (Europa, Ganimedes, calotas de Marte e Ceres). */
    private static final Set<String> VANILLA_OK = Set.of("minecraft:packed_ice", "minecraft:blue_ice", "minecraft:ice", "minecraft:snow_block",
            "minecraft:snow", "minecraft:air");
    private static final int RADIUS = 24;
    private static int passed;
    private static int failed;

    private RochasDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "FALHOU", name, detail);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    /** Conta os blocos do topo numa área de (2R+1)² colunas em volta do jogador e falha se algum for da Terra fora da lista. */
    static void checkSurface(Minecraft mc, String body) {
        if (mc.level == null || mc.player == null) {
            check(body + "_chao", false, "sem mundo");
            return;
        }
        BlockPos at = mc.player.blockPosition();
        Map<String, Integer> counts = new TreeMap<>();
        int earth = 0;
        int total = 0;
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int x = at.getX() + dx;
                int z = at.getZ() + dz;
                int top = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                Identifier id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(new BlockPos(x, top, z)).getBlock());
                String key = id.toString();
                counts.merge(key, 1, Integer::sum);
                total++;
                if (!id.getNamespace().equals(SpaceHorizons.MODID) && !VANILLA_OK.contains(key)) {
                    earth++;
                }
            }
        }
        check(body + "_chao_sem_blocos_da_terra", total > 0 && earth == 0, total + " colunas, " + earth + " com bloco da Terra; topo: " + counts);
    }
}
