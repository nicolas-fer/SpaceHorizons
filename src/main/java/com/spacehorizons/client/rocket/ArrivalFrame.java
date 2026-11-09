package com.spacehorizons.client.rocket;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;

import net.minecraft.client.Minecraft;

/**
 * O último quadro do mundo, para segurar a imagem na troca de dimensão do foguete ({@link RocketPilot#holdFrameForArrival}). O vanilla limpa o alvo principal
 * no começo de cada quadro, antes do {@code renderLevel}; cancelar o desenho do mundo deixava a tela preta, com só o HUD por cima. Enquanto o jogador pilota,
 * o mundo desenhado (sem o HUD) é copiado aqui no fim de cada {@code renderLevel}; durante a espera, a cópia volta ao alvo principal no lugar do mundo.
 * As duas cópias são de textura para textura na GPU, sem passar pela CPU.
 */
public final class ArrivalFrame {
    private static @Nullable TextureTarget saved;
    /** Quando a cópia foi feita; ela só vale por {@link #MAX_AGE_NANOS} (na travessia o foguete some alguns quadros antes da espera começar). */
    private static long savedNanos;
    private static final long MAX_AGE_NANOS = 1_000_000_000L;

    private ArrivalFrame() {
    }

    /** No fim do {@code renderLevel}: guarda o mundo deste quadro, só enquanto pilota um foguete. */
    public static void save(Minecraft mc) {
        if (!RocketPilot.isPiloting()) {
            return;
        }
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        GpuTexture color = main.getColorTexture();
        if (color == null) {
            return;
        }
        TextureTarget target = saved;
        if (target == null || target.width != main.width || target.height != main.height || target.getColorTexture() == null
                || target.getColorTexture().getFormat() != color.getFormat()) {
            if (target != null) {
                target.destroyBuffers();
            }
            target = new TextureTarget("SpaceHorizons arrival frame", main.width, main.height, color.getFormat(), null);
            saved = target;
        }
        target.copyColorFrom(main);
        savedNanos = System.nanoTime();
    }

    /** No lugar do {@code renderLevel} cancelado: põe de volta o último mundo guardado. Sem cópia válida (ou de outro tamanho), não faz nada. */
    public static void restore(Minecraft mc) {
        TextureTarget target = saved;
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (savedNanos == 0L || System.nanoTime() - savedNanos > MAX_AGE_NANOS || target == null || target.width != main.width || target.height != main.height || main.getColorTexture() == null) {
            return;
        }
        main.copyColorFrom(target);
    }
}
