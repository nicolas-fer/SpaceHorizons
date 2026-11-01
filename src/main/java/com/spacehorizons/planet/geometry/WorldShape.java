package com.spacehorizons.planet.geometry;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.Identifier;

/**
 * A forma dos planetas de UM mundo (F4 de {@code docs/PLANO_CUBO_ESFERA.md}): cilindro (o legado, como era antes do cubo) ou
 * cubo-esfera. Um mundo tem uma forma só, escolhida na criação pelo world preset: no preset do cubo as dimensões usam os tipos
 * {@code spacehorizons:<corpo>_cube}, no legado os tipos de sempre ({@code spacehorizons:earth}, ...).
 *
 * <p>{@link #current()} é o estado da sessão (estático): o servidor o define ao iniciar, pelo tipo de dimensão do Overworld
 * ({@link #ofDimensionType}), e manda o valor ao cliente no login (a sessão do cliente pode abrir já no espaço, que não diz a forma).
 * Os geradores de chunks não dependem dele: carregam a forma no próprio JSON ({@code "geometry"}), porque geram antes do
 * servidor anunciar o início. Os testes que não definem nada ficam no cilindro.
 */
public enum WorldShape {
    CYLINDER,
    CUBE;

    public static final Codec<WorldShape> CODEC = Codec.STRING.comapFlatMap(text -> {
        try {
            return DataResult.success(valueOf(text.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "geometria desconhecida: " + text + " (cylinder ou cube)");
        }
    }, shape -> shape.name().toLowerCase(Locale.ROOT));

    /** Sufixo dos tipos de dimensão do cubo ({@code earth_cube}). */
    public static final String CUBE_SUFFIX = "_cube";

    private static volatile WorldShape current = CYLINDER;

    /** A forma da sessão. */
    public static WorldShape current() {
        return current;
    }

    /** Define a forma da sessão (servidor ao iniciar, cliente no login). Idempotente. */
    public static void set(WorldShape shape) {
        current = shape;
    }

    /** Volta ao cilindro (saída do mundo; também o estado dos testes). */
    public static void reset() {
        current = CYLINDER;
    }

    /** A forma que um tipo de dimensão pede: {@code *_cube} é o cubo, qualquer outro o cilindro. */
    public static WorldShape ofDimensionType(Identifier type) {
        return type.getPath().endsWith(CUBE_SUFFIX) ? CUBE : CYLINDER;
    }

    public boolean isCube() {
        return this == CUBE;
    }
}
