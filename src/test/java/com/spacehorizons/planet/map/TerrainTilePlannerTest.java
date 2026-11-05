package com.spacehorizons.planet.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;

import com.spacehorizons.planet.SurfaceType;

import org.junit.jupiter.api.Test;

/** Quais tiles se pedem e em que ordem, e a ida e volta de um tile pelo pacote e pelo disco. */
class TerrainTilePlannerTest {
    private static final TerrainTilePlanner.Canonical IDENTITY = (x, z, out) -> {
        out[0] = x;
        out[1] = z;
        return true;
    };

    @Test
    void everyLevelAsksForASquareAroundTheObserverWithoutRepeating() {
        List<Long> wanted = TerrainTilePlanner.wanted(1000.0, -3000.0, IDENTITY);
        int side = 2 * TerrainTilePlanner.RADIUS;
        int levels = TerrainTilePlanner.LAST_LEVEL - TerrainTilePlanner.FIRST_LEVEL + 1;
        assertEquals(levels * side * side, wanted.size());
        assertEquals(wanted.size(), new HashSet<>(wanted).size());
    }

    @Test
    void theCoarsestLevelComesFirstAndTheNearestTileLeads() {
        List<Long> wanted = TerrainTilePlanner.wanted(1000.0, -3000.0, IDENTITY);
        assertEquals(TerrainTilePlanner.FIRST_LEVEL, TerrainTiles.levelOf(wanted.get(0)));
        assertEquals(TerrainTilePlanner.LAST_LEVEL, TerrainTiles.levelOf(wanted.get(wanted.size() - 1)));
        for (int i = 1; i < wanted.size(); i++) {
            assertTrue(TerrainTiles.levelOf(wanted.get(i - 1)) <= TerrainTiles.levelOf(wanted.get(i)));
        }
        assertEquals(TerrainTiles.keyAt(TerrainTilePlanner.FIRST_LEVEL, 1000.0, -3000.0), wanted.get(0));
    }

    @Test
    void movingAsksAheadAndNeverLeavesTheObserverOut() {
        double speed = 2000.0;
        List<Long> wanted = TerrainTilePlanner.wanted(0.0, 0.0, speed, 0.0, TerrainTilePlanner.LAST_LEVEL, IDENTITY);
        // o primeiro do nível mais grosso fica à frente, e o tile embaixo do observador continua na lista em todos os níveis
        assertTrue(TerrainTiles.ixOf(wanted.get(0)) > 0, "ix " + TerrainTiles.ixOf(wanted.get(0)));
        for (int level = TerrainTilePlanner.FIRST_LEVEL; level <= TerrainTilePlanner.LAST_LEVEL; level++) {
            assertTrue(wanted.contains(TerrainTiles.keyAt(level, 0.0, 0.0)), "nível " + level);
        }
    }

    @Test
    void aTeleportDoesNotThrowTheSquareAway() {
        List<Long> wanted = TerrainTilePlanner.wanted(0.0, 0.0, 1.0e7, 0.0, TerrainTilePlanner.LAST_LEVEL, IDENTITY);
        for (int level = TerrainTilePlanner.FIRST_LEVEL; level <= TerrainTilePlanner.LAST_LEVEL; level++) {
            assertTrue(wanted.contains(TerrainTiles.keyAt(level, 0.0, 0.0)), "nível " + level);
        }
    }

    @Test
    void fromHighUpTheFineLevelsAreLeftOut() {
        double pixel = 2.0 * Math.tan(Math.toRadians(35.0)) / 1080.0;
        assertEquals(TerrainTilePlanner.LAST_LEVEL, TerrainTilePlanner.finestLevel(1_000.0, pixel));
        assertEquals(TerrainTilePlanner.LAST_LEVEL, TerrainTilePlanner.finestLevel(5_000.0, pixel));
        assertEquals(TerrainTilePlanner.FIRST_LEVEL, TerrainTilePlanner.finestLevel(500_000.0, pixel));
        int orbit = TerrainTilePlanner.finestLevel(30_000.0, pixel);
        assertTrue(orbit < TerrainTilePlanner.LAST_LEVEL && orbit > TerrainTilePlanner.FIRST_LEVEL, "nível " + orbit);
        List<Long> wanted = TerrainTilePlanner.wanted(0.0, 0.0, 0.0, 0.0, orbit, IDENTITY);
        for (long key : wanted) {
            assertTrue(TerrainTiles.levelOf(key) <= orbit);
        }
    }

    @Test
    void pointsWithoutTerrainAreLeftOut() {
        List<Long> wanted = TerrainTilePlanner.wanted(0.0, 0.0, (x, z, out) -> {
            out[0] = x;
            out[1] = z;
            return z < 0.0;
        });
        int side = 2 * TerrainTilePlanner.RADIUS;
        int levels = TerrainTilePlanner.LAST_LEVEL - TerrainTilePlanner.FIRST_LEVEL + 1;
        assertEquals(levels * side * side / 2, wanted.size());
    }

    @Test
    void theKeyGivesBackLevelAndGridPosition() {
        for (int[] tile : new int[][] {{1, 0, 0}, {4, -7, 1200}, {5, 90000, -90000}}) {
            long key = TerrainTiles.keyOf(tile[0], tile[1], tile[2]);
            assertEquals(tile[0], TerrainTiles.levelOf(key));
            assertEquals(tile[1], TerrainTiles.ixOf(key));
            assertEquals(tile[2], TerrainTiles.izOf(key));
        }
    }

    @Test
    void aTileSurvivesSerialization() throws IOException {
        TerrainTiles.Tile tile = TerrainTiles.create(3, -4, 9);
        for (int row = 0; row < TerrainTiles.NODES; row++) {
            for (int column = 0; column < TerrainTiles.NODES; column++) {
                boolean water = (row + column) % 3 == 0;
                tile.set(column, row, 60 + row - column, row * 7 << 16 | column * 7, water, water ? SurfaceType.OCEAN : SurfaceType.values()[column % SurfaceType.values().length]);
            }
        }
        byte[] data = tile.serialize();
        TerrainTiles.Tile back = TerrainTiles.Tile.deserialize(tile.key(), data);
        assertEquals(tile.key(), back.key());
        for (int row = 0; row < TerrainTiles.NODES; row++) {
            for (int column = 0; column < TerrainTiles.NODES; column++) {
                double x = tile.nodeX(column);
                double z = tile.nodeZ(row);
                assertEquals(tile.heightAt(x, z), back.heightAt(x, z));
                assertEquals(tile.colorAt(x, z), back.colorAt(x, z));
                assertEquals(tile.waterAt(x, z), back.waterAt(x, z));
                assertEquals(tile.typeAt(x, z), back.typeAt(x, z));
            }
        }
        assertTrue(data.length < com.spacehorizons.network.TerrainTileNetwork.MAX_TILE_BYTES, "tile comprimido com " + data.length + " bytes");
    }
}
