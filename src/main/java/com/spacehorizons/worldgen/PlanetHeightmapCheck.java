package com.spacehorizons.worldgen;

/**
 * Decide se um heightmap salvo ficou velho, sem depender de classes do Minecraft (coberto por JUnit).
 *
 * <p>Regra: a referência é o WORLD_SURFACE (qualquer bloco não-ar), que não depende de tags e por isso nunca fica velho
 * quando o mod muda uma tag. Em cada coluna, nenhum bloco entre o topo salvo (exclusive) e a superfície (inclusive) pode
 * valer para o heightmap conferido; se algum vale, o topo salvo está baixo demais. Folha, planta e água (no OCEAN_FLOOR)
 * não valem, então a diferença legítima não dispara nada. Coluna em que o topo salvo já é a superfície não lê bloco.
 *
 * <p>Comparar com o MOTION_BLOCKING não bastaria: antes da tag blocks_motion_in_heightmap ele estava errado junto.
 */
public final class PlanetHeightmapCheck {
    private PlanetHeightmapCheck() {}

    /** Y do bloco mais alto que o heightmap registra na coluna local. */
    @FunctionalInterface
    public interface Tops {
        int at(int localX, int localZ);
    }

    /** O bloco nesta posição local conta para o heightmap conferido? */
    @FunctionalInterface
    public interface Counts {
        boolean at(int localX, int y, int localZ);
    }

    public static boolean stale(Tops surface, Tops stored, Counts counts) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int floor = stored.at(x, z);
                // de cima para baixo: na coluna velha o topo é rocha e a resposta sai na primeira leitura
                for (int y = surface.at(x, z); y > floor; y--) {
                    if (counts.at(x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
