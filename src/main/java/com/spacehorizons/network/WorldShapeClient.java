package com.spacehorizons.network;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.geometry.WorldShape;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Cliente da {@link WorldShape}: aceita a forma que o servidor mandou no login e volta ao cilindro ao sair do mundo. */
@EventBusSubscriber(modid = SpaceHorizons.MODID, value = Dist.CLIENT)
public final class WorldShapeClient {
    private WorldShapeClient() {
    }

    @SubscribeEvent
    static void onRegisterHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(WorldShapePayload.TYPE, (payload, context) -> {
            try {
                WorldShape.set(WorldShape.valueOf(payload.shape().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                SpaceHorizons.LOGGER.warn("Forma de mundo desconhecida recebida: {}", payload.shape());
            }
        });
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        WorldShape.reset();
    }
}
