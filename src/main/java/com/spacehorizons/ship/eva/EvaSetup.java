package com.spacehorizons.ship.eva;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.survival.suit.SuitGear;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A EVA do lado do servidor (fase 2c): o estado de EVA do jogador (no vácuo fora da nave, ou no espaço aberto) e se o jato está
 * disponível (traje completo com oxigênio, ou criativo), sincronizados a ele mesmo para o cliente mover o jogador com inércia; o pacote do
 * jato, que gasta o oxigênio do traje; e a correia de {@link EvaTransfers} a cada tick do servidor.
 *
 * <p>Nada aqui move o jogador: o movimento é do cliente (como no vanilla), com a velocidade inercial que o cliente calcula
 * ({@link EvaClient}). O servidor só confere o que precisa conferir: o oxigênio do jato e a troca de dimensão.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class EvaSetup {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, SpaceHorizons.MODID);

    /** O estado de EVA do jogador. Não vai para o disco; sincronizado só para ele mesmo (o cliente precisa dele para o movimento). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<EvaState>> EVA = ATTACHMENTS.register("eva",
            () -> AttachmentType.builder((Supplier<EvaState>) () -> EvaState.NONE)
                    .sync((holder, to) -> holder == to, EvaState.STREAM_CODEC)
                    .build());

    /** Estado de EVA: {@code eva} = sem ar e sem gravidade (fora da caixa no estaleiro, ou no espaço aberto); {@code jet} = o jato responde. */
    public record EvaState(boolean eva, boolean jet) {
        public static final EvaState NONE = new EvaState(false, false);

        public static final Codec<EvaState> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("eva").forGetter(EvaState::eva),
                Codec.BOOL.fieldOf("jet").forGetter(EvaState::jet)).apply(i, EvaState::new));

        public static final StreamCodec<ByteBuf, EvaState> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, EvaState::eva,
                ByteBufCodecs.BOOL, EvaState::jet,
                EvaState::new);
    }

    /**
     * Pedido do cliente para o servidor a cada tick da EVA: o jato (gasta o oxigênio) e, se o jogador está ligado à nave ({@code linked}), a
     * posição e a velocidade relativas à nave ({@link EvaLink.Rel}). O servidor confere e guarda ({@link EvaTransfers#receive}).
     */
    public record EvaJetPayload(boolean linked, boolean jet, V3 rel, V3 relVel) implements CustomPacketPayload {
        public static final Type<EvaJetPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "eva_jet"));
        public static final StreamCodec<ByteBuf, EvaJetPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.linked());
                    buf.writeBoolean(p.jet());
                    EvaLink.writeV(buf, p.rel());
                    EvaLink.writeV(buf, p.relVel());
                },
                buf -> new EvaJetPayload(buf.readBoolean(), buf.readBoolean(), EvaLink.readV(buf), EvaLink.readV(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Estado da ligação à nave, do servidor para o cliente. {@code linked}: a pose da nave deste tick (o cliente extrapola daí a posição
     * dele); {@code reset}: a posição e a velocidade relativas são as do servidor (entrada, troca de lugar), e não as do cliente; {@code space}:
     * o nível em que vale (o cliente só aplica no nível certo, porque a troca de dimensão chega depois do pacote). {@code anchor}: onde a entidade
     * fica na dimensão ({@link EvaLink.Anchor}); a posição virtual sai da pose e do relativo. Quando não está ligado, a velocidade vai em
     * {@code link.relVel} só no {@code reset} de volta ao estaleiro (ali a nave está parada, então é a velocidade absoluta); solto no espaço, a
     * velocidade é zero.
     */
    public record EvaLinkPayload(boolean linked, boolean reset, boolean space, EvaLink.Frame frame, EvaLink.Rel link, EvaLink.Anchor anchor)
            implements CustomPacketPayload {
        public static final Type<EvaLinkPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "eva_link"));
        public static final StreamCodec<ByteBuf, EvaLinkPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.linked());
                    buf.writeBoolean(p.reset());
                    buf.writeBoolean(p.space());
                    EvaLink.writeFrame(buf, p.frame());
                    EvaLink.writeV(buf, p.link().rel());
                    EvaLink.writeV(buf, p.link().relVel());
                    EvaLink.writeAnchor(buf, p.anchor());
                },
                buf -> new EvaLinkPayload(buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), EvaLink.readFrame(buf),
                        new EvaLink.Rel(EvaLink.readV(buf), EvaLink.readV(buf)), EvaLink.readAnchor(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private EvaSetup() {
    }

    public static void init(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }

    /** O estado de EVA do jogador (o do servidor, ou o sincronizado no cliente). */
    public static EvaState stateOf(ServerPlayer player) {
        return player.getData(EVA);
    }

    /** O jogador está em EVA neste ponto do level: espaço aberto, ou estaleiro fora da caixa de qualquer nave. */
    static boolean inEva(ServerPlayer player) {
        if (SpaceDimension.is(player.level())) {
            return true;
        }
        return ShipYard.is(player.level()) && EvaZones.outsideShips(player.level().getServer(), player.getX(), player.getY(), player.getZ());
    }

    /** O jato responde a este jogador: criativo, ou traje de capacete e peitoral com oxigênio. */
    static boolean jetAvailable(ServerPlayer player) {
        if (player.isCreative()) {
            return true;
        }
        return SuitGear.piecesOf(player).canBreathe() && SuitGear.totalOxygen(player) > 0;
    }

    /** Um tick do jogador no servidor: atualiza o estado de EVA quando muda (é sincronizado, então só grava na mudança). */
    static void updateState(ServerPlayer player) {
        boolean eva = inEva(player);
        EvaState next = new EvaState(eva, eva && jetAvailable(player));
        if (!next.equals(player.getData(EVA))) {
            player.setData(EVA, next);
        }
    }

    /**
     * O pedido do cliente deste tick: guarda a posição relativa (se ligado) e, se o jato foi acionado, gasta o oxigênio do traje (o criativo
     * não gasta). Sem o estado de jato, o gasto é ignorado.
     */
    static void onJet(ServerPlayer player, EvaJetPayload payload) {
        if (payload.linked()) {
            EvaTransfers.receive(player, new EvaLink.Rel(payload.rel(), payload.relVel()));
        }
        if (!payload.jet() || !player.getData(EVA).jet() || player.isCreative() || !inEva(player)) {
            return;
        }
        SuitGear.drawOxygen(player, EvaJet.OXYGEN_PER_TICK);
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(EvaJetPayload.TYPE, EvaJetPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> onJet(player, payload));
            }
        });
        event.registrar("1").playToClient(EvaLinkPayload.TYPE, EvaLinkPayload.CODEC);
    }

    /** Ao entrar no servidor e a cada tick do jogador: o estado de EVA dele. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateState(player);
        }
    }

    /**
     * A correia roda por último no tick: a nave já andou (o {@code ShipFlightTicker} roda no padrão), e a posição do jogador ligado é a da pose
     * desse mesmo tick. Sem a ordem, a leitura da nave e a do jogador saem de ticks diferentes (a nave anda ~80 b/t).
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onServerTick(ServerTickEvent.Post event) {
        EvaTransfers.tick(event.getServer());
    }
}
