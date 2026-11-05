package com.spacehorizons.planet.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spacehorizons.planet.SurfaceType;

import org.junit.jupiter.api.Test;

/** A pirâmide de dados do terreno, sem Minecraft: a grade, a escolha do tile e a interpolação. */
class TerrainTilesTest {
    /** Tile em que a altura é X/10 e a água é tudo a leste do meio. */
    private static TerrainTiles.Tile filled(int level, int ix, int iz) {
        TerrainTiles.Tile tile = TerrainTiles.create(level, ix, iz);
        for (int row = 0; row < TerrainTiles.NODES; row++) {
            for (int column = 0; column < TerrainTiles.NODES; column++) {
                tile.set(column, row, tile.nodeX(column) / 10, 0x102030, column > TerrainTiles.NODES / 2, SurfaceType.PLAINS);
            }
        }
        return tile;
    }

    @Test
    void eachLevelHalvesTheCellAndATileHas32Cells() {
        assertEquals(320, TerrainTiles.cell(0));
        assertEquals(160, TerrainTiles.cell(1));
        assertEquals(10, TerrainTiles.cell(TerrainTiles.MAX_LEVEL));
        assertEquals(160 * 32, TerrainTiles.size(1));
    }

    @Test
    void theFirstAndLastNodesTouchTheNeighbours() {
        TerrainTiles.Tile a = TerrainTiles.create(2, 3, -2);
        TerrainTiles.Tile b = TerrainTiles.create(2, 4, -1);
        assertEquals(b.nodeX(0), a.nodeX(TerrainTiles.NODES - 1));
        assertEquals(b.nodeZ(0), a.nodeZ(TerrainTiles.NODES - 1));
    }

    @Test
    void withoutATileThereIsNothing() {
        assertNull(new TerrainTiles().finestAt(0.0, 0.0));
    }

    @Test
    void theFinestTileThatCoversThePointWins() {
        TerrainTiles tiles = new TerrainTiles();
        TerrainTiles.Tile coarse = filled(1, 0, 0);
        TerrainTiles.Tile fine = filled(3, 0, 0);
        tiles.put(coarse);
        tiles.put(fine);
        assertSame(fine, tiles.finestAt(100.0, 100.0));
        assertSame(coarse, tiles.finestAt(TerrainTiles.size(3) + 100.0, 100.0));
        assertEquals(2, tiles.count());
    }

    @Test
    void negativeCoordinatesFindTheTileBehindTheOrigin() {
        TerrainTiles tiles = new TerrainTiles();
        TerrainTiles.Tile tile = filled(2, -1, -1);
        tiles.put(tile);
        assertSame(tile, tiles.finestAt(-1.0, -1.0));
        assertNull(tiles.finestAt(1.0, -1.0));
    }

    @Test
    void theHeightIsBilinearBetweenNodes() {
        TerrainTiles.Tile tile = filled(1, 2, 0);
        double x = tile.nodeX(4) + TerrainTiles.cell(1) / 2.0;
        assertEquals(x / 10.0, tile.heightAt(x, tile.nodeZ(7) + 3.0), 1.0);
    }

    @Test
    void theCoastDoesNotMixLandAndWaterColors() {
        TerrainTiles.Tile tile = TerrainTiles.create(1, 0, 0);
        for (int row = 0; row < TerrainTiles.NODES; row++) {
            for (int column = 0; column < TerrainTiles.NODES; column++) {
                boolean water = column > 10;
                tile.set(column, row, 60, water ? 0x0000FF : 0x00FF00, water, water ? SurfaceType.OCEAN : SurfaceType.PLAINS);
            }
        }
        double cell = TerrainTiles.cell(1);
        // entre o último nó de terra (10) e o primeiro de água (11): de um lado da metade é terra pura, do outro água pura
        assertEquals(0x00FF00, tile.colorAt(tile.nodeX(10) + 0.25 * cell, tile.nodeZ(5)));
        assertEquals(0x0000FF, tile.colorAt(tile.nodeX(10) + 0.75 * cell, tile.nodeZ(5)));
    }

    @Test
    void waterIsTheInterpolatedMajority() {
        TerrainTiles.Tile tile = filled(1, 0, 0);
        assertFalse(tile.waterAt(tile.nodeX(1), tile.nodeZ(1)));
        assertTrue(tile.waterAt(tile.nodeX(30), tile.nodeZ(1)));
        assertNotNull(tile.typeAt(tile.nodeX(30), tile.nodeZ(32)));
        assertEquals(0x102030, tile.colorAt(tile.nodeX(5) + 3.0, tile.nodeZ(5) + 7.0));
    }
}
