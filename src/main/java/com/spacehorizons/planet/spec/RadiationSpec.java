package com.spacehorizons.planet.spec;

import static com.spacehorizons.planet.spec.SpecCodecs.require;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Radiação ambiente da superfície ({@code "radiation"} no JSON, opcional), na escala de níveis da tabela 3.9 de
 * {@code docs/PLANO_PLANETAS_DISTANTES.md} (F5, D11): 0 nenhuma, 1 baixa (Calisto), 2 média (Ganimedes), 3 alta (Io, Europa), 4 muito alta
 * (a órbita de Júpiter, que não tem JSON). O traje desconta nível por blindagem ({@code SuitRadiation}); o que sobra fere.
 */
public record RadiationSpec(double level) {
    public static final Codec<RadiationSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("level").forGetter(RadiationSpec::level))
            .apply(i, RadiationSpec::new));

    public RadiationSpec {
        require(level >= 0.0 && level <= 8.0, "radiation.level fora de [0, 8]: " + level);
    }
}
