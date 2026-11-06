package com.spacehorizons.client.planetmesh;

import java.nio.ByteBuffer;

import com.spacehorizons.planet.PlanetTerrain;

/**
 * Os dados de um bloco da faixa de LOD: altura, cor e normal de cada nó da grade, tirados de {@link PlanetMeshGeometry#shadeVertex}, a mesma fonte da malha orbital e da esfera do corpo. Java puro e imutável depois de
 * calculado; a posição final só sai ao empacotar, relativa à âncora da câmera.
 */
final class LodPatch {
    /** Nós por lado. */
    static final int GRID = LodPlan.CELLS + 1;
    /** Nós da grade mais os da saia, que desce das quatro bordas e fecha as frestas entre blocos de níveis diferentes. */
    static final int VERTICES = GRID * GRID + 4 * GRID;
    /** Índices: dois triângulos por célula, e por segmento de saia. */
    static final int INDICES = 6 * (LodPlan.CELLS * LodPlan.CELLS + 4 * LodPlan.CELLS);
    /** DefaultVertexFormat.POSITION_COLOR_NORMAL: 3 floats, RGBA8 e normal em 3 bytes mais 1 de enchimento. */
    static final int VERTEX_BYTES = 20;
    /** Quanto a saia desce, em células, e o mínimo em blocos. */
    private static final double SKIRT_CELLS = 2.0;
    private static final float SKIRT_MIN = 8.0F;
    /** O topo de um bloco está 1 acima da altura da coluna: é a altura que os chunks desenham. */
    private static final float TOP_OF_COLUMN = 1.0F;

    final LodPlan.Key key;
    private final float[] heights;
    private final int[] colors;
    private final int[] normals;

    private LodPatch(LodPlan.Key key, float[] heights, int[] colors, int[] normals) {
        this.key = key;
        this.heights = heights;
        this.colors = colors;
        this.normals = normals;
    }

    /** Calcula o bloco. Thread-safe: o terreno e a paleta são só leitura. */
    static LodPatch compute(LodPlan.Key key, PlanetTerrain terrain, PlanetMeshGeometry.Palette palette) {
        double cell = key.cell();
        double x0 = key.originX();
        double z0 = key.originZ();
        boolean supersample = cell >= PlanetMeshGeometry.SUPERSAMPLE_MIN_CELL_BLOCKS;
        double spread = 0.35 * cell;
        // um nó a mais de cada lado: as normais da borda olham para fora do bloco e batem com as do vizinho
        int outer = GRID + 2;
        float[] border = new float[outer * outer];
        int[] colors = new int[GRID * GRID];
        double[] height = new double[1];
        double[] extra = new double[6];
        for (int j = 0; j < outer; j++) {
            for (int i = 0; i < outer; i++) {
                double x = x0 + (i - 1) * cell;
                double z = z0 + (j - 1) * cell;
                boolean inside = i >= 1 && i <= GRID && j >= 1 && j <= GRID;
                int extras = 0;
                if (inside && supersample) {
                    extras = 3;
                    extra[0] = x;
                    extra[1] = z + spread;
                    extra[2] = x - 0.87 * spread;
                    extra[3] = z - 0.5 * spread;
                    extra[4] = x + 0.87 * spread;
                    extra[5] = z - 0.5 * spread;
                }
                int argb = PlanetMeshGeometry.shadeVertex(terrain, palette, x, z, extra, extras, height);
                border[j * outer + i] = (float) height[0] + TOP_OF_COLUMN;
                if (inside) {
                    colors[(j - 1) * GRID + i - 1] = argb;
                }
            }
        }
        float[] heights = new float[GRID * GRID];
        int[] normals = new int[GRID * GRID];
        for (int j = 0; j < GRID; j++) {
            for (int i = 0; i < GRID; i++) {
                int at = (j + 1) * outer + i + 1;
                heights[j * GRID + i] = border[at];
                normals[j * GRID + i] = packNormal(border[at + 1] - border[at - 1], border[at + outer] - border[at - outer], cell);
            }
        }
        return new LodPatch(key, heights, colors, normals);
    }

    /** A normal da superfície a partir das diferenças centrais, nos eixos do mundo: x e z em bytes com sinal, y em seguida. */
    static int packNormal(double dx, double dz, double cell) {
        double nx = -dx / (2.0 * cell);
        double nz = -dz / (2.0 * cell);
        double length = Math.sqrt(nx * nx + 1.0 + nz * nz);
        int bx = (int) Math.round(127.0 * nx / length) & 0xFF;
        int by = (int) Math.round(127.0 / length) & 0xFF;
        int bz = (int) Math.round(127.0 * nz / length) & 0xFF;
        return bx | by << 8 | bz << 16;
    }

    /** Escreve os {@link #VERTICES} vértices, relativos à âncora. A ordem é a de {@link #fillIndices}. */
    void write(ByteBuffer out, double anchorX, double anchorZ) {
        double cell = key.cell();
        double x0 = key.originX() - anchorX;
        double z0 = key.originZ() - anchorZ;
        for (int j = 0; j < GRID; j++) {
            for (int i = 0; i < GRID; i++) {
                put(out, x0 + i * cell, heights[j * GRID + i], z0 + j * cell, j * GRID + i);
            }
        }
        float skirt = (float) Math.max(SKIRT_MIN, SKIRT_CELLS * cell);
        for (int i = 0; i < GRID; i++) {
            put(out, x0 + i * cell, heights[i] - skirt, z0, i);
        }
        int last = GRID - 1;
        for (int i = 0; i < GRID; i++) {
            put(out, x0 + i * cell, heights[last * GRID + i] - skirt, z0 + last * cell, last * GRID + i);
        }
        for (int j = 0; j < GRID; j++) {
            put(out, x0, heights[j * GRID] - skirt, z0 + j * cell, j * GRID);
        }
        for (int j = 0; j < GRID; j++) {
            put(out, x0 + last * cell, heights[j * GRID + last] - skirt, z0 + j * cell, j * GRID + last);
        }
    }

    private void put(ByteBuffer out, double x, float y, double z, int node) {
        out.putFloat((float) x).putFloat(y).putFloat((float) z);
        int argb = colors[node];
        out.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
        int normal = normals[node];
        out.put((byte) normal).put((byte) (normal >> 8)).put((byte) (normal >> 16)).put((byte) 0);
    }

    /** Índices de {@code patches} blocos seguidos no buffer de vértices. */
    static void fillIndices(int patches, ByteBuffer out) {
        for (int p = 0; p < patches; p++) {
            int base = p * VERTICES;
            for (int j = 0; j < LodPlan.CELLS; j++) {
                for (int i = 0; i < LodPlan.CELLS; i++) {
                    int a = base + j * GRID + i;
                    quad(out, a, a + 1, a + GRID, a + GRID + 1);
                }
            }
            int skirts = base + GRID * GRID;
            for (int i = 0; i < LodPlan.CELLS; i++) {
                quad(out, base + i, base + i + 1, skirts + i, skirts + i + 1);
                int top = base + LodPlan.CELLS * GRID + i;
                quad(out, top, top + 1, skirts + GRID + i, skirts + GRID + i + 1);
                int left = base + i * GRID;
                quad(out, left, left + GRID, skirts + 2 * GRID + i, skirts + 2 * GRID + i + 1);
                int right = base + i * GRID + LodPlan.CELLS;
                quad(out, right, right + GRID, skirts + 3 * GRID + i, skirts + 3 * GRID + i + 1);
            }
        }
    }

    private static void quad(ByteBuffer out, int a, int b, int c, int d) {
        out.putInt(a).putInt(c).putInt(b).putInt(b).putInt(c).putInt(d);
    }
}
