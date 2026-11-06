package com.spacehorizons.client.planetmesh;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Predicate;

/**
 * Quais blocos da faixa de LOD desenhar (Java puro, sem Minecraft). A faixa cobre o que vem depois dos chunks: uma quadtree no plano da dimensão, ancorada no mundo, de modo que um bloco não muda enquanto a
 * câmera anda e o terreno não "nada". Cada bloco tem {@link #CELLS} células de {@code 2^nível} blocos.
 *
 * <p>Um bloco se divide quando a câmera está a menos de {@link #SPLIT} vezes o lado dele, contando a altura: subir engrossa o detalhe sozinho. Só se divide quando os quatro filhos já estão prontos; até lá, o pai
 * continua desenhado, e nunca sobra buraco nem sobreposição. O que falta volta como pedido, primeiro os mais grossos.
 */
final class LodPlan {
    /** Células por lado de um bloco. */
    static final int CELLS = 32;
    /** O nível mais fino: célula de 4 blocos, bloco de 128. */
    static final int MIN_LEVEL = 2;
    /** O nível mais grosso: célula de 256 blocos, bloco de 8.192. */
    static final int ROOT_LEVEL = 8;
    /** Divide abaixo desta distância, em lados de bloco: dá uma célula entre 1/128 e 1/64 da distância, e cabe em {@link #MAX_PATCHES} sem faltar para a região embaixo da câmera. */
    static final double SPLIT = 2.0;
    /** Teto de blocos desenhados, que dimensiona os buffers. */
    static final int MAX_PATCHES = 400;

    /** Um bloco da quadtree: {@code ix} e {@code iz} contam lados de bloco a partir da origem do plano. */
    record Key(int level, int ix, int iz) {
        double size() {
            return (double) CELLS * (1L << level);
        }

        double cell() {
            return 1L << level;
        }

        double originX() {
            return ix * size();
        }

        double originZ() {
            return iz * size();
        }

        Key child(int i) {
            return new Key(level - 1, 2 * ix + (i & 1), 2 * iz + (i >> 1));
        }
    }

    private LodPlan() {
    }

    /**
     * Preenche {@code emit} com os blocos a desenhar e {@code request} com os que faltam calcular.
     *
     * @param height altura da câmera sobre o terreno, em blocos
     * @param radius até onde a faixa vai, em blocos a partir da câmera
     * @param ready diz se um bloco já está calculado
     */
    static void select(double camX, double height, double camZ, double radius, Predicate<Key> ready, List<Key> emit, List<Key> request) {
        ArrayDeque<Key> queue = new ArrayDeque<>();
        double rootSize = new Key(ROOT_LEVEL, 0, 0).size();
        int minX = (int) Math.floor((camX - radius) / rootSize);
        int maxX = (int) Math.floor((camX + radius) / rootSize);
        int minZ = (int) Math.floor((camZ - radius) / rootSize);
        int maxZ = (int) Math.floor((camZ + radius) / rootSize);
        for (int ix = minX; ix <= maxX; ix++) {
            for (int iz = minZ; iz <= maxZ; iz++) {
                Key root = new Key(ROOT_LEVEL, ix, iz);
                if (horizontalDistance(root, camX, camZ) <= radius) {
                    queue.add(root);
                }
            }
        }
        while (!queue.isEmpty()) {
            Key key = queue.poll();
            if (!ready.test(key)) {
                request.add(key);
                continue;
            }
            boolean split = key.level() > MIN_LEVEL && shouldSplit(key, camX, height, camZ);
            if (split && emit.size() + queue.size() + 4 <= MAX_PATCHES) {
                boolean allReady = true;
                for (int i = 0; i < 4; i++) {
                    Key child = key.child(i);
                    if (!ready.test(child)) {
                        request.add(child);
                        allReady = false;
                    }
                }
                if (allReady) {
                    for (int i = 0; i < 4; i++) {
                        queue.add(key.child(i));
                    }
                    continue;
                }
            }
            emit.add(key);
        }
    }

    static boolean shouldSplit(Key key, double camX, double height, double camZ) {
        return Math.hypot(horizontalDistance(key, camX, camZ), height) < SPLIT * key.size();
    }

    /** Distância horizontal da câmera ao ponto mais próximo do bloco; 0 se ela está em cima dele. */
    static double horizontalDistance(Key key, double camX, double camZ) {
        double dx = Math.max(Math.max(key.originX() - camX, camX - (key.originX() + key.size())), 0.0);
        double dz = Math.max(Math.max(key.originZ() - camZ, camZ - (key.originZ() + key.size())), 0.0);
        return Math.hypot(dx, dz);
    }
}
