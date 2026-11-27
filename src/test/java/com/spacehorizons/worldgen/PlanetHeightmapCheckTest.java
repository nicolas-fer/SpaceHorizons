package com.spacehorizons.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** O gatilho do conserto de heightmap: qualquer uma das 256 colunas velhas dispara; chunk certo e árvore não. */
class PlanetHeightmapCheckTest {
    private static final int GROUND = 70;

    /** Chunk de chão plano: rocha até {@link #GROUND}, ar acima, heightmap salvo certo. */
    private static final class Fake {
        final int[] surface = new int[256];
        final int[] stored = new int[256];
        /** Por coluna, o bloco mais alto que conta para o heightmap conferido; tudo abaixo dele também conta. */
        final int[] solid = new int[256];
        int reads;

        Fake() {
            Arrays.fill(surface, GROUND);
            Arrays.fill(stored, GROUND);
            Arrays.fill(solid, GROUND);
        }

        boolean stale() {
            return PlanetHeightmapCheck.stale(
                    (x, z) -> surface[x + z * 16],
                    (x, z) -> stored[x + z * 16],
                    (x, y, z) -> {
                        reads++;
                        return y <= solid[x + z * 16];
                    });
        }
    }

    @Test
    void correctChunkIsLeftAloneWithoutReadingBlocks() {
        Fake chunk = new Fake();
        assertFalse(chunk.stale());
        assertEquals(0, chunk.reads);
    }

    @Test
    void onlyTheFirstColumnWrong() {
        Fake chunk = new Fake();
        chunk.stored[0] = -64;
        assertTrue(chunk.stale());
    }

    @Test
    void onlyOneMiddleColumnWrong() {
        Fake chunk = new Fake();
        chunk.stored[7 + 9 * 16] = -64;
        assertTrue(chunk.stale());
    }

    @Test
    void onlyTheLastColumnWrongByOneBlock() {
        Fake chunk = new Fake();
        chunk.stored[255] = GROUND - 1;
        assertTrue(chunk.stale());
    }

    @Test
    void leavesAboveTheStoredTopAreALegitimateDifference() {
        Fake chunk = new Fake();
        // copa de árvore: superfície 6 blocos acima, e nada do que está acima do topo salvo conta
        chunk.surface[5 + 5 * 16] = GROUND + 6;
        assertFalse(chunk.stale());
        assertEquals(6, chunk.reads);
    }

    @Test
    void staleColumnUnderLeavesIsStillFound() {
        Fake chunk = new Fake();
        int i = 5 + 5 * 16;
        chunk.surface[i] = GROUND + 6;
        chunk.stored[i] = -64;
        assertTrue(chunk.stale());
    }
}
