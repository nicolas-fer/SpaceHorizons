package com.spacehorizons.space.vessel;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/**
 * A montagem do {@link VesselHull} em passos retomáveis (lógica pura, sem Minecraft): o mesmo algoritmo do {@link VesselHullBuilder#build}, mas cada
 * laço guarda onde parou, e {@link #step} trabalha só até o orçamento acabar. Assim a varredura de uma caixa grande (até ~4,2 milhões de blocos) se
 * espalha por vários ticks de servidor. As fases, em ordem: ler as células ({@code FILL}); por escala da grade, a enchente do ar exterior
 * ({@code FLOOD}), a coleta das células expostas ({@code COLLECT}) e, se passou do limite de células, o engrossamento da grade ({@code COARSEN}).
 * O resultado é idêntico ao de uma vez só: {@link VesselHullBuilder#build} apenas roda este objeto sem orçamento.
 */
public final class VesselHullScan {
    /** Quantas iterações de laço entre duas perguntas ao orçamento (perguntar custa um relógio; o passo sempre faz pelo menos isto). */
    public static final int CHECK_EVERY = 1024;
    private static final int MAX_SCALE = 8;

    private enum Phase {
        FILL, FLOOD_INIT, FLOOD, COLLECT, COARSEN, DONE
    }

    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    private final VesselHullBuilder.Cells cells;
    private final float pivotX;
    private final float pivotY;
    private final float pivotZ;
    private final int sx0;
    private final int sy0;
    private final int sz0;

    private int maxCells;
    private Phase phase = Phase.FILL;
    private int[] grid;
    private int gx;
    private int gy;
    private int gz;
    private int scale = 1;
    private int at;                  // posição do laço da fase atual
    // enchente
    private boolean[] outside;
    private int[] stack;
    private int top;
    // coleta
    private IntArrayList cellList;
    private IntArrayList rgbs;
    // engrossamento
    private int[] coarse;
    private VesselHull result;

    public VesselHullScan(int sx, int sy, int sz, VesselHullBuilder.Cells cells, float pivotX, float pivotY, float pivotZ, int maxCells) {
        this.sx0 = sx;
        this.sy0 = sy;
        this.sz0 = sz;
        this.cells = cells;
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        this.pivotZ = pivotZ;
        this.maxCells = maxCells;
        this.grid = new int[sx * sy * sz];
        this.gx = sx;
        this.gy = sy;
        this.gz = sz;
    }

    public boolean done() {
        return this.phase == Phase.DONE;
    }

    /** O casco pronto (só depois de {@link #done}). */
    public VesselHull result() {
        if (this.result == null) {
            throw new IllegalStateException("a varredura não terminou");
        }
        return this.result;
    }

    /** Trabalha até {@code exhausted} dizer que acabou (perguntado a cada {@link #CHECK_EVERY} iterações) e devolve se terminou. */
    public boolean step(BooleanSupplier exhausted) {
        return step(exhausted, CHECK_EVERY);
    }

    /** Como {@link #step(BooleanSupplier)}, com o intervalo de pergunta dado (os testes usam intervalos pequenos). */
    public boolean step(BooleanSupplier exhausted, int checkEvery) {
        int every = Math.max(1, checkEvery);
        while (this.phase != Phase.DONE) {
            boolean finished = switch (this.phase) {
                case FILL -> fill(exhausted, every);
                case FLOOD_INIT -> floodInit();
                case FLOOD -> flood(exhausted, every);
                case COLLECT -> collect(exhausted, every);
                case COARSEN -> coarsen(exhausted, every);
                case DONE -> true;
            };
            if (!finished) {
                return false;
            }
        }
        return true;
    }

    private boolean fill(BooleanSupplier exhausted, int every) {
        int total = this.grid.length;
        int n = 0;
        for (; this.at < total; this.at++) {
            if (n++ == every) {
                n = 0;
                if (exhausted.getAsBoolean()) {
                    return false;
                }
            }
            int i = this.at;
            int x = i % this.sx0;
            int z = (i / this.sx0) % this.sz0;
            int y = i / (this.sx0 * this.sz0);
            int c = this.cells.colorAt(x, y, z);
            this.grid[i] = c == 0 ? 0 : 0xFF000000 | c;
        }
        this.at = 0;
        this.phase = Phase.FLOOD_INIT;
        return true;
    }

    /** Prepara a enchente: ar exterior a partir do canto da borda de uma célula de largura em volta da caixa. */
    private boolean floodInit() {
        int nx = this.gx + 2;
        int ny = this.gy + 2;
        int nz = this.gz + 2;
        this.outside = new boolean[nx * ny * nz];
        this.stack = new int[1024];
        this.top = 0;
        this.stack[this.top++] = 0;
        this.outside[0] = true;
        this.cellList = new IntArrayList();
        this.rgbs = new IntArrayList();
        this.at = 0;
        this.phase = Phase.FLOOD;
        return true;
    }

    private boolean flood(BooleanSupplier exhausted, int every) {
        int sx = this.gx;
        int sy = this.gy;
        int sz = this.gz;
        int nx = sx + 2;
        int ny = sy + 2;
        int nz = sz + 2;
        int n = 0;
        while (this.top > 0) {
            if (n++ == every) {
                n = 0;
                if (exhausted.getAsBoolean()) {
                    return false;
                }
            }
            int pos = this.stack[--this.top];
            int x = pos % nx;
            int z = (pos / nx) % nz;
            int y = pos / (nx * nz);
            for (int d = 0; d < 6; d++) {
                int ax = x + DX[d];
                int ay = y + DY[d];
                int az = z + DZ[d];
                if (ax < 0 || ay < 0 || az < 0 || ax >= nx || ay >= ny || az >= nz) {
                    continue;
                }
                int idx = ax + nx * (az + nz * ay);
                if (this.outside[idx]) {
                    continue;
                }
                boolean inside = ax >= 1 && ax <= sx && ay >= 1 && ay <= sy && az >= 1 && az <= sz;
                if (inside && this.grid[(ax - 1) + sx * ((az - 1) + sz * (ay - 1))] != 0) {
                    continue;      // bloco sólido
                }
                this.outside[idx] = true;
                if (this.top == this.stack.length) {
                    this.stack = Arrays.copyOf(this.stack, this.top * 2);
                }
                this.stack[this.top++] = idx;
            }
        }
        this.stack = null;
        this.at = 0;
        this.phase = Phase.COLLECT;
        return true;
    }

    /** As células sólidas que tocam o ar exterior (ou a borda); passou de {@code maxCells}: engrossa a grade (ou, no limite, refaz sem teto). */
    private boolean collect(BooleanSupplier exhausted, int every) {
        int sx = this.gx;
        int sy = this.gy;
        int sz = this.gz;
        int nx = sx + 2;
        int nz = sz + 2;
        int total = sx * sy * sz;
        boolean[] out = this.outside;
        int n = 0;
        for (; this.at < total; this.at++) {
            if (n++ == every) {
                n = 0;
                if (exhausted.getAsBoolean()) {
                    return false;
                }
            }
            int i = this.at;
            int c = this.grid[i];
            if (c == 0) {
                continue;
            }
            int px1 = i % sx + 1;
            int pz1 = (i / sx) % sz + 1;
            int py1 = i / (sx * sz) + 1;
            boolean exposed = out[(px1 + 1) + nx * (pz1 + nz * py1)] || out[(px1 - 1) + nx * (pz1 + nz * py1)]
                    || out[px1 + nx * (pz1 + nz * (py1 + 1))] || out[px1 + nx * (pz1 + nz * (py1 - 1))]
                    || out[px1 + nx * ((pz1 + 1) + nz * py1)] || out[px1 + nx * ((pz1 - 1) + nz * py1)];
            if (exposed) {
                if (this.cellList.size() >= this.maxCells) {
                    this.outside = null;
                    this.cellList = null;
                    this.rgbs = null;
                    this.at = 0;
                    if (this.scale >= MAX_SCALE) {
                        this.maxCells = Integer.MAX_VALUE;
                        this.phase = Phase.FLOOD_INIT;
                    } else {
                        this.coarse = new int[((sx + 1) / 2) * ((sy + 1) / 2) * ((sz + 1) / 2)];
                        this.phase = Phase.COARSEN;
                    }
                    return true;
                }
                this.cellList.add(i);
                this.rgbs.add(c & 0xFFFFFF);
            }
        }
        // paleta (as cores exatas; se passar do limite, as cores são quantizadas a 4 bits por canal)
        short[] colors = new short[this.cellList.size()];
        int[] palette = paletteOf(this.rgbs, colors, false);
        if (palette == null) {
            palette = paletteOf(this.rgbs, colors, true);
        }
        this.result = new VesselHull(sx, sy, sz, this.scale, this.pivotX, this.pivotY, this.pivotZ, palette, this.cellList.toIntArray(), colors);
        this.outside = null;
        this.cellList = null;
        this.rgbs = null;
        this.grid = null;
        this.phase = Phase.DONE;
        return true;
    }

    /** A grade com células de 2x2x2: sólida se qualquer uma das oito é; a cor é a da primeira sólida. */
    private boolean coarsen(BooleanSupplier exhausted, int every) {
        int gx = this.gx;
        int gy = this.gy;
        int gz = this.gz;
        int nx = (gx + 1) / 2;
        int ny = (gy + 1) / 2;
        int nz = (gz + 1) / 2;
        int total = gx * gy * gz;
        int n = 0;
        for (; this.at < total; this.at++) {
            if (n++ == every) {
                n = 0;
                if (exhausted.getAsBoolean()) {
                    return false;
                }
            }
            int i = this.at;
            int c = this.grid[i];
            if (c != 0) {
                int x = i % gx;
                int z = (i / gx) % gz;
                int y = i / (gx * gz);
                int to = (x >> 1) + nx * ((z >> 1) + nz * (y >> 1));
                if (this.coarse[to] == 0) {
                    this.coarse[to] = c;
                }
            }
        }
        this.grid = this.coarse;
        this.coarse = null;
        this.gx = nx;
        this.gy = ny;
        this.gz = nz;
        this.scale *= 2;
        this.at = 0;
        this.phase = Phase.FLOOD_INIT;
        return true;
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
