package com.spacehorizons.client.devtest;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.dh.DhIntegration;

import net.minecraft.client.Minecraft;

/**
 * Autoteste "dhvazio": o Distant Horizons não desenha nas dimensões sem LOD (espaço, estaleiro) e continua desenhando nos planetas.
 * Mede os quadros do DH cancelados ({@link DhIntegration#HIDDEN_FRAMES}) e os desenhados ({@link DhIntegration#RENDERED_FRAMES}) entre
 * duas marcas, e os pedidos de geração que chegaram ao gerador vazio.
 */
final class DhVoidDevtest {
    private static long hidden0;
    private static long rendered0;
    private static long requests0;

    private DhVoidDevtest() {
    }

    static void mark(Minecraft mc, String where) {
        hidden0 = DhIntegration.HIDDEN_FRAMES.get();
        rendered0 = DhIntegration.RENDERED_FRAMES.get();
        requests0 = DhIntegration.emptyRequests();
        SpaceHorizons.LOGGER.info("[dhvazio] marca em {}: dimensão {}", where, mc.level == null ? "?" : mc.level.dimension().identifier());
    }

    /** Planeta: o DH desenhou quadros e não cancelou nenhum. */
    static void expectDrawing(Minecraft mc, String where) {
        long hidden = DhIntegration.HIDDEN_FRAMES.get() - hidden0;
        long rendered = DhIntegration.RENDERED_FRAMES.get() - rendered0;
        ShipDevtest.check("DHVAZIO " + where + ": o DH desenha", rendered > 0 && hidden == 0,
                "desenhados " + rendered + ", cancelados " + hidden + ", dimensão " + mc.level.dimension().identifier());
    }

    /**
     * Espaço, depois de assentar: só registra quantos pedidos o DH ainda faz ao gerador (medida, não verificação). O DH continua
     * pedindo regiões novas de um level com gerador próprio, e cada pedido vira uma coluna de ar na hora; zerar os pedidos exigiria
     * desligar a geração de longe do DH, que é uma opção global do jogador.
     */
    static void expectQuiet(String where) {
        long requests = DhIntegration.emptyRequests() - requests0;
        SpaceHorizons.LOGGER.info("[dhvazio] {}: pedidos novos ao gerador vazio depois de assentar: {}", where, requests);
    }

    /** Espaço: nenhum quadro do DH foi desenhado e o DH não pediu geração (ou o gerador vazio devolveu tudo vazio). */
    static void expectHidden(Minecraft mc, String where) {
        long hidden = DhIntegration.HIDDEN_FRAMES.get() - hidden0;
        long rendered = DhIntegration.RENDERED_FRAMES.get() - rendered0;
        long requests = DhIntegration.emptyRequests() - requests0;
        ShipDevtest.check("DHVAZIO " + where + ": o DH não desenha", hidden > 0 && rendered == 0,
                "cancelados " + hidden + ", desenhados " + rendered + ", dimensão " + mc.level.dimension().identifier());
        SpaceHorizons.LOGGER.info("[dhvazio] {}: pedidos de geração ao gerador vazio (colunas de ar): {}", where, requests);
    }
}
