package com.spacehorizons.client.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ForkJoinPool;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.terrain.ParametricTerrain;

/** F5 do cubo: a esfera de um corpo vista de outro são seis grades de face. */
class CubeBodyMeshGeometryTest {
    private static final PlanetDefinition MOON = Planets.MOON;

    @BeforeEach
    void cubeWorld() {
        WorldShape.set(WorldShape.CUBE);
    }

    @AfterEach
    void back() {
        WorldShape.reset();
    }

    private static PlanetMeshGeometry.Palette palette() {
        int[] land = new int[SurfaceType.values().length];
        for (int i = 0; i < land.length; i++) {
            land[i] = 0x808080 + i;
        }
        return new PlanetMeshGeometry.Palette(land, 0x3F76E4, 0x1A3A8C);
    }

    @Test
    void countsAreSixGridsAndTheEquatorKeepsTheResolution() {
        assertTrue(BodyMeshGeometry.isCube(MOON));
        for (int segments : new int[] {64, 128, 256}) {
            int cells = BodyMeshGeometry.cubeCells(segments);
            assertEquals(segments / 4, cells);
            assertEquals(6 * (cells + 1) * (cells + 1), BodyMeshGeometry.vertexCount(segments, true));
            assertEquals(6 * cells * cells * 6, BodyMeshGeometry.indexCount(segments, true));
            // o cilindro segue igual
            assertEquals(BodyMeshGeometry.vertexCount(segments), BodyMeshGeometry.vertexCount(segments, false));
        }
        assertThrows(IllegalArgumentException.class, () -> BodyMeshGeometry.cubeCells(6));
    }

    @Test
    void indicesStayInRange() {
        int segments = 64;
        int[] indices = new int[BodyMeshGeometry.indexCount(segments, true)];
        BodyMeshGeometry.fillCubeIndices(segments, indices);
        int vertices = BodyMeshGeometry.vertexCount(segments, true);
        boolean[] used = new boolean[vertices];
        for (int index : indices) {
            assertTrue(index >= 0 && index < vertices);
            used[index] = true;
        }
        for (boolean u : used) {
            assertTrue(u, "todo vértice entra em algum triângulo");
        }
    }

    @Test
    void verticesAreOnTheSphereAndEdgesCoincide() {
        PlanetTerrain flat = flat(MOON, MOON.seaLevel() + 40, SurfaceType.PLAINS);
        int segments = 64;
        int vertices = BodyMeshGeometry.vertexCount(segments, true);
        float[] pos = new float[vertices * 3];
        int[] colors = new int[vertices];
        BodyMeshGeometry.fill(flat, palette(), segments, pos, colors, ForkJoinPool.commonPool());
        double expected = MOON.radius() + 40 - PlanetMeshGeometry.SINK;
        for (int v = 0; v < vertices; v++) {
            double length = Math.sqrt((double) pos[v * 3] * pos[v * 3] + (double) pos[v * 3 + 1] * pos[v * 3 + 1] + (double) pos[v * 3 + 2] * pos[v * 3 + 2]);
            assertEquals(expected, length, 0.01);
        }
        // cada vértice da aresta de uma face tem outro igual (na face vizinha): contam-se os pares exatos
        int duplicated = 0;
        java.util.Map<String, Integer> seen = new java.util.HashMap<>();
        for (int v = 0; v < vertices; v++) {
            String key = String.format("%.2f,%.2f,%.2f", pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]);
            if (seen.putIfAbsent(key, v) != null) {
                duplicated++;
            }
        }
        int cells = BodyMeshGeometry.cubeCells(segments);
        // 12 arestas x (cells + 1) vértices, menos os cantos contados mais de uma vez: pelo menos 12·(cells − 1) pares
        assertTrue(duplicated >= 12 * (cells - 1), "vértices de aresta repetidos: " + duplicated);
    }

    @Test
    void terrainIsSampledAtTheDirectionOfEachVertex() {
        // o relevo do corpo é função da direção: o vértice da grade tem a altura de terrain(dir) exatamente
        ParametricTerrain terrain = (ParametricTerrain) com.spacehorizons.planet.PlanetTerrains.analytic(MOON, WorldShape.CUBE);
        int segments = 128;
        int vertices = BodyMeshGeometry.vertexCount(segments, true);
        float[] pos = new float[vertices * 3];
        int[] colors = new int[vertices];
        BodyMeshGeometry.fill(terrain, palette(), segments, pos, colors, ForkJoinPool.commonPool());
        CubeGeometry cube = PlanetGeometries.cubeOf(MOON);
        int cells = BodyMeshGeometry.cubeCells(segments);
        int nodes = cells + 1;
        double cell = (double) cube.faceSize() / cells;
        double[] dir = new double[3];
        int checked = 0;
        for (int face = 0; face < 6; face++) {
            for (int b = 3; b < nodes; b += 17) {
                for (int a = 5; a < nodes; a += 13) {
                    double x = cube.centerX(face) - cube.faceSize() / 2.0 + a * cell;
                    double z = cube.centerZ(face) - cube.faceSize() / 2.0 + b * cell;
                    cube.toDirectionOnFace(face, x, z, dir);
                    int v = (face * nodes + b) * nodes + a;
                    double length = Math.sqrt((double) pos[v * 3] * pos[v * 3] + (double) pos[v * 3 + 1] * pos[v * 3 + 1] + (double) pos[v * 3 + 2] * pos[v * 3 + 2]);
                    // a direção do vértice é a da face
                    assertEquals(dir[0], pos[v * 3] / length, 1e-5);
                    assertEquals(dir[1], pos[v * 3 + 1] / length, 1e-5);
                    assertEquals(dir[2], pos[v * 3 + 2] / length, 1e-5);
                    // e o relevo é o do terreno naquele ponto do plano
                    double expectedHeight = Math.max(terrain.surfaceHeight((int) Math.round(x), (int) Math.round(z)), 0);
                    assertTrue(Math.abs(length - (MOON.radius() + expectedHeight - PlanetMeshGeometry.SINK - MOON.seaLevel())) < 0.02 + Math.abs(expectedHeight) * 1e-6 + 0.5,
                            "face " + face + " (" + a + "," + b + ")");
                    checked++;
                }
            }
        }
        assertTrue(checked > 30);
    }

    private static PlanetTerrain flat(PlanetDefinition planet, int height, SurfaceType type) {
        return new PlanetTerrain() {
            @Override
            public PlanetDefinition planet() {
                return planet;
            }

            @Override
            public int surfaceHeight(int blockX, int blockZ) {
                return height;
            }

            @Override
            public SurfaceType surfaceType(int blockX, int blockZ) {
                return type;
            }
        };
    }
}
