package com.spacehorizons.rocket.wreck;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    /** A posição tem apoio firme abaixo dela (sem contar outras caixas já escolhidas)? */
    @FunctionalInterface
    public interface Support {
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
        return find(centerX, centerY, centerZ, maxDrop, count, free, (x, y, z) -> true);
    }

    public static List<Spot> find(int centerX, int centerY, int centerZ, int maxDrop, int count, Free free, Support support) {
        int ground = centerY;
        while (centerY - ground <= maxDrop && free.test(centerX, ground - 1, centerZ)) {
            ground--;
        }
        int y = centerY - ground <= maxDrop ? ground : centerY;
        List<Spot> found = new ArrayList<>();
        Set<Spot> placed = new HashSet<>();
        for (Offset o : OFFSETS) {
            if (found.size() >= count) {
                break;
            }
            int cx = centerX + o.x;
            int cy = y + o.y;
            int cz = centerZ + o.z;
            if (!isAvailable(cx, cy, cz, free, placed)) {
                continue;
            }
            int dropY = cy;
            if (!isSupported(cx, dropY, cz, support, placed)) {
                while (cy - dropY < maxDrop && isAvailable(cx, dropY - 1, cz, free, placed)) {
                    dropY--;
                    if (isSupported(cx, dropY, cz, support, placed)) {
                        break;
                    }
                }
            }
            if (isSupported(cx, dropY, cz, support, placed)) {
                Spot spot = new Spot(cx, dropY, cz);
                found.add(spot);
                placed.add(spot);
            }
        }
        return found;
    }

    private static boolean isAvailable(int x, int y, int z, Free free, Set<Spot> placed) {
        return !placed.contains(new Spot(x, y, z)) && free.test(x, y, z);
    }

    private static boolean isSupported(int x, int y, int z, Support support, Set<Spot> placed) {
        return placed.contains(new Spot(x, y - 1, z)) || support.test(x, y, z);
    }
}
