package com.spacehorizons.content;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.spec.OreVeinSpec;

import net.minecraft.resources.Identifier;

/** F5 dos planetas distantes: todo minério que um planeta cita existe como bloco do mod, e cada corpo tem o recurso que a seção 3.8 do plano pede. */
class PlanetOreContentTest {
    /** Corpo → o bloco de minério do mod que ele precisa ter entre os veios (o primeiro da lista de reserva). */
    private static final Map<PlanetDefinition, List<String>> EXPECTED = Map.of(
            Planets.VENUS, List.of(ContentIds.SULFUR_ORE, ContentIds.NIOBIUM_ORE),
            Planets.MERCURY, List.of(ContentIds.MERCURY_THORIUM_ORE),
            Planets.IO, List.of(ContentIds.SULFUR_ORE),
            Planets.EUROPA, List.of(ContentIds.ICE_DEPOSIT),
            Planets.GANYMEDE, List.of(ContentIds.ICE_DEPOSIT, ContentIds.AMMONIA_ICE_ORE),
            Planets.CALLISTO, List.of(ContentIds.DARK_GRAY_ROCK_ICE_DEPOSIT),
            Planets.CERES, List.of(ContentIds.CARBON_ROCK_ICE_DEPOSIT, ContentIds.SALT_DEPOSIT),
            Planets.MARS, List.of(ContentIds.MARS_TITANIUM_ORE),
            Planets.MOON, List.of(ContentIds.LUNAR_ICE_ORE));

    @Test
    void todoMinerioDoModCitadoPeloPlanetaExiste() {
        List<String> problemas = new ArrayList<>();
        for (PlanetDefinition planet : Planets.ALL) {
            for (OreVeinSpec ore : Planets.spec(planet).ores()) {
                Identifier first = ore.block().get(0);
                if (first.getNamespace().equals("spacehorizons") && !ContentIds.BLOCKS.contains(first.getPath())) {
                    problemas.add(planet.id() + " cita " + first + " que não é um bloco do mod");
                }
            }
        }
        assertTrue(problemas.isEmpty(), String.join("\n", problemas));
    }

    @Test
    void cadaCorpoTemOsRecursosDaSecao38() {
        for (Map.Entry<PlanetDefinition, List<String>> e : EXPECTED.entrySet()) {
            List<String> have = Planets.spec(e.getKey()).ores().stream().map(o -> o.block().get(0).getPath()).toList();
            for (String block : e.getValue()) {
                assertTrue(have.contains(block), e.getKey().id() + " sem o veio de " + block + " (tem " + have + ")");
            }
        }
    }

    @Test
    void osSaltsDosVeiosDeUmMesmoPlanetaSaoDistintos() {
        for (PlanetDefinition planet : Planets.ALL) {
            List<Integer> salts = Planets.spec(planet).ores().stream().map(OreVeinSpec::salt).toList();
            assertTrue(salts.stream().distinct().count() == salts.size(), planet.id() + " repete o salt de veio: " + salts);
        }
    }
}
