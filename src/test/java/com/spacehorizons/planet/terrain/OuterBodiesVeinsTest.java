package com.spacehorizons.planet.terrain;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.spec.OreVeinSpec;

/** F5 dos planetas distantes: os veios de cada corpo aparecem de verdade numa amostra do subsolo (nem raros demais, nem a rocha toda). */
class OuterBodiesVeinsTest {
    private static int[] count(PlanetDefinition planet) {
        var specs = Planets.spec(planet).ores();
        OreVeins veins = new OreVeins(planet, specs);
        int[] hits = new int[specs.size()];
        int total = 0;
        for (int x = 0; x < 192; x++) {
            for (int z = 0; z < 192; z++) {
                for (int y = veins.minY(); y <= veins.maxY(); y += 2) {
                    int v = veins.veinAt(x * 2, y, z * 2);
                    if (v >= 0) {
                        hits[v]++;
                    }
                    total++;
                }
            }
        }
        System.out.println("VEIOS " + planet.id() + " " + java.util.Arrays.toString(hits) + " de " + total);
        return hits;
    }

    @Test
    void cadaVeioDeCadaCorpoExternoApareceNaAmostra() {
        for (PlanetDefinition planet : new PlanetDefinition[] {Planets.VENUS, Planets.MERCURY, Planets.IO, Planets.EUROPA, Planets.GANYMEDE,
                Planets.CALLISTO, Planets.CERES}) {
            int[] hits = count(planet);
            var specs = Planets.spec(planet).ores();
            for (int i = 0; i < hits.length; i++) {
                OreVeinSpec spec = specs.get(i);
                assertTrue(hits[i] > 0, planet.id() + " nenhum bloco do veio " + spec.block().get(0) + " na amostra");
            }
        }
    }
}
