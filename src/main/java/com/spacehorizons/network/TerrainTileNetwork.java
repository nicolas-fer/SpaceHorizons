package com.spacehorizons.network;

import java.util.List;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.map.TerrainTileService;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Os pacotes da pirâmide de dados do terreno ({@code docs/PLANO_PIRAMIDE_TERRENO.md}). O cliente manda a lista do que quer, em ordem de prioridade, e cada lista substitui a anterior: em voo rápido, o que
 * ficou para trás sai da fila sozinho. O servidor responde um tile por pacote. O handler do cliente fica em {@link TerrainTileClient}.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class TerrainTileNetwork {
    /** No máximo isto de tiles numa lista. */
    public static final int MAX_REQUEST = 64;
    /** Um tile comprimido cabe nisto com folga: 33 x 33 nós, menos de 10 bytes cada antes de comprimir. */
    public static final int MAX_TILE_BYTES = 32_000;

    private TerrainTileNetwork() {
    }

    /** Do cliente ao servidor: os tiles que faltam, do mais importante ao menos. */
    public record Request(String planet, List<Long> keys) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Request> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "terrain_tile_request"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Request::planet,
                ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list(MAX_REQUEST)), Request::keys,
                Request::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Do servidor ao cliente: um tile serializado. */
    public record Tile(String planet, long key, byte[] data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Tile> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "terrain_tile"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, Tile> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Tile::planet,
                ByteBufCodecs.VAR_LONG, Tile::key,
                ByteBufCodecs.byteArray(MAX_TILE_BYTES), Tile::data,
                Tile::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Tile.TYPE, Tile.CODEC);
        registrar.playToServer(Request.TYPE, Request.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                TerrainTileService.request(player, payload.planet(), payload.keys());
            }
        });
    }
}
