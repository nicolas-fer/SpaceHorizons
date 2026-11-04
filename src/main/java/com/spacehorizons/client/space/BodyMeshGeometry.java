package com.spacehorizons.client.space;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.IntStream;

import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;

/**
 * Esfera completa de um planeta, para vê-lo de outro corpo (Java puro, sem Minecraft). Grade lat/lon própria do
 * planeta: {@code segments} longitudes e segments/2 + 1 anéis de latitude, do polo norte (+Y do espaço) ao sul.
 *
 * As posições são FIXAS no corpo e relativas ao centro dele, nos eixos do espaço: (R + h)·n, com
 * n = (cos lat·cos lon, sin lat, cos lat·sin lon), o mesmo mapeamento de {@code SpaceFrame.toSpace}. Assim cada
 * nível de resolução é construído uma vez e reaproveitado para qualquer posição da câmera: o renderer só aplica
 * uma matriz (rotação para os eixos locais da câmera, escala do scaled space e translação até o centro).
 *
 * Altura e cor de cada vértice vêm de {@link PlanetMeshGeometry#shadeVertex}, a mesma função da malha orbital do
 * planeta atual (mesmo terreno, mesma paleta, mesmo afundamento), o que garante a coincidência (ver BodySky).
 *
 * <h2>No cubo-esfera (F5 do plano do cubo)</h2>
 * A esfera vira SEIS grades de N x N células ({@code N = segments / 4}, a mesma resolução do equador), uma por face, na própria
 * projeção equiangular do cubo: uniforme, sem polo colapsado e sem células finas demais. Cada vértice (face, a, b) é o ponto do plano
 * (centro da face + α·R, + β·R), com α e β de -π/4 a π/4; a direção sai de {@link CubeGeometry#toDirectionOnFace} e o terreno é
 * amostrado nesse mesmo ponto do plano, igual ao que o mundo tem ali. Os vértices da aresta aparecem nas duas faces com a mesma
 * posição e a mesma cor (o terreno é função da direção), então não há fresta.
 */
public final class BodyMeshGeometry {
    /** Células menores que isto (blocos) não precisam de supersampling (mesmo critério da malha orbital). */
    private static final double SUPERSAMPLE_MIN_CELL = PlanetMeshGeometry.SUPERSAMPLE_MIN_CELL_BLOCKS;
    private static final double SUPERSAMPLE_RADIUS = 0.35;
    private static final double[] SUPERSAMPLE_COS = {Math.cos(Math.PI / 2), Math.cos(Math.PI * 7 / 6), Math.cos(Math.PI * 11 / 6)};
    private static final double[] SUPERSAMPLE_SIN = {Math.sin(Math.PI / 2), Math.sin(Math.PI * 7 / 6), Math.sin(Math.PI * 11 / 6)};

    private BodyMeshGeometry() {
    }

    private static void checkSegments(int segments) {
        if (segments < 4 || segments % 2 != 0) {
            throw new IllegalArgumentException("segments deve ser par e >= 4: " + segments);
        }
    }

    public static int rings(int segments) {
        return segments / 2 + 1;
    }

    /** O planeta é um cubo-esfera (então a esfera vista de fora são seis grades)? */
    public static boolean isCube(PlanetDefinition planet) {
        return PlanetGeometries.isCube(planet);
    }

    private static void checkCubeSegments(int segments) {
        if (segments < 8 || segments % 4 != 0) {
            throw new IllegalArgumentException("segments do cubo deve ser múltiplo de 4 e >= 8: " + segments);
        }
    }

    /** Células por lado de cada face do cubo para a resolução {@code segments} (a do equador: 4 faces = segments). */
    public static int cubeCells(int segments) {
        checkCubeSegments(segments);
        return segments / 4;
    }

    public static int vertexCount(int segments, boolean cube) {
        if (!cube) {
            return vertexCount(segments);
        }
        int n = cubeCells(segments) + 1;
        return 6 * n * n;
    }

    public static int indexCount(int segments, boolean cube) {
        if (!cube) {
            return indexCount(segments);
        }
        int cells = cubeCells(segments);
        return 6 * cells * cells * 6;
    }

    public static int vertexCount(int segments) {
        checkSegments(segments);
        return rings(segments) * segments;
    }

    public static int indexCount(int segments) {
        checkSegments(segments);
        return (rings(segments) - 1) * segments * 6;
    }

    /** Latitude (rad) do anel: +π/2 no anel 0 até -π/2 no último. */
    public static double ringLatitude(int segments, int ring) {
        return Math.PI * (0.5 - ring / (double) (segments / 2));
    }

    /** Longitude (rad) da coluna j, em [-π, π). */
    public static double columnLongitude(int segments, int column) {
        return 2.0 * Math.PI * column / segments - Math.PI;
    }

    /**
     * Preenche posições (3 floats por vértice, relativas ao centro do corpo, eixos do espaço) e cores
     * (0xAARRGGBB, alfa = máscara de água). Se pool não for nulo, os anéis são calculados em paralelo nele.
     */
    public static void fill(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, int segments,
            float[] outPos, int[] outColor, ForkJoinPool pool) {
        CubeGeometry cube = PlanetGeometries.cubeOf(terrain.planet());
        if (cube != null) {
            fillCube(terrain, palette, cube, segments, outPos, outColor, pool);
            return;
        }
        int vertices = vertexCount(segments);
        if (outPos.length < vertices * 3 || outColor.length < vertices) {
            throw new IllegalArgumentException("buffers pequenos para " + vertices + " vértices");
        }
        int rings = rings(segments);
        if (pool == null) {
            for (int i = 0; i < rings; i++) {
                fillRing(terrain, palette, segments, i, outPos, outColor);
            }
            return;
        }
        Runnable all = () -> IntStream.range(0, rings).parallel().forEach(i -> fillRing(terrain, palette, segments, i, outPos, outColor));
        try {
            pool.submit(all).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("esfera do corpo interrompida", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("falha ao gerar a esfera do corpo", e.getCause());
        }
    }

    private static void fillRing(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, int segments, int ring,
            float[] outPos, int[] outColor) {
        PlanetDefinition planet = terrain.planet();
        double radius = planet.radius();
        int sea = planet.seaLevel();
        double lat = ringLatitude(segments, ring);
        double cosLat = Math.cos(lat);
        double sinLat = Math.sin(lat);
        double z = lat * radius;
        double cell = 2.0 * Math.PI * radius / segments;
        boolean supersample = cell >= SUPERSAMPLE_MIN_CELL;
        // perto dos polos o arco de longitude encolhe; o piso evita explodir (além da calota o terreno é constante)
        double lonScale = 1.0 / Math.max(cosLat, 0.05);
        double[] extra = new double[SUPERSAMPLE_COS.length * 2];
        double[] height = new double[1];

        for (int j = 0; j < segments; j++) {
            double lon = columnLongitude(segments, j);
            double x = lon * radius;
            int extras = 0;
            if (supersample) {
                extras = SUPERSAMPLE_COS.length;
                for (int s = 0; s < extras; s++) {
                    double east = SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_SIN[s];
                    double north = SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_COS[s];
                    extra[s * 2] = x + east * lonScale;
                    extra[s * 2 + 1] = z + north;
                }
            }
            int argb = PlanetMeshGeometry.shadeVertex(terrain, palette, x, z, extra, extras, height);
            double shell = radius + (height[0] - PlanetMeshGeometry.SINK - sea);
            int v = ring * segments + j;
            outPos[v * 3] = (float) (shell * cosLat * Math.cos(lon));
            outPos[v * 3 + 1] = (float) (shell * sinLat);
            outPos[v * 3 + 2] = (float) (shell * cosLat * Math.sin(lon));
            outColor[v] = argb;
        }
    }

    // ---- cubo-esfera: seis grades de face ----

    private static void fillCube(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, CubeGeometry cube, int segments,
            float[] outPos, int[] outColor, ForkJoinPool pool) {
        int vertices = vertexCount(segments, true);
        if (outPos.length < vertices * 3 || outColor.length < vertices) {
            throw new IllegalArgumentException("buffers pequenos para " + vertices + " vértices");
        }
        int cells = cubeCells(segments);
        int rowsTotal = 6 * (cells + 1);
        if (pool == null) {
            for (int row = 0; row < rowsTotal; row++) {
                fillCubeRow(terrain, palette, cube, cells, row, outPos, outColor);
            }
            return;
        }
        Runnable all = () -> IntStream.range(0, rowsTotal).parallel()
                .forEach(row -> fillCubeRow(terrain, palette, cube, cells, row, outPos, outColor));
        try {
            pool.submit(all).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("esfera do corpo interrompida", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("falha ao gerar a esfera do corpo", e.getCause());
        }
    }

    /** Uma linha (face, b) da grade: os cells + 1 vértices a = 0..cells. O índice do vértice é (face·(N+1) + b)·(N+1) + a. */
    private static void fillCubeRow(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, CubeGeometry cube, int cells,
            int row, float[] outPos, int[] outColor) {
        PlanetDefinition planet = terrain.planet();
        double radius = planet.radius();
        int sea = planet.seaLevel();
        int nodes = cells + 1;
        int face = row / nodes;
        int b = row % nodes;
        // lado de uma célula no plano, em blocos: a face tem S blocos de lado e N células
        double cell = (double) cube.faceSize() / cells;
        boolean supersample = cell >= SUPERSAMPLE_MIN_CELL;
        double[] extra = new double[SUPERSAMPLE_COS.length * 2];
        double[] height = new double[1];
        double[] dir = new double[3];
        double z = cube.centerZ(face) - cube.faceSize() / 2.0 + b * cell;
        for (int a = 0; a < nodes; a++) {
            double x = cube.centerX(face) - cube.faceSize() / 2.0 + a * cell;
            int extras = 0;
            if (supersample) {
                extras = SUPERSAMPLE_COS.length;
                for (int s = 0; s < extras; s++) {
                    extra[s * 2] = x + SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_SIN[s];
                    extra[s * 2 + 1] = z + SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_COS[s];
                }
            }
            int argb = PlanetMeshGeometry.shadeVertex(terrain, palette, x, z, extra, extras, height);
            cube.toDirectionOnFace(face, x, z, dir);
            double shell = radius + (height[0] - PlanetMeshGeometry.SINK - sea);
            int v = row * nodes + a;
            outPos[v * 3] = (float) (shell * dir[0]);
            outPos[v * 3 + 1] = (float) (shell * dir[1]);
            outPos[v * 3 + 2] = (float) (shell * dir[2]);
            outColor[v] = argb;
        }
    }

    /**
     * A cor média (0xRRGGBB) de uma esfera já preenchida por {@link #fill}. Na grade lat/lon cada anel pesa pelo cosseno da latitude (senão os
     * polos, com muitos vértices em pouca área, puxam a média); no cubo as células têm quase a mesma área e todos os vértices pesam igual.
     */
    public static int meanColor(int[] argb, int segments, boolean cube) {
        int vertices = vertexCount(segments, cube);
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        double total = 0.0;
        for (int v = 0; v < vertices; v++) {
            double weight = cube ? 1.0 : Math.cos(ringLatitude(segments, v / segments));
            red += weight * (argb[v] >> 16 & 0xFF);
            green += weight * (argb[v] >> 8 & 0xFF);
            blue += weight * (argb[v] & 0xFF);
            total += weight;
        }
        return (int) Math.round(red / total) << 16 | (int) Math.round(green / total) << 8 | (int) Math.round(blue / total);
    }

    /** Índices das seis grades do cubo (duas triângulos por célula; orientação irrelevante, sem culling). */
    public static void fillCubeIndices(int segments, int[] out) {
        if (out.length < indexCount(segments, true)) {
            throw new IllegalArgumentException("array de índices pequeno");
        }
        int cells = cubeCells(segments);
        int nodes = cells + 1;
        int n = 0;
        for (int face = 0; face < 6; face++) {
            int base = face * nodes * nodes;
            for (int b = 0; b < cells; b++) {
                for (int a = 0; a < cells; a++) {
                    int v00 = base + b * nodes + a;
                    int v10 = v00 + 1;
                    int v01 = v00 + nodes;
                    int v11 = v01 + 1;
                    out[n++] = v00;
                    out[n++] = v01;
                    out[n++] = v10;
                    out[n++] = v10;
                    out[n++] = v01;
                    out[n++] = v11;
                }
            }
        }
    }

    /** Índices (triângulos) da grade; o segmento seguinte do último é o 0. Orientação irrelevante (sem culling). */
    public static void fillIndices(int segments, int[] out) {
        if (out.length < indexCount(segments)) {
            throw new IllegalArgumentException("array de índices pequeno");
        }
        int n = 0;
        for (int i = 0; i < rings(segments) - 1; i++) {
            int top = i * segments;
            int bottom = (i + 1) * segments;
            for (int j = 0; j < segments; j++) {
                int j1 = (j + 1) % segments;
                out[n++] = top + j;
                out[n++] = bottom + j;
                out[n++] = top + j1;
                out[n++] = top + j1;
                out[n++] = bottom + j;
                out[n++] = bottom + j1;
            }
        }
    }
}
