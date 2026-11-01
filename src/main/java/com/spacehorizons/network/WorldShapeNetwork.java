package com.spacehorizons.network;

import java.util.Locale;
import java.util.Optional;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.geometry.WorldShape;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Ciclo de vida da {@link WorldShape} do lado do servidor: define a forma ao iniciar o servidor (pelo tipo de dimensão do
 * Overworld, que o preset do mundo escolheu), manda o valor a cada jogador que entra e volta ao cilindro ao parar. O cliente
 * recebe em {@link WorldShapeClient}. Registrada sozinha pelo {@link EventBusSubscriber}.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class WorldShapeNetwork {
    private WorldShapeNetwork() {
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(WorldShapePayload.TYPE, WorldShapePayload.CODEC);
    }

    /** Antes de qualquer nível carregar (a geração do spawn já usa a forma): lê o tipo do Overworld no registro de dimensões. */
    @SubscribeEvent
    static void onServerAboutToStart(ServerAboutToStartEvent event) {
        WorldShape shape = WorldShape.CYLINDER;
        Optional<Holder.Reference<LevelStem>> stem = event.getServer().registryAccess().lookupOrThrow(Registries.LEVEL_STEM)
                .get(LevelStem.OVERWORLD);
        if (stem.isPresent()) {
            Holder<DimensionType> type = stem.get().value().type();
            shape = type.unwrapKey().map(key -> WorldShape.ofDimensionType(key.identifier())).orElse(WorldShape.CYLINDER);
        }
        WorldShape.set(shape);
        SpaceHorizons.LOGGER.info("Forma dos planetas deste mundo: {}", shape.name().toLowerCase(Locale.ROOT));
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        WorldShape.reset();
    }

    @SubscribeEvent
    static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new WorldShapePayload(WorldShape.current().name().toLowerCase(Locale.ROOT)));
        }
    }
}
