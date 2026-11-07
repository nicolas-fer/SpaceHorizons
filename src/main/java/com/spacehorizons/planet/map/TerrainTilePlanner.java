package com.spacehorizons.planet.map;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quais tiles da pirâmide um observador quer, em ordem de prioridade: primeiro o nível mais grosso inteiro (cobre mais chão, e em voo rápido é o que dá tempo de chegar), e dentro do nível, do mais perto ao mais
 * longe. Cada nível cobre {@code 2 * RADIUS} tiles de lado em volta do observador, então o alcance dobra a cada nível mais grosso. Java puro.
 */
public final class TerrainTilePlanner {
    /** O nível mais grosso pedido (célula de 160 blocos, alcance de ~20 km). */
    static final int FIRST_LEVEL = 1;
    /** O nível mais fino pedido (célula de 10 blocos, alcance de ~1,3 km): é o dado mais perto dos chunks, sem o DH para cobrir essa região. */
    static final int LAST_LEVEL = 5;
    /** Raio em tiles em volta do observador, em cada nível. */
    static final int RADIUS = 4;
    /** Quanto à frente da trajetória se pede: o tempo para um tile de nível grosso chegar e a malha se reconstruir. */
    static final double LEAD_SECONDS = 5.0;

    /** Leva o ponto do plano ao ponto canônico da grade de tiles; false se ali não há terreno (além da calota, no cilindro). */
    @FunctionalInterface
    public interface Canonical {
        boolean apply(double x, double z, double[] out);
    }

    private TerrainTilePlanner() {
    }

    /** As chaves de um observador parado, perto do chão. */
    public static List<Long> wanted(double x, double z, Canonical canonical) {
        return wanted(x, z, 0.0, 0.0, LAST_LEVEL, canonical);
    }

    /** O nível mais fino que ainda se vê de {@code altitude}: a célula não precisa ser menor que um pixel embaixo da câmera. */
    public static int finestLevel(double altitude, double pixelAngle) {
        double pixel = Math.max(0.0, altitude) * pixelAngle;
        int level = FIRST_LEVEL;
        while (level < LAST_LEVEL && TerrainTiles.cell(level + 1) >= pixel) {
            level++;
        }
        return level;
    }

    /**
     * As chaves em ordem de prioridade, sem repetir, para quem anda a ({@code vx}, {@code vz}) blocos por segundo: o quadrado de cada nível vai {@link #LEAD_SECONDS} à frente, sem deixar o observador
     * de fora dele, e em voo rápido o que fica para trás não gasta cálculo. Perto de uma aresta do cubo, a parte que passa dela cai nos tiles da face vizinha.
     */
    public static List<Long> wanted(double x, double z, double vx, double vz, int lastLevel, Canonical canonical) {
        Set<Long> keys = new LinkedHashSet<>();
        double[] out = new double[2];
        List<int[]> offsets = spiral();
        double speed = Math.hypot(vx, vz);
        for (int level = FIRST_LEVEL; level <= lastLevel; level++) {
            int size = TerrainTiles.size(level);
            double lead = speed <= 0.0 ? 0.0 : Math.min(LEAD_SECONDS, (RADIUS - 1) * size / speed);
            double cx = Math.floor((x + vx * lead) / size) * size + size / 2.0;
            double cz = Math.floor((z + vz * lead) / size) * size + size / 2.0;
            for (int[] offset : offsets) {
                if (canonical.apply(cx + offset[0] * size, cz + offset[1] * size, out)) {
                    keys.add(TerrainTiles.keyAt(level, out[0], out[1]));
                }
            }
        }
        return new ArrayList<>(keys);
    }

    private static List<int[]> spiral() {
        List<int[]> offsets = new ArrayList<>();
        for (int i = -RADIUS; i < RADIUS; i++) {
            for (int j = -RADIUS; j < RADIUS; j++) {
                offsets.add(new int[] {i, j});
            }
        }
        offsets.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        return offsets;
    }
}
