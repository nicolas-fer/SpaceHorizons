package com.spacehorizons.rocket.wreck;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Onde pôr as caixas de destroços, sem Minecraft: posições livres em volta do ponto do impacto, as mais próximas primeiro (empate: a mais
 * baixa). Antes da busca o centro desce até o chão, porque o ponto da batida de uma nave alta pode ficar vários blocos acima dele.
 */
public final class WreckSpots {
    /** Alcance da busca em cada eixo, em blocos. */
    public static final int RADIUS = 6;

    private WreckSpots() {
    }

    /** A posição aceita uma caixa (ar ou bloco substituível)? */
    @FunctionalInterface
    public interface Free {
        boolean test(int x, int y, int z);
    }

    public record Spot(int x, int y, int z) {
    }

    private record Offset(int x, int y, int z) {
        int distanceSq() {
            return this.x * this.x + this.y * this.y + this.z * this.z;
        }
    }

    private static final List<Offset> OFFSETS = offsets();

    private static List<Offset> offsets() {
        List<Offset> out = new ArrayList<>();
        for (int y = -RADIUS; y <= RADIUS; y++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                for (int x = -RADIUS; x <= RADIUS; x++) {
                    out.add(new Offset(x, y, z));
                }
            }
        }
        out.sort(Comparator.comparingInt(Offset::distanceSq).thenComparingInt(Offset::y));
        return List.copyOf(out);
    }

    /**
     * Até `count` posições livres e distintas. `maxDrop` é o quanto o centro pode descer atrás do chão; sem chão nesse alcance ele fica onde
     * está. Pode devolver menos que `count` (ou nenhuma): o que não couber cai solto.
     */
    public static List<Spot> find(int centerX, int centerY, int centerZ, int maxDrop, int count, Free free) {
        int ground = centerY;
        while (centerY - ground <= maxDrop && free.test(centerX, ground - 1, centerZ)) {
            ground--;
        }
        int y = centerY - ground <= maxDrop ? ground : centerY;
        List<Spot> found = new ArrayList<>();
        for (Offset o : OFFSETS) {
            if (found.size() >= count) {
                break;
            }
            if (free.test(centerX + o.x, y + o.y, centerZ + o.z)) {
                found.add(new Spot(centerX + o.x, y + o.y, centerZ + o.z));
            }
        }
        return found;
    }
}
