package com.spacehorizons.client.planetmesh.dh;

import java.util.concurrent.atomic.AtomicLong;

import com.spacehorizons.planet.Planets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Onde acaba o dado que chegou, o DH fecha a coluna com uma parede até o fundo dela. A malha orbital é desenhada antes do DH, com profundidade só dela, então essa parede aparece inteira por cima, embora quase toda
 * esteja abaixo da superfície da malha, e o trecho do DH parece uma laje apoiada sobre o planeta (o desnível de verdade é de 3 blocos). Num planeta a malha cobre o que fica além da borda, então a parede não faz falta.
 * Fora dos planetas não há malha: ali a parede continua.
 *
 * <p>Chamado pelas threads de montagem de buffers do DH. {@code SH_DHWALLS=1} mantém as paredes, para comparar em autoteste.
 */
public final class DhEdgeWalls {
    private static final boolean KEEP_ALWAYS = System.getenv("SH_DHWALLS") != null;
    /** Faces de parede que o DH pediu e foram cortadas (diagnóstico do autoteste). */
    public static final AtomicLong HIDDEN = new AtomicLong();
    /** Faces de parede que o DH pediu e foram mantidas (diagnóstico do autoteste). */
    public static final AtomicLong KEPT = new AtomicLong();

    private DhEdgeWalls() {
    }

    /** O DH deve desenhar esta parede? */
    public static boolean keep() {
        ClientLevel level = Minecraft.getInstance().level;
        boolean keep = KEEP_ALWAYS || level == null || Planets.forLevel(level).isEmpty();
        (keep ? KEPT : HIDDEN).incrementAndGet();
        return keep;
    }
}
