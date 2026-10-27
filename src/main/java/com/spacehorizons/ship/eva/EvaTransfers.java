package com.spacehorizons.ship.eva;

import java.util.Locale;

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
 * {@link FrameBridge} para a dimensão); e volta ao estaleiro ao se aproximar a menos de {@link EvaZones#RADIUS} de uma nave que voa. As duas
 * contas são inversas: ir e voltar sem mexer no jogador devolve o mesmo ponto e a mesma velocidade relativa à nave.
 *
 * <p>A nave precisa estar voando ({@link ShipFlightTicker#live}) para a correia saber onde ela está no espaço. Sem voo, o jogador não sai.
 */
public final class EvaTransfers {
    private EvaTransfers() {
    }

    /** A cada tick do servidor: confere cada jogador no estaleiro (saída) e no espaço aberto (volta). */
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
            try {
                if (ShipYard.is(player.level())) {
                    toSpace(server, player, space);
                } else if (SpaceDimension.is(player.level())) {
                    toYard(server, player, yard);
                }
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error("[eva] a correia do jogador {} falhou neste tick", player.getGameProfile().name(), e);
            }
        }
    }

    /** No estaleiro, a mais de {@link EvaZones#RADIUS} de toda caixa: vai para o espaço, na posição e velocidade da nave dele. */
    static void toSpace(MinecraftServer server, ServerPlayer player, ServerLevel space) {
        ShipRecord ship = ShipRegistry.get(server).atPosition(player.getX(), player.getZ());
        if (ship == null) {
            return;
        }
        double gap = EvaZones.distanceToBox(ship.box(), player.getX(), player.getY(), player.getZ());
        if (gap <= EvaZones.RADIUS) {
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
        Vec3 dv = player.getDeltaMovement();
        V3 v = EvaFrame.toInertialVelocity(s.orbit().v(), s.spin(), offset, q, new V3(dv.x, dv.y, dv.z));
        double clock = live.clockAfterStep();
        FrameBridge.Local l = FrameBridge.toSpaceDimension(s.orbit().body(), clock, live.rate(), r, v);
        SpaceHorizons.LOGGER.info("[eva] DEBUG saida: yard={} vel={} espaco=({}, {}, {}) velEsp=({}, {}, {})", player.position(), dv,
                l.x(), l.y(), l.z(), l.vx(), l.vy(), l.vz());
        teleport(player, space, l.x(), l.y(), l.z(), l.vx(), l.vy(), l.vz());
        SpaceHorizons.LOGGER.info("[eva] {} saiu para o espaço a {} blocos da nave {}", player.getGameProfile().name(),
                String.format(Locale.ROOT, "%.1f", gap), ship.id());
    }

    /** No espaço, perto de uma nave que voa (a menos de {@link EvaZones#RADIUS} da caixa dela): volta ao estaleiro, no ponto equivalente. */
    static void toYard(MinecraftServer server, ServerPlayer player, ServerLevel yard) {
        Vec3 p = player.position();
        Vec3 dv = player.getDeltaMovement();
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
            if (EvaZones.distanceToBox(box, point.x(), point.y(), point.z()) > EvaZones.RADIUS) {
                continue;
            }
            V3 relVel = EvaFrame.toLocalVelocity(s.orbit().v(), s.spin(), rel, q, f.v());
            SpaceHorizons.LOGGER.info("[eva] DEBUG volta: ponto={} dist={} velRel={}", point, EvaZones.distanceToBox(box, point.x(), point.y(), point.z()), relVel);
            ShipChunkTickets.hold(yard, ship, yard.getGameTime());
            yard.getChunk(BlockPos.containing(point.x(), point.y(), point.z()));
            teleport(player, yard, point.x(), point.y(), point.z(), relVel.x(), relVel.y(), relVel.z());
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

    /** Teleporte sem tela de carregamento (o mesmo aviso de {@link TravelTransfers#transfer}), com a velocidade do destino. */
    private static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, double vx, double vy, double vz) {
        PacketDistributor.sendToPlayer(player, new TravelTransferPayload(x, y, z, player.getYRot(), player.getXRot()));
        player.teleport(new TeleportTransition(level, new Vec3(x, y, z), new Vec3(vx, vy, vz), player.getYRot(), player.getXRot(),
                TeleportTransition.DO_NOTHING));
    }
}
