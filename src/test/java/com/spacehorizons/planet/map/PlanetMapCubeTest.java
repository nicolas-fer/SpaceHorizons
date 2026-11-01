package com.spacehorizons.planet.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.terrain.SphericalTerrain;

/** F5 do cubo: o mapa global da Terra vira seis mapas de face. */
class PlanetMapCubeTest {
    private static final PlanetDefinition EARTH = Planets.EARTH;
    private static final int CELLS = 64;
    private static final String FINGERPRINT = "test.generator#cube";

    private CubeGeometry cube;
    private PlanetTerrain source;

    @BeforeEach
    void cubeWorld() {
        WorldShape.set(WorldShape.CUBE);
        cube = PlanetGeometries.cubeOf(EARTH);
        source = new SphericalTerrain(EARTH, WorldShape.CUBE);
    }

    @AfterEach
    void back() {
        WorldShape.reset();
    }

    private PlanetMap sample(long seed) {
        PlanetMap map = PlanetMap.forCube(EARTH, seed, CELLS, FINGERPRINT);
        for (int face = 0; face < 6; face++) {
            for (int row = 0; row < map.height(); row++) {
                for (int column = 0; column < map.width(); column++) {
                    int x = (int) Math.round(map.nodePlaneX(face, column));
                    int z = (int) Math.round(map.nodePlaneZ(face, row));
                    map.set(face, column, row, source.surfaceHeight(x, z), source.surfaceColor(x, z), source.isWater(x, z), source.surfaceType(x, z));
                }
            }
        }
        return map;
    }

    @Test
    void shapeOfTheCubeMap() {
        PlanetMap map = PlanetMap.forCube(EARTH, 1L, PlanetMap.DEFAULT_CUBE_CELLS, FINGERPRINT);
        assertTrue(map.isCube());
        assertEquals(WorldShape.CUBE, map.shape());
        assertEquals(6, map.faces());
        assertEquals(PlanetMap.DEFAULT_CUBE_CELLS + 1, map.width());
        assertEquals(PlanetMap.DEFAULT_CUBE_CELLS + 1, map.height());
        // a mesma célula do mapa equirretangular (320 blocos) e quase o mesmo número de nós
        assertEquals(320.0, map.cellSize(), 1e-9);
        double nodes = 6.0 * map.width() * map.height();
        double cylinderNodes = (double) PlanetMap.DEFAULT_WIDTH * PlanetMap.rowsFor(EARTH, PlanetMap.DEFAULT_WIDTH);
        assertTrue(nodes <= cylinderNodes, "nós do cubo " + nodes + " contra " + cylinderNodes);
        assertFalse(new PlanetMap(EARTH, 1L, 256, FINGERPRINT).isCube());
    }

    @Test
    void nodesAreReturnedExactlyOnEveryFace() {
        PlanetMap map = sample(5L);
        for (int face = 0; face < 6; face++) {
            for (int row = 0; row < map.height(); row += 9) {
                for (int column = 0; column < map.width(); column += 7) {
                    double x = map.nodePlaneX(face, column);
                    double z = map.nodePlaneZ(face, row);
                    // os nós da borda são da aresta: o ponto pode cair na face vizinha, que guarda o mesmo valor
                    assertEquals(map.heightAtNode(face, column, row), map.heightAt(x, z), 2.0, "face " + face + " nó " + column + "," + row);
                }
            }
        }
    }

    @Test
    void queryIsContinuousAcrossEveryEdge() {
        PlanetMap map = sample(6L);
        double[] dirA = new double[3];
        Random random = new Random(3);
        double worstStep = 0.0;
        for (int i = 0; i < 400; i++) {
            // dois pontos de lados opostos de uma aresta, na MESMA direção da esfera a poucos blocos: a altura tem de ser (quase) a mesma
            int face = random.nextInt(6);
            double u = (random.nextDouble() - 0.5) * cube.faceSize();
            double v = cube.faceSize() / 2.0;
            double x = cube.centerX(face) + u;
            double z = cube.centerZ(face) + v;
            cube.toDirection(x - 0.0, z - 0.4, dirA);
            double[] pointA = new double[3];
            cube.fromDirection(dirA[0], dirA[1], dirA[2], pointA);
            double inside = map.heightAt(pointA[1], pointA[2]);
            // e o mesmo ponto visto da zona fantasma da face (x, z + 2): a consulta leva à face canônica e dá o mesmo
            double ghost = map.heightAt(x, z + 2.0);
            worstStep = Math.max(worstStep, Math.abs(inside - ghost));
        }
        // 2 blocos de arco numa célula de 320: pouco mais que o gradiente local do relevo
        assertTrue(worstStep < 8.0, "salto na aresta " + worstStep);
    }

    @Test
    void roundTripPreservesEverything() throws IOException {
        PlanetMap map = sample(42L);
        byte[] bytes = map.serialize();
        PlanetMap back = PlanetMap.deserialize(EARTH, bytes);
        assertTrue(map.sameContent(back));
        assertTrue(back.isCube());
        assertEquals(6, back.faces());
        assertEquals(42L, back.seed());
        assertEquals(FINGERPRINT, back.fingerprint());
        Random random = new Random(9);
        for (int i = 0; i < 200; i++) {
            double x = (random.nextDouble() - 0.2) * cube.planeWidth();
            double z = (random.nextDouble() - 0.5) * cube.planeHeight();
            assertEquals(map.heightAt(x, z), back.heightAt(x, z), 0.0);
            assertEquals(map.colorAt(x, z), back.colorAt(x, z));
            assertEquals(map.waterAt(x, z), back.waterAt(x, z));
            assertEquals(map.typeAt(x, z), back.typeAt(x, z));
        }
    }

    @Test
    void headerTellsTheShapeAndSizeAndTheCylinderFormatIsUntouched() {
        PlanetMap map = sample(7L);
        PlanetMap.Header header = PlanetMap.readHeader(map.serialize());
        assertNotNull(header);
        assertTrue(header.cube());
        assertTrue(header.matchesCube(7L, CELLS, FINGERPRINT));
        assertFalse(header.matchesCube(8L, CELLS, FINGERPRINT));
        assertFalse(header.matchesCube(7L, CELLS * 2, FINGERPRINT));
        assertFalse(header.matchesCube(7L, CELLS, "outro"));
        assertFalse(header.matches(EARTH, 7L, CELLS + 1, FINGERPRINT), "um mapa de cubo nunca vale para o cilindro");
        // o cilindro continua no formato 1
        PlanetMap flat = new PlanetMap(EARTH, 1L, 256, "x");
        PlanetMap.Header flatHeader = PlanetMap.readHeader(flat.serialize());
        assertNotNull(flatHeader);
        assertFalse(flatHeader.cube());
        assertFalse(flatHeader.matchesCube(1L, 255, "x"));
        assertNull(PlanetMap.readHeader(new byte[64]));
    }

    @Test
    void terrainAnswersThroughTheCubeMapWithoutWrappingX() {
        PlanetMap map = sample(11L);
        PlanetMapTerrain terrain = new PlanetMapTerrain(EARTH, source);
        // sem mapa: o terreno de reserva
        assertFalse(terrain.hasMap());
        terrain.setMap(map);
        assertTrue(terrain.hasMap());
        double x = cube.centerX(2) + 1_234.0;
        double z = cube.centerZ(2) - 5_678.0;
        assertEquals((int) Math.round(map.heightAt(x, z)), terrain.surfaceHeight((int) x, (int) z));
        assertEquals(map.typeAt(x, z), terrain.surfaceType((int) x, (int) z));
        SurfaceType type = terrain.surfaceType((int) cube.centerX(4), (int) cube.centerZ(4));
        assertNotNull(type);
    }
}
