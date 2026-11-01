package com.spacehorizons.planet.spec;

import static com.spacehorizons.planet.spec.SpecCodecs.require;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Temperatura de superfície ({@code "temperature"} no JSON, opcional), em graus Celsius: a do dia e a da noite. É só um registro da
 * F2 dos planetas distantes (Vênus 464 °C o tempo todo; Mercúrio 430 °C de dia e −180 °C à noite): o dano e o traje de temperatura
 * entram na rodada seguinte e leem daqui.
 */
public record ThermalSpec(double day, double night) {
    public static final Codec<ThermalSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("day").forGetter(ThermalSpec::day),
            Codec.DOUBLE.fieldOf("night").forGetter(ThermalSpec::night))
            .apply(i, ThermalSpec::new));

    public ThermalSpec {
        require(day >= night, "temperature.day deve ser maior ou igual a temperature.night: " + day + " / " + night);
        require(night > -273.15 && day < 2_000.0, "temperature fora de (-273,15, 2000) °C: " + night + " / " + day);
    }
}
