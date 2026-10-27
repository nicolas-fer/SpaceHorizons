package com.spacehorizons.ship.eva;

import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Onde vale a EVA (fase 2c, {@code docs/PLANO_NAVES.md} 3.5). Fora da caixa de qualquer nave, no estaleiro, é vácuo e microgravidade; dentro
 * da caixa a nave segue como estava (gravidade 1, ar respirável). A plataforma de EVA é o espaço do estaleiro até {@link #RADIUS} blocos do
 * casco; além disso o jogador vai para o espaço aberto ({@link EvaTransfers}).
 */
public final class EvaZones {
    /** Distância do casco até onde a EVA fica no estaleiro (blocos). Além dela o jogador vira entidade livre no {@code space}. */
    public static final double RADIUS = 48.0;
    /** Distância até onde a volta ao estaleiro acontece (histerese: menor que {@link #RADIUS}, para não ir e vir na fronteira). */
    public static final double RETURN_RADIUS = 44.0;
    /** Intervalo mínimo entre duas trocas do mesmo jogador (ticks): a histerese de distância não basta sozinha para a fronteira. */
    public static final int MIN_TRANSFER_TICKS = 20;
    /**
     * Raio (blocos do centro da caixa) dentro do qual o jogador livre no espaço fica ligado à nave: o estado dele vira relativo à nave
     * ({@link EvaLink}). Além dele, é o jogador livre de sempre (velocidade absoluta).
     */
    public static final double FREE_RADIUS = 512.0;

    private EvaZones() {
    }

    /** A distância (blocos, do centro da caixa) é menor que {@link #FREE_RADIUS}: o jogador segue ligado à nave. */
    public static boolean linkable(double distance) {
        return distance < FREE_RADIUS;
    }

    /**
     * O ponto (x, y, z) do estaleiro está fora de toda caixa de nave? Pela célula: sem nave na célula do ponto, ou o ponto está fora da
     * caixa da nave dela. Não olha a dimensão: quem chama confere que é o estaleiro.
     */
    public static boolean outsideShips(MinecraftServer server, double x, double y, double z) {
        ShipRecord ship = ShipRegistry.get(server).atPosition(x, z);
        return ship == null || !ship.box().contains(x, y, z);
    }

    /**
     * Distância (blocos) do ponto até a caixa da nave {@code ship}, em XYZ. Zero dentro da caixa. Mede contra a caixa inteira, não só o
     * casco: a margem de {@link #RADIUS} é contada a partir da face de fora.
     */
    public static double distanceToBox(ShipYard.Box box, double x, double y, double z) {
        double dx = Math.max(Math.max(box.minX() - x, 0.0), x - (box.maxX() + 1));
        double dy = Math.max(Math.max(box.minY() - y, 0.0), y - (box.maxY() + 1));
        double dz = Math.max(Math.max(box.minZ() - z, 0.0), z - (box.maxZ() + 1));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** O jogador no estaleiro está longe o bastante do casco para ir ao espaço ({@link #RADIUS}). */
    public static boolean shouldLeave(double distance) {
        return distance > RADIUS;
    }

    /** O jogador no espaço está perto o bastante da nave para voltar ao estaleiro ({@link #RETURN_RADIUS}). */
    public static boolean shouldReturn(double distance) {
        return distance < RETURN_RADIUS;
    }

    /** O nível é espaço aberto ou estaleiro, onde a EVA vale (o resto do mundo segue como antes)? */
    public static boolean appliesTo(Level level) {
        return SpaceDimension.is(level) || ShipYard.is(level);
    }
}
