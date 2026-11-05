package com.spacehorizons.space.vessel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/**
 * A varredura do casco em passos ({@link VesselHullScan}) tem de dar exatamente o casco da varredura de uma vez só. A referência é uma cópia
 * do algoritmo de antes da divisão em passos (o {@code VesselHullBuilder.build} de um laço só), para o teste não comparar o código com ele mesmo.
 */
class VesselHullScanTest {
    private static final int STEEL = 0x778899;
    private static final int BRICK = 0xB04A3A;

    /** Roda a varredura em passos de {@code unitsPerStep} perguntas ao orçamento; devolve o casco e o número de passos. */
    private static Object[] stepped(int sx, int sy, int sz, VesselHullBuilder.Cells cells, int maxCells, int checkEvery, int questionsPerStep) {
        VesselHullScan scan = new VesselHullScan(sx, sy, sz, cells, sx / 2.0F, sy / 2.0F, sz / 2.0F, maxCells);
        int steps = 0;
        while (true) {
            AtomicInteger asked = new AtomicInteger();
            steps++;
            if (scan.step(() -> asked.incrementAndGet() >= questionsPerStep, checkEvery)) {
                break;
            }
            assertFalse(scan.done());
            assertTrue(steps < 10_000_000, "a varredura não anda");
        }
        return new Object[] {scan.result(), steps};
    }

    private static void assertSame(VesselHull expected, VesselHull actual) {
        assertEquals(expected.sizeX, actual.sizeX);
        assertEquals(expected.sizeY, actual.sizeY);
        assertEquals(expected.sizeZ, actual.sizeZ);
        assertEquals(expected.scale, actual.scale);
        assertEquals(expected.pivotX, actual.pivotX);
        assertEquals(expected.cellCount(), actual.cellCount());
        assertArrayEquals(expected.encode(), actual.encode());
    }

    private static void compare(String nome, int sx, int sy, int sz, VesselHullBuilder.Cells cells, int maxCells) {
        VesselHull reference = Referencia.build(sx, sy, sz, cells, sx / 2.0F, sy / 2.0F, sz / 2.0F, maxCells);
        assertSame(reference, VesselHullBuilder.build(sx, sy, sz, cells, sx / 2.0F, sy / 2.0F, sz / 2.0F, maxCells));
        int[][] cortes = {{1, 1}, {7, 1}, {64, 3}, {1024, 1}, {1, 1000}};
        boolean varios = false;
        for (int[] c : cortes) {
            Object[] r = stepped(sx, sy, sz, cells, maxCells, c[0], c[1]);
            assertSame(reference, (VesselHull) r[0]);
            varios |= (int) r[1] > 1;
        }
        assertTrue(varios, nome + ": nenhum corte dividiu o trabalho em mais de um passo");
    }

    /** Uma nave tosca: casco de aço com janelas, sala fechada por dentro, uma antena solta e ar preso. */
    private static int ship(int x, int y, int z, int sx, int sy, int sz) {
        boolean shell = x == 0 || y == 0 || z == 0 || x == sx - 1 || y == sy - 1 || z == sz - 1;
        if (shell) {
            return (x + y + z) % 5 == 0 ? BRICK : STEEL;
        }
        if (x == sx / 2 && z == sz / 2) {
            return 0x55AA55;       // coluna interna
        }
        return 0;
    }

    @Test
    void casco_oco_igual_a_referencia() {
        compare("oco", 9, 12, 7, (x, y, z) -> ship(x, y, z, 9, 12, 7), VesselHullBuilder.MAX_BLOCKS);
    }

    @Test
    void caixa_vazia_e_um_bloco() {
        compare("vazia", 5, 5, 5, (x, y, z) -> 0, VesselHullBuilder.MAX_BLOCKS);
        compare("um", 3, 3, 3, (x, y, z) -> x == 1 && y == 1 && z == 1 ? STEEL : 0, VesselHullBuilder.MAX_BLOCKS);
    }

    @Test
    void ruido_com_cavidades_e_dimensoes_impares() {
        compare("ruido", 13, 11, 17, (x, y, z) -> ((x * 7 + y * 13 + z * 31) % 5 < 2) ? (((x ^ y ^ z) & 1) == 0 ? STEEL : BRICK) : 0,
                VesselHullBuilder.MAX_BLOCKS);
    }

    @Test
    void passou_do_limite_engrossa_a_grade() {
        compare("engrossa", 32, 32, 32, (x, y, z) -> STEEL, 2000);
        compare("engrossa-ruido", 21, 19, 23, (x, y, z) -> ((x * 3 + y * 5 + z * 11) % 3 != 0) ? STEEL : 0, 150);
    }

    @Test
    void limite_minusculo_chega_a_escala_maxima_e_refaz_sem_teto() {
        compare("escala-maxima", 40, 40, 40, (x, y, z) -> ((x + 2 * y + 3 * z) % 2 == 0) ? STEEL : 0, 3);
    }

    @Test
    void paleta_estoura_e_quantiza() {
        compare("paleta", 32, 32, 32, (x, y, z) -> (((x + 32 * (y + 32 * z)) * 257) & 0xFFFFFF) | 1, VesselHullBuilder.MAX_BLOCKS);
    }

    @Test
    void a_leitura_das_celulas_e_feita_na_mesma_ordem() {
        StringBuilder a = new StringBuilder();
        StringBuilder b = new StringBuilder();
        Referencia.build(3, 4, 5, (x, y, z) -> {
            a.append(x).append(',').append(y).append(',').append(z).append(';');
            return 0;
        }, 0, 0, 0, 10);
        stepped(3, 4, 5, (x, y, z) -> {
            b.append(x).append(',').append(y).append(',').append(z).append(';');
            return 0;
        }, 10, 5, 2);
        assertEquals(a.toString(), b.toString());
    }

    @Test
    void cada_passo_faz_pelo_menos_um_bloco_de_trabalho() {
        // orçamento sempre esgotado: ainda assim o passo anda checkEvery iterações e a varredura termina
        Object[] r = stepped(16, 16, 16, (x, y, z) -> STEEL, VesselHullBuilder.MAX_BLOCKS, 100, 1);
        assertTrue((int) r[1] > 40, "passos=" + r[1]);
    }

    /** O {@code VesselHullBuilder.build} de antes da divisão em passos, copiado sem mudança. */
    private static final class Referencia {
        private static final int MAX_SCALE = 8;

        static VesselHull build(int sx, int sy, int sz, VesselHullBuilder.Cells cells, float pivotX, float pivotY, float pivotZ, int maxCells) {
            int[] grid = new int[sx * sy * sz];
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    for (int x = 0; x < sx; x++) {
                        int c = cells.colorAt(x, y, z);
                        grid[x + sx * (z + sz * y)] = c == 0 ? 0 : 0xFF000000 | c;
                    }
                }
            }
            int scale = 1;
            int gx = sx;
            int gy = sy;
            int gz = sz;
            int[] current = grid;
            while (true) {
                VesselHull hull = shell(gx, gy, gz, current, scale, pivotX, pivotY, pivotZ, maxCells);
                if (hull != null || scale >= MAX_SCALE) {
                    return hull != null ? hull : shell(gx, gy, gz, current, scale, pivotX, pivotY, pivotZ, Integer.MAX_VALUE);
                }
                int nx = (gx + 1) / 2;
                int ny = (gy + 1) / 2;
                int nz = (gz + 1) / 2;
                current = coarser(current, gx, gy, gz, nx, ny, nz);
                gx = nx;
                gy = ny;
                gz = nz;
                scale *= 2;
            }
        }

        private static int[] coarser(int[] grid, int gx, int gy, int gz, int nx, int ny, int nz) {
            int[] out = new int[nx * ny * nz];
            for (int y = 0; y < gy; y++) {
                for (int z = 0; z < gz; z++) {
                    for (int x = 0; x < gx; x++) {
                        int c = grid[x + gx * (z + gz * y)];
                        if (c != 0) {
                            int at = (x >> 1) + nx * ((z >> 1) + nz * (y >> 1));
                            if (out[at] == 0) {
                                out[at] = c;
                            }
                        }
                    }
                }
            }
            return out;
        }

        private static VesselHull shell(int sx, int sy, int sz, int[] grid, int scale, float px, float py, float pz, int maxCells) {
            int nx = sx + 2;
            int ny = sy + 2;
            int nz = sz + 2;
            boolean[] outside = new boolean[nx * ny * nz];
            int[] stack = new int[1024];
            int top = 0;
            stack[top++] = 0;
            outside[0] = true;
            int[] dx = {1, -1, 0, 0, 0, 0};
            int[] dy = {0, 0, 1, -1, 0, 0};
            int[] dz = {0, 0, 0, 0, 1, -1};
            while (top > 0) {
                int at = stack[--top];
                int x = at % nx;
                int z = (at / nx) % nz;
                int y = at / (nx * nz);
                for (int d = 0; d < 6; d++) {
                    int ax = x + dx[d];
                    int ay = y + dy[d];
                    int az = z + dz[d];
                    if (ax < 0 || ay < 0 || az < 0 || ax >= nx || ay >= ny || az >= nz) {
                        continue;
                    }
                    int idx = ax + nx * (az + nz * ay);
                    if (outside[idx]) {
                        continue;
                    }
                    boolean inside = ax >= 1 && ax <= sx && ay >= 1 && ay <= sy && az >= 1 && az <= sz;
                    if (inside && grid[(ax - 1) + sx * ((az - 1) + sz * (ay - 1))] != 0) {
                        continue;
                    }
                    outside[idx] = true;
                    if (top == stack.length) {
                        stack = Arrays.copyOf(stack, top * 2);
                    }
                    stack[top++] = idx;
                }
            }
            IntArrayList cells = new IntArrayList();
            IntArrayList rgbs = new IntArrayList();
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    for (int x = 0; x < sx; x++) {
                        int c = grid[x + sx * (z + sz * y)];
                        if (c == 0) {
                            continue;
                        }
                        int px1 = x + 1;
                        int py1 = y + 1;
                        int pz1 = z + 1;
                        boolean exposed = outside[(px1 + 1) + nx * (pz1 + nz * py1)] || outside[(px1 - 1) + nx * (pz1 + nz * py1)]
                                || outside[px1 + nx * (pz1 + nz * (py1 + 1))] || outside[px1 + nx * (pz1 + nz * (py1 - 1))]
                                || outside[px1 + nx * ((pz1 + 1) + nz * py1)] || outside[px1 + nx * ((pz1 - 1) + nz * py1)];
                        if (exposed) {
                            if (cells.size() >= maxCells) {
                                return null;
                            }
                            cells.add(x + sx * (z + sz * y));
                            rgbs.add(c & 0xFFFFFF);
                        }
                    }
                }
            }
            short[] colors = new short[cells.size()];
            int[] palette = paletteOf(rgbs, colors, false);
            if (palette == null) {
                palette = paletteOf(rgbs, colors, true);
            }
            return new VesselHull(sx, sy, sz, scale, px, py, pz, palette, cells.toIntArray(), colors);
        }

        private static int[] paletteOf(IntArrayList rgbs, short[] colors, boolean quantize) {
            Int2ShortOpenHashMap index = new Int2ShortOpenHashMap();
            index.defaultReturnValue((short) -1);
            IntArrayList palette = new IntArrayList();
            for (int i = 0; i < rgbs.size(); i++) {
                int rgb = quantize ? (rgbs.getInt(i) & 0xF0F0F0) | 0x080808 : rgbs.getInt(i);
                short at = index.get(rgb);
                if (at < 0) {
                    if (palette.size() >= VesselHull.MAX_PALETTE) {
                        return null;
                    }
                    at = (short) palette.size();
                    index.put(rgb, at);
                    palette.add(rgb);
                }
                colors[i] = at;
            }
            return palette.toIntArray();
        }
    }
}
