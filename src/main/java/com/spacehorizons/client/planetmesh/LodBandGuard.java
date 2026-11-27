package com.spacehorizons.client.planetmesh;

import java.nio.ByteBuffer;

import org.jspecify.annotations.Nullable;

/** As proteções da faixa de LOD (Java puro): quando há o que mandar para a GPU, e a trava depois de um erro de renderização. */
final class LodBandGuard {
    private @Nullable Object world;
    private boolean tripped;

    /** Montagem sem blocos ou sem bytes não vira buffer: a GPU recusa criar um a partir de dados vazios. */
    static boolean hasGeometry(int patches, ByteBuffer vertices) {
        return patches > 0 && vertices.hasRemaining();
    }

    /** Malha sem vértices ou sem índices não vira buffer; a anterior continua. */
    static boolean hasMesh(ByteBuffer vertices, ByteBuffer indices) {
        return vertices.hasRemaining() && indices.hasRemaining();
    }

    /** Diz se a faixa está desligada neste mundo. Um mundo ou dimensão diferente do anterior religa. */
    boolean blocked(@Nullable Object current) {
        if (current != world) {
            world = current;
            tripped = false;
        }
        return tripped;
    }

    /** Desliga até {@link #clear} ou até o mundo mudar. */
    void trip() {
        tripped = true;
    }

    /** Religa e esquece o mundo, para não segurar o level na memória. */
    void clear() {
        world = null;
        tripped = false;
    }
}
