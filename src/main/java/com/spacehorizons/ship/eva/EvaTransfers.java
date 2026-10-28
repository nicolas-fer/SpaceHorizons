package com.spacehorizons.ship.eva;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.ship.ShipChunkTickets;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.SpaceDimension;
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
 * A correia da EVA (fase 2c, {@code docs/PLANO_NAVES.md} 3.5) e a ligação do jogador livre à nave ({@link EvaLink}).
 *
 * <ul>
 * <li>Estaleiro → espaço: o jogador a mais de {@link EvaZones#RADIUS} do casco vai ao espaço já LIGADO à nave, com a posição e a velocidade
 * relativas que ele tinha no estaleiro (sem passar por velocidade absoluta).</li>
 * <li>Espaço → estaleiro: a menos de {@link EvaZones#RETURN_RADIUS} do casco, volta com a mesma posição e velocidade relativas.</li>
 * <li>No espaço, dentro de {@link EvaZones#FREE_RADIUS} de uma nave que voa, o jogador fica ligado. A ENTIDADE dele fica na âncora da ligação
 * ({@link EvaLink.Anchor}), mais o relativo andado: não viaja com a nave (ela anda dezenas de blocos por tick na dimensão). A posição VIRTUAL dele
 * é a pose da nave mais a atitude vezes {@code rel} ({@link #virtualPosition}): é ela que o céu, os veículos e a volta usam. O servidor guarda o
 * {@code rel} que o cliente manda (validado por {@link EvaLink#accept}).</li>
 * <li>Solto (fora do raio, ou com a nave parada), o jogador fica parado na posição da entidade, sem a velocidade da órbita: a dimensão não
 * carrega a nave, então a velocidade absoluta dele não tem o que significar.</li>
 * </ul>
 *
 * <p>Entre duas trocas há um intervalo mínimo ({@link EvaZones#MIN_TRANSFER_TICKS}).
 */
public final class EvaTransfers {
    /** Posição do jogador no último tick (para a velocidade do estaleiro, que vem da posição, e não do {@code getDeltaMovement}). */
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    /** Tick do servidor da última troca de cada jogador (para o intervalo mínimo). */
    private static final Map<UUID, Integer> LAST_TRANSFER = new HashMap<>();
    /** Os jogadores ligados a uma nave (no espaço). */
    private static final Map<UUID, Link> LINKS = new HashMap<>();

    /**
     * A ligação de um jogador: a nave, a posição e a velocidade relativas aceitas, a âncora da entidade na dimensão e o tick da última leitura
     * do cliente (a validação conta os ticks desde ela).
     */
    private record Link(int shipId, EvaLink.Rel rel, EvaLink.Anchor anchor, int clientTick) {
    }


    private EvaTransfers() {
    }

    /** O jogador está ligado a uma nave (o servidor põe a posição dele pela pose da nave). Para a rede do movimento: não há pacote de posição. */
    public static boolean linked(ServerPlayer player) {
        return LINKS.containsKey(player.getUUID());
    }

    /** A cada tick do servidor: troca de lugar, ligação e a posição dos ligados. */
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
            // um salto maior que o jato permite num tick é teletransporte (comando), não velocidade: não entra na correia nem na ligação
            if (velocity.length() > EvaJet.MAX_SPEED) {
                velocity = Vec3.ZERO;
            }
            // ligado, o servidor põe a posição (follow) e não recebe a do cliente: um salto aqui é teletransporte (comando, outro sistema). A ligação
            // antiga não vale para o novo lugar: sai, e a correia a refaz pela posição nova no próximo passo.
            if (last != null && LINKS.containsKey(player.getUUID()) && pos.distanceTo(last) > 1.0) {
                SpaceHorizons.LOGGER.info("[eva] {} foi teletransportado enquanto ligado; a ligação à nave sai", player.getGameProfile().name());
                unlink(player);
            }
            if (!inEva(player)) {
                LINKS.remove(player.getUUID());
                continue;
            }
            if (player.getAbilities().flying || player.isSpectator()) {
                if (LINKS.containsKey(player.getUUID())) {
                    unlink(player);
                }
                continue;
            }
            try {
                if (cooling(server, player)) {
                    follow(server, player);
                } else if (ShipYard.is(player.level())) {
                    toSpace(server, player, space, velocity);
                } else if (!toYard(server, player, yard, velocity) && !follow(server, player)) {
                    link(server, player, velocity);
                }
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error("[eva] a correia do jogador {} falhou neste tick", player.getGameProfile().name(), e);
            }
        }
    }

    /**
     * Só a EVA troca de lugar: no estaleiro fora das caixas, ou no espaço aberto. Quem voa no criativo ou é espectador não está em EVA (não
     * tem jato; o voo do vanilla o move) e fica fora da correia e da ligação.
     */
    private static boolean inEva(ServerPlayer player) {
        return ShipYard.is(player.level()) || SpaceDimension.is(player.level());
    }

    /** O jogador trocou de lugar há menos de {@link EvaZones#MIN_TRANSFER_TICKS} ticks. */
    private static boolean cooling(MinecraftServer server, ServerPlayer player) {
        Integer last = LAST_TRANSFER.get(player.getUUID());
        return last != null && server.getTickCount() - last < EvaZones.MIN_TRANSFER_TICKS;
    }

    /** No estaleiro, a mais de {@link EvaZones#RADIUS} de toda caixa: vai para o espaço ligado à nave, com a posição e a velocidade relativas. */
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
        V3 local = new V3(player.getX(), player.getY(), player.getZ()).minus(center(ship));
        EvaLink.Frame frame = EvaLink.Frame.of(live);
        EvaLink.Rel rel = new EvaLink.Rel(local, new V3(dv.x, dv.y, dv.z));
        EvaLink.Anchor anchor = EvaLink.Anchor.of(frame, rel);
        V3 pos = anchor.entity(rel.rel());
        V3 vel = anchor.delta(rel.relVel());
        LINKS.put(player.getUUID(), new Link(ship.id(), rel, anchor, server.getTickCount()));
        teleport(server, player, space, new Vec3(pos.x(), pos.y(), pos.z()), new Vec3(vel.x(), vel.y(), vel.z()),
                new EvaSetup.EvaLinkPayload(true, true, true, frame, rel, anchor));
        SpaceHorizons.LOGGER.info("[eva] {} saiu para o espaço ligado à nave {}, a {} blocos", player.getGameProfile().name(), ship.id(),
                String.format(java.util.Locale.ROOT, "%.1f", gap));
    }

    /**
     * No espaço, a menos de {@link EvaZones#RETURN_RADIUS} de uma nave que voa: volta ao estaleiro. Ligado, usa a posição e a velocidade
     * relativas que guarda; solto, calcula-as pela posição absoluta.
     */
    static boolean toYard(MinecraftServer server, ServerPlayer player, ServerLevel yard, Vec3 dv) {
        Vec3 p = player.position();
        FrameBridge.Local here = new FrameBridge.Local(p.x, p.y, p.z, dv.x, dv.y, dv.z);
        Link link = LINKS.get(player.getUUID());
        for (ShipRecord ship : ShipRegistry.get(server).all()) {
            if (link != null && ship.id() != link.shipId()) {
                continue;
            }
            ShipFlightTicker.Live live = flying(ship);
            if (live == null) {
                continue;
            }
            EvaLink.Frame frame = EvaLink.Frame.of(live);
            EvaLink.Rel rel = link != null ? link.rel() : frame.relative(here);
            V3 point = center(ship).plus(rel.rel());
            ShipYard.Box box = ship.box();
            if (!EvaZones.shouldReturn(EvaZones.distanceToBox(box, point.x(), point.y(), point.z()))) {
                continue;
            }
            ShipChunkTickets.hold(yard, ship, yard.getGameTime());
            yard.getChunk(BlockPos.containing(point.x(), point.y(), point.z()));
            LINKS.remove(player.getUUID());
            teleport(server, player, yard, new Vec3(point.x(), point.y(), point.z()), new Vec3(rel.relVel().x(), rel.relVel().y(), rel.relVel().z()),
                    new EvaSetup.EvaLinkPayload(false, true, false, EvaLink.Frame.NONE, rel, EvaLink.Anchor.NONE));
            SpaceHorizons.LOGGER.info("[eva] {} voltou ao estaleiro, perto da nave {}", player.getGameProfile().name(), ship.id());
            return true;
        }
        return false;
    }

    /**
     * A posição VIRTUAL do jogador ligado, na dimensão de espaço: a pose da nave mais a atitude vezes o relativo. Null se ele não está ligado, ou
     * a nave não voa agora. É ela que o céu e o desenho dos veículos veem (a entidade fica na âncora).
     */
    public static @Nullable V3 virtualPosition(MinecraftServer server, ServerPlayer player) {
        Link link = LINKS.get(player.getUUID());
        if (link == null) {
            return null;
        }
        ShipRecord ship = ShipRegistry.get(server).byId(link.shipId());
        ShipFlightTicker.Live live = ship == null ? null : flying(ship);
        return live == null ? null : EvaLink.Frame.of(live).virtualAt(link.rel().rel());
    }

    /**
     * O jogador ligado a uma nave: confere que ela ainda voa e que ele está no raio, e põe a ENTIDADE dele na âncora mais o relativo guardado
     * (a posição virtual é outra coisa: ver {@link #virtualPosition}). Manda a pose e a âncora ao cliente. Retorna false se não há ligação (ou ela
     * caiu agora).
     */
    static boolean follow(MinecraftServer server, ServerPlayer player) {
        Link link = LINKS.get(player.getUUID());
        if (link == null) {
            return false;
        }
        ShipRecord ship = ShipRegistry.get(server).byId(link.shipId());
        ShipFlightTicker.Live live = ship == null ? null : flying(ship);
        if (live == null || !EvaLink.linkable(link.rel())) {
            SpaceHorizons.LOGGER.info("[eva] {} solto da nave {}: {}, relativo {}", player.getGameProfile().name(), link.shipId(),
                    live == null ? "a nave não voa" : "fora do raio", link.rel().rel());
            unlink(player);
            return false;
        }
        EvaLink.Frame frame = EvaLink.Frame.of(live);
        V3 pos = link.anchor().entity(link.rel().rel());
        player.setPos(pos.x(), pos.y(), pos.z());
        LAST_POS.put(player.getUUID(), new Vec3(pos.x(), pos.y(), pos.z()));
        LINKS.put(player.getUUID(), new Link(link.shipId(), link.rel(), link.anchor(), link.clientTick()));
        PacketDistributor.sendToPlayer(player, new EvaSetup.EvaLinkPayload(true, false, true, frame, link.rel(), link.anchor()));
        return true;
    }

    /** O jogador do espaço entra no raio de uma nave que voa (sem ligação): liga-se a ela, na posição e velocidade que já tem. */
    static void link(MinecraftServer server, ServerPlayer player, Vec3 dv) {
        Vec3 p = player.position();
        FrameBridge.Local here = new FrameBridge.Local(p.x, p.y, p.z, dv.x, dv.y, dv.z);
        for (ShipRecord ship : ShipRegistry.get(server).all()) {
            ShipFlightTicker.Live live = flying(ship);
            if (live == null) {
                continue;
            }
            EvaLink.Frame frame = EvaLink.Frame.of(live);
            EvaLink.Rel rel = frame.relative(here);
            if (!EvaLink.linkable(rel)) {
                continue;
            }
            EvaLink.Anchor anchor = EvaLink.Anchor.of(frame, rel);
            LINKS.put(player.getUUID(), new Link(ship.id(), rel, anchor, server.getTickCount()));
            PacketDistributor.sendToPlayer(player, new EvaSetup.EvaLinkPayload(true, true, true, frame, rel, anchor));
            return;
        }
    }

    /**
     * Solta o jogador da nave: ele fica parado na posição da entidade (a da âncora mais o relativo do último tick), sem a velocidade da órbita (o
     * cliente zera a velocidade ao receber o pacote solto no espaço).
     */
    private static void unlink(ServerPlayer player) {
        LINKS.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player,
                new EvaSetup.EvaLinkPayload(false, false, true, EvaLink.Frame.NONE, EvaLink.Rel.ZERO, EvaLink.Anchor.NONE));
    }

    /**
     * A leitura de relativo que o cliente mandou (já no servidor, na thread principal): confere com {@link EvaLink#accept} contra a última
     * aceita, e guarda. Sem ligação, não faz nada.
     */
    static void receive(ServerPlayer player, EvaLink.Rel next) {
        Link prev = LINKS.get(player.getUUID());
        if (prev == null) {
            return;
        }
        int ticks = player.level().getServer().getTickCount() - prev.clientTick();
        EvaLink.Rel accepted = EvaLink.accept(prev.rel(), next, ticks);
        LINKS.put(player.getUUID(), new Link(prev.shipId(), accepted, prev.anchor(), player.level().getServer().getTickCount()));
    }

    /** O centro da caixa da nave (o ponto de onde o relativo é contado). */
    private static V3 center(ShipRecord ship) {
        ShipYard.Box box = ship.box();
        return new V3(box.minX() + box.sizeX() / 2.0, box.minY() + box.sizeY() / 2.0, box.minZ() + box.sizeZ() / 2.0);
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
     * Teleporte sem tela de carregamento (o mesmo aviso de {@link TravelTransfers#transfer}). O pacote de ligação vai antes: o cliente o aplica
     * só no nível certo, quando a troca de dimensão chegar.
     */
    private static void teleport(MinecraftServer server, ServerPlayer player, ServerLevel level, Vec3 pos, Vec3 vel,
            EvaSetup.EvaLinkPayload link) {
        PacketDistributor.sendToPlayer(player, new TravelTransferPayload(pos.x, pos.y, pos.z, player.getYRot(), player.getXRot()));
        PacketDistributor.sendToPlayer(player, link);
        player.teleport(new TeleportTransition(level, pos, vel, player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
        LAST_POS.put(player.getUUID(), pos);
        LAST_TRANSFER.put(player.getUUID(), server.getTickCount());
    }
}
