package com.spacehorizons.ship.eva;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.ship.ShipChunkTickets;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.travel.TravelTransferPayload;
import com.spacehorizons.space.travel.TravelTransfers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A correia da EVA (fase 2c, {@code docs/PLANO_NAVES.md} 3.5): o jogador no estaleiro a mais de {@link EvaZones#RADIUS} blocos do casco vai
 * para o {@code space} como entidade livre, na posição e na velocidade que a nave dele tem no espaço ({@link EvaFrame} para a nave,
 * {@link FrameBridge} para a dimensão); e volta ao estaleiro ao se aproximar a menos de {@link EvaZones#RETURN_RADIUS} de uma nave que voa.
 *
 * <p>Fonte única da velocidade: a que o jogador tem é a do movimento real, medida pela posição de um tick para o outro ({@link #tick}), e
 * não o {@code getDeltaMovement} do servidor (que o cliente não atualiza). Na troca, a velocidade nova vai ao cliente num pacote
 * ({@link EvaSetup.EvaVelocityPayload}): é ela que o jato soma. Entre duas trocas há um intervalo mínimo ({@link EvaZones#MIN_TRANSFER_TICKS}).
 */
public final class EvaTransfers {
    /** Posição e tempo da última leitura de cada jogador em EVA: a velocidade é a diferença entre duas leituras. */
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    /** Tick do servidor da última troca de cada jogador (para o intervalo mínimo). */
    private static final Map<UUID, Integer> LAST_TRANSFER = new HashMap<>();

    private EvaTransfers() {
    }

    /** A cada tick do servidor: lê a velocidade de cada jogador e confere a saída (estaleiro) e a volta (espaço). */
    static void tick(MinecraftServer server) {
        ServerLevel space = TravelTransfers.findSpace(server);
        ServerLevel yard = ShipYard.level(server);
        if (space == null || yard == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!TravelTransfers.isReady(player)) {
                continue;
            }
            Vec3 pos = player.position();
            Vec3 last = LAST_POS.put(player.getUUID(), pos);
            Vec3 velocity = last == null ? player.getDeltaMovement() : pos.subtract(last);
            if (!inEva(player) || cooling(server, player)) {
                continue;
            }
            try {
                if (ShipYard.is(player.level())) {
                    toSpace(server, player, space, velocity);
                } else if (SpaceDimension.is(player.level())) {
                    toYard(server, player, yard, velocity);
                }
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error("[eva] a correia do jogador {} falhou neste tick", player.getGameProfile().name(), e);
            }
        }
    }

    /** Só a EVA troca de lugar: no estaleiro fora das caixas, ou no espaço aberto. */
    private static boolean inEva(ServerPlayer player) {
        return ShipYard.is(player.level()) || SpaceDimension.is(player.level());
    }

    /** O jogador trocou de lugar há menos de {@link EvaZones#MIN_TRANSFER_TICKS} ticks. */
    private static boolean cooling(MinecraftServer server, ServerPlayer player) {
        Integer last = LAST_TRANSFER.get(player.getUUID());
        return last != null && server.getTickCount() - last < EvaZones.MIN_TRANSFER_TICKS;
    }

    /** No estaleiro, a mais de {@link EvaZones#RADIUS} de toda caixa: vai para o espaço, na posição e velocidade da nave dele. */
    static void toSpace(MinecraftServer server, ServerPlayer player, ServerLevel space, Vec3 dv) {
        ShipRecord ship = ShipRegistry.get(server).atPosition(player.getX(), player.getZ());
        if (ship == null) {
            return;
        }
        double gap = EvaZones.distanceToBox(ship.box(), player.getX(), player.getY(), player.getZ());
        if (!EvaZones.shouldLeave(gap)) {
            return;
        }
        ShipFlightTicker.Live live = flying(ship);
        if (live == null) {
            return;
        }
        ShipYard.Box box = ship.box();
        V3 center = new V3(box.minX() + box.sizeX() / 2.0, box.minY() + box.sizeY() / 2.0, box.minZ() + box.sizeZ() / 2.0);
        V3 local = new V3(player.getX(), player.getY(), player.getZ()).minus(center);
        ShipFlight.State s = live.state();
        Quaterniond q = ShipFlight.yardAttitude(s.attitude(), live.arrangement().bow());
        V3 offset = EvaFrame.toInertial(q, local);
        V3 r = s.orbit().r().plus(offset);
        V3 v = EvaFrame.toInertialVelocity(s.orbit().v(), s.spin(), offset, q, new V3(dv.x, dv.y, dv.z));
        double clock = live.clockAfterStep();
        FrameBridge.Local l = FrameBridge.toSpaceDimension(s.orbit().body(), clock, live.rate(), r, v);
        teleport(server, player, space, l.x(), l.y(), l.z(), l.vx(), l.vy(), l.vz());
        SpaceHorizons.LOGGER.info("[eva] {} saiu para o espaço a {} blocos da nave {}", player.getGameProfile().name(),
                String.format(java.util.Locale.ROOT, "%.1f", gap), ship.id());
    }

    /** No espaço, a menos de {@link EvaZones#RETURN_RADIUS} de uma nave que voa: volta ao estaleiro, no ponto equivalente. */
    static void toYard(MinecraftServer server, ServerPlayer player, ServerLevel yard, Vec3 dv) {
        Vec3 p = player.position();
        FrameBridge.Local here = new FrameBridge.Local(p.x, p.y, p.z, dv.x, dv.y, dv.z);
        for (ShipRecord ship : ShipRegistry.get(server).all()) {
            ShipFlightTicker.Live live = flying(ship);
            if (live == null) {
                continue;
            }
            ShipFlight.State s = live.state();
            FlightState f = FrameBridge.fromSpaceDimension(s.orbit().body(), live.clockAfterStep(), live.rate(), here, 0.0);
            V3 rel = f.r().minus(s.orbit().r());
            Quaterniond q = ShipFlight.yardAttitude(s.attitude(), live.arrangement().bow());
            V3 offset = EvaFrame.toLocal(q, rel);
            ShipYard.Box box = ship.box();
            V3 center = new V3(box.minX() + box.sizeX() / 2.0, box.minY() + box.sizeY() / 2.0, box.minZ() + box.sizeZ() / 2.0);
            V3 point = center.plus(offset);
            if (!EvaZones.shouldReturn(EvaZones.distanceToBox(box, point.x(), point.y(), point.z()))) {
                continue;
            }
            V3 relVel = EvaFrame.toLocalVelocity(s.orbit().v(), s.spin(), rel, q, f.v());
            ShipChunkTickets.hold(yard, ship, yard.getGameTime());
            yard.getChunk(BlockPos.containing(point.x(), point.y(), point.z()));
            teleport(server, player, yard, point.x(), point.y(), point.z(), relVel.x(), relVel.y(), relVel.z());
            SpaceHorizons.LOGGER.info("[eva] {} voltou ao estaleiro, perto da nave {}", player.getGameProfile().name(), ship.id());
            return;
        }
    }

    /** A nave do registro que voa agora, ou null (sem voo, ou a descida já começou). */
    private static ShipFlightTicker.@Nullable Live flying(ShipRecord ship) {
        ShipFlightTicker.Live live = ShipFlightTicker.live(ship.id());
        if (live == null || Double.isNaN(live.clockAfterStep()) || live.descending()) {
            return null;
        }
        return live;
    }

    /**
     * Teleporte sem tela de carregamento (o mesmo aviso de {@link TravelTransfers#transfer}), com a velocidade do destino: o servidor a guarda
     * como leitura de partida e a manda ao cliente, que a usa como velocidade inicial do jato.
     */
    private static void teleport(MinecraftServer server, ServerPlayer player, ServerLevel level, double x, double y, double z, double vx, double vy,
            double vz) {
        PacketDistributor.sendToPlayer(player, new TravelTransferPayload(x, y, z, player.getYRot(), player.getXRot()));
        PacketDistributor.sendToPlayer(player, new EvaSetup.EvaVelocityPayload(vx, vy, vz));
        player.teleport(new TeleportTransition(level, new Vec3(x, y, z), new Vec3(vx, vy, vz), player.getYRot(), player.getXRot(),
                TeleportTransition.DO_NOTHING));
        LAST_POS.put(player.getUUID(), new Vec3(x, y, z));
        LAST_TRANSFER.put(player.getUUID(), server.getTickCount());
    }
}
