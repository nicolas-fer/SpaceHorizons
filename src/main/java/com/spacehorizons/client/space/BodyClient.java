package com.spacehorizons.client.space;

import com.spacehorizons.planet.Planets;

import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.jspecify.annotations.Nullable;

/**
 * Entrada dos corpos no céu (BodyRenderer) e da supressão da lua vanilla. Ligada por AtmosphereClient.init, então
 * não precisa de chamada própria em SpaceHorizonsClient.
 */
public final class BodyClient {
    private BodyClient() {
    }

    /** Liga o diagnóstico do céu (só os autotestes ligam): guarda as vistas e o centro da Terra de cada quadro. */
    public static volatile boolean diagOn;

    /** Diagnóstico do autoteste: maior desvio entre as vistas (corpos x estágio) desde o último {@link #diagResetLayerDiff}, medido a cada quadro. */
    public static double diagMaxLayerDiff() {
        return BodyRenderer.diagMaxLayerDiff;
    }

    public static void diagResetLayerDiff() {
        BodyRenderer.diagMaxLayerDiff = 0.0;
    }

    /** Diagnóstico do autoteste: a vista do estágio (com o balanço de andar), a do halo e do céu, ou null. */
    public static double @Nullable [] diagStageView() {
        return BodyRenderer.diagStageView;
    }

    /** Diagnóstico do autoteste (céu da nave): matriz de vista do último quadro (ordem de linhas), ou null. */
    public static double @Nullable [] diagView() {
        return BodyRenderer.diagView;
    }

    /** Diagnóstico do autoteste: o relógio do céu usado no último quadro. */
    public static double diagClock() {
        return BodyRenderer.diagClock;
    }

    /** Diagnóstico do autoteste: escala X e Y da projeção do último quadro. */
    public static double diagM00() {
        return BodyRenderer.diagM00;
    }

    public static double diagM11() {
        return BodyRenderer.diagM11;
    }

    /** Diagnóstico do autoteste: centro da Terra desenhada no último quadro em NDC (x, y), ou null se não foi desenhada. */
    public static double @Nullable [] diagEarthNdc() {
        return BodyRenderer.diagEarthNdc;
    }

    /** Diagnóstico do autoteste: quadros dos corpos no céu desenhados até agora. */
    public static long diagFrames() {
        return BodyRenderer.diagFrames;
    }

    /** Diagnóstico do autoteste: quantas vezes o conjunto de corpos desenhados mudou de um quadro para o seguinte (o "pisca"). */
    /** Só autoteste: liga e desliga a calota de detalhe sobre a esfera ({@link BodyCap}). */
    public static void setCapEnabled(boolean on) {
        BodyCap.enabled = on;
    }

    /** Só autoteste: quantos bytes as esferas dos corpos ocupam na GPU. */
    public static long sphereBytes() {
        return BodyRenderer.diagSphereBytes;
    }

    public static long diagFlips() {
        return BodyRenderer.diagFlips;
    }

    /** Diagnóstico do autoteste: máscara dos corpos desenhados no último quadro (um bit por corpo de {@code SolarSystem.BODIES}). */
    public static int diagMask() {
        return BodyRenderer.diagMask;
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(BodyPipelines::register);
        // prioridade alta: os corpos vão ao fundo, ANTES do limbo e da malha orbital do planeta atual, que cobrem o que está atrás
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BodyClient::onAfterSky);
        NeoForge.EVENT_BUS.addListener(BodyClient::onExtractRenderState);
        NeoForge.EVENT_BUS.addListener(BodyClient::onLoggingOut);
        // o céu de dentro da dimensão de espaço aberto (sol, estrelas, sem lua do vanilla, sem névoa)
        SpaceSkyClient.init();
    }

    private static void onAfterSky(RenderLevelStageEvent.AfterSky event) {
        BodyRenderer.INSTANCE.render(event.getLevelRenderState(), event.getModelViewMatrix());
        // as outras naves e foguetes por cima dos corpos (fase 2d das naves)
        VesselRenderer.INSTANCE.render(event.getLevelRenderState(), event.getModelViewMatrix());
    }

    /**
     * Esconde a lua vanilla (textura PNG) nos planetas do mod: a Lua de verdade é a esfera do BodyRenderer. O céu
     * vanilla desenha a lua a moonAngle graus da órbita do sol; π a põe direto no nadir (0, -1, 0), onde o chão do
     * planeta sempre a cobre. O sol fica como está.
     */
    private static void onExtractRenderState(ExtractLevelRenderStateEvent event) {
        SkyRenderState sky = event.getRenderState().skyRenderState;
        boolean planetSky = sky.skybox == DimensionType.Skybox.OVERWORLD && Planets.forLevel(event.getLevel()).isPresent();
        SpaceSun.setOnPlanet(planetSky);
        if (!planetSky) {
            return;
        }
        sky.moonAngle = (float) Math.PI;
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        BodyRenderer.INSTANCE.reset();
        VesselRenderer.INSTANCE.reset();
        SunDisc.reset();
        SpaceSun.reset();
        SkyAttitude.reset();
    }
}
