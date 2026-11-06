package com.spacehorizons.dh;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * Quanto o gerador de LOD dos corpos trabalhou, para o autoteste. Fica fora de {@link PlanetLodGenerator} porque esta classe não toca na API do DH e o jogo roda sem ele.
 */
public final class LodStats {
    private static final AtomicLongArray TASKS = new AtomicLongArray(16);
    private static final AtomicLong COLUMNS = new AtomicLong();
    private static final AtomicLong NANOS = new AtomicLong();

    private LodStats() {
    }

    static void record(int detailLevel, int columns, long nanos) {
        TASKS.incrementAndGet(Math.min(detailLevel, TASKS.length() - 1));
        COLUMNS.addAndGet(columns);
        NANOS.addAndGet(nanos);
    }

    /** Tarefas por nível de detalhe, colunas calculadas e tempo de thread gasto, desde o início do jogo. */
    public static String summary() {
        StringBuilder tasks = new StringBuilder();
        long total = 0;
        for (int i = 0; i < TASKS.length(); i++) {
            long count = TASKS.get(i);
            total += count;
            if (count > 0) {
                tasks.append(tasks.isEmpty() ? "" : " ").append('d').append(i).append('=').append(count);
            }
        }
        return total + " tarefas (" + tasks + "), " + COLUMNS.get() + " colunas, " + NANOS.get() / 1_000_000L + " ms de thread";
    }
}
