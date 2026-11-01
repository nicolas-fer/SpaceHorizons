package com.spacehorizons.network;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.geometry.WorldShape;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A forma dos planetas do mundo (cilindro ou cubo-esfera), enviada do servidor ao cliente no login: o cliente pode abrir já na
 * dimensão de espaço, cujo tipo não diz a forma. Ver {@link WorldShape}.
 */
public record WorldShapePayload(String shape) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<WorldShapePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "world_shape"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, WorldShapePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, WorldShapePayload::shape,
            WorldShapePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
