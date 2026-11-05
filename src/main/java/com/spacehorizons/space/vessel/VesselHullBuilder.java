package com.spacehorizons.space.vessel;

/**
 * Monta o {@link VesselHull} (casco externo esparso) a partir de uma grade de células sólidas (lógica pura, sem Minecraft). O interior é
 * descartado: o ar EXTERIOR é achado por enchente a partir da borda da caixa (o ar fechado dentro do casco não conta) e só ficam as células sólidas
 * que tocam esse ar (ou a borda da caixa). Um casco com blocos demais vira uma grade mais grossa (células de 2, 4 ou 8 blocos), para o pacote e a
 * malha do cliente ficarem limitados. A montagem em si está em {@link VesselHullScan}, em passos retomáveis (a caixa grande de uma nave não pode
 * parar o tick do servidor); aqui ela roda de uma vez só.
 */
public final class VesselHullBuilder {
    /** Teto de células do casco enviado (depois disto a grade engrossa). */
    public static final int MAX_BLOCKS = 60_000;

    private VesselHullBuilder() {
    }

    /** A grade de entrada: a cor ARGB de cada bloco (0 = ar; qualquer outro valor = sólido, com os 24 bits baixos como RGB). */
    @FunctionalInterface
    public interface Cells {
        int colorAt(int x, int y, int z);
    }

    /** Monta o casco de uma caixa de {@code sx x sy x sz} blocos com o pivô dado (em blocos), no limite {@link #MAX_BLOCKS}. */
    public static VesselHull build(int sx, int sy, int sz, Cells cells, float pivotX, float pivotY, float pivotZ) {
        return build(sx, sy, sz, cells, pivotX, pivotY, pivotZ, MAX_BLOCKS);
    }

    public static VesselHull build(int sx, int sy, int sz, Cells cells, float pivotX, float pivotY, float pivotZ, int maxCells) {
        VesselHullScan scan = new VesselHullScan(sx, sy, sz, cells, pivotX, pivotY, pivotZ, maxCells);
        scan.step(() -> false);
        return scan.result();
    }
}
