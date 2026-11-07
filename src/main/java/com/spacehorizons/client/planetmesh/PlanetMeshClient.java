package com.spacehorizons.client.planetmesh;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Entrada da malha orbital (o que se vê do planeta além do alcance do DH). Ligar em SpaceHorizonsClient:
 * {@code PlanetMeshClient.init(modEventBus);}
 */
public final class PlanetMeshClient {
    /** Só autoteste: desliga o desenho da malha, para medir o custo dela na mesma cena. */
    public static boolean enabled = true;
    /** Só autoteste: desliga a faixa de LOD. */
    public static boolean bandEnabled = true;

    private PlanetMeshClient() {
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(PlanetMeshPipelines::register);
        modEventBus.addListener(PlanetMeshClient::registerBand);
        // AfterSky: depois do céu e antes do terreno, no mesmo frame graph do vanilla
        NeoForge.EVENT_BUS.addListener(PlanetMeshClient::onAfterSky);
        NeoForge.EVENT_BUS.addListener(PlanetMeshClient::onLoggingOut);
    }

    private static void onAfterSky(RenderLevelStageEvent.AfterSky event) {
        if (enabled) {
            PlanetMeshRenderer.INSTANCE.render(event.getLevelRenderState());
        }
        if (bandEnabled) {
            LodBandRenderer.INSTANCE.render(event.getLevelRenderState());
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PlanetMeshRenderer.INSTANCE.reset();
        LodBandRenderer.INSTANCE.reset();
    }

    private static void registerBand(net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent event) {
        event.registerOptionalPipeline(LodBandRenderer.PIPELINE);
    }

    /** A faixa de LOD cobre o que vem depois dos chunks neste jogo (com o DH instalado, é ele). */
    public static boolean bandActive() {
        return LodBandRenderer.active();
    }

    /** Só autoteste. */
    public static String bandStats() {
        return LodBandRenderer.INSTANCE.stats();
    }
}
