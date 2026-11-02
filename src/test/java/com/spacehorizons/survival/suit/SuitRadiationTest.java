package com.spacehorizons.survival.suit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.SolarSystem;

/** As regras puras da radiação (F5 dos planetas distantes, D11) e os níveis por corpo da tabela 3.9 do plano. */
class SuitRadiationTest {
    private static final SuitPieces HALF = new SuitPieces(true, true, false, false);

    @Test
    void osPesosDasPecasSomamUm() {
        assertEquals(1.0, SuitRadiation.weight(SuitPieces.FULL), 1.0e-9);
        assertEquals(0.0, SuitRadiation.weight(SuitPieces.NONE), 1.0e-9);
        assertEquals(0.55, SuitRadiation.weight(HALF), 1.0e-9);
    }

    @Test
    void aBlindagemSoma_osPesosDeCadaTipoDePeca() {
        assertEquals(0.0, SuitRadiation.protection(SuitPieces.NONE, SuitPieces.NONE), 1.0e-9);
        assertEquals(SuitRadiation.SPACE_SUIT_PROTECTION, SuitRadiation.protection(SuitPieces.FULL, SuitPieces.NONE), 1.0e-9);
        assertEquals(SuitRadiation.RADIATION_SUIT_PROTECTION, SuitRadiation.protection(SuitPieces.FULL, SuitPieces.FULL), 1.0e-9);
        // capacete e peitoral de radiação sobre calças e botas do traje espacial: 0,55 x 3 + 0,45 x 1
        assertEquals(0.55 * 3.0 + 0.45 * 1.0, SuitRadiation.protection(SuitPieces.FULL, HALF), 1.0e-9);
    }

    @Test
    void oTrajeCompletoCobreOsNiveisDaTabela() {
        double space = SuitRadiation.protection(SuitPieces.FULL, SuitPieces.NONE);
        double radiation = SuitRadiation.protection(SuitPieces.FULL, SuitPieces.FULL);
        // baixa (Calisto): o traje espacial basta
        assertEquals(0.0, SuitRadiation.effective(1.0, space, false), 1.0e-9);
        // média (Ganimedes): o traje espacial deixa 1; o de radiação zera
        assertEquals(1.0, SuitRadiation.effective(2.0, space, false), 1.0e-9);
        assertEquals(0.0, SuitRadiation.effective(2.0, radiation, false), 1.0e-9);
        // alta (Io, Europa): o traje de radiação zera, o espacial deixa 2
        assertEquals(0.0, SuitRadiation.effective(3.0, radiation, false), 1.0e-9);
        assertEquals(2.0, SuitRadiation.effective(3.0, space, false), 1.0e-9);
        // muito alta (órbita de Júpiter): o traje de radiação deixa 1; só o abrigo zera
        assertEquals(1.0, SuitRadiation.effective(4.0, radiation, false), 1.0e-9);
        assertEquals(0.0, SuitRadiation.effective(4.0, radiation, true), 1.0e-9);
        assertEquals(0.0, SuitRadiation.effective(0.0, 0.0, false), 1.0e-9, "sem radiação, nada");
    }

    @Test
    void oDanoVemDeQuemEstaExpostoEFicaMaisRapidoComAsobra() {
        assertTrue(SuitRadiation.exposed(true, false, 1.0));
        assertFalse(SuitRadiation.exposed(false, false, 1.0), "regra de jogo desligada");
        assertFalse(SuitRadiation.exposed(true, true, 1.0), "criativo ou espectador");
        assertFalse(SuitRadiation.exposed(true, false, 0.0), "sem sobra");
        assertEquals(80, SuitRadiation.intervalTicks(1.0));
        assertEquals(40, SuitRadiation.intervalTicks(2.0));
        assertEquals(20, SuitRadiation.intervalTicks(4.0));
        assertEquals(20, SuitRadiation.intervalTicks(8.0), "no mínimo 20 ticks");
        assertEquals(SuitRadiation.DAMAGE, SuitRadiation.damageAt(1.0, 160));
        assertEquals(0.0F, SuitRadiation.damageAt(1.0, 161));
        assertEquals(0.0F, SuitRadiation.damageAt(0.0, 160));
    }

    @Test
    void osNiveisPorCorpoSaemDosJsonEDaTabela() {
        assertEquals(3.0, RadiationField.surfaceLevel(Planets.IO), "Io: alta");
        assertEquals(3.0, RadiationField.surfaceLevel(Planets.EUROPA), "Europa: alta");
        assertEquals(2.0, RadiationField.surfaceLevel(Planets.GANYMEDE), "Ganimedes: média");
        assertEquals(1.0, RadiationField.surfaceLevel(Planets.CALLISTO), "Calisto: baixa");
        for (var planet : new com.spacehorizons.planet.PlanetDefinition[] {Planets.EARTH, Planets.MOON, Planets.MARS, Planets.VENUS, Planets.MERCURY, Planets.CERES}) {
            assertEquals(0.0, RadiationField.surfaceLevel(planet), planet.id() + " sem radiação");
        }
    }

    @Test
    void aOrbitaDeJupiterEMuitoAltaECaiComADistancia() {
        assertEquals(4.0, RadiationField.levelAround(SolarSystem.JUPITER, 313_000.0 + 5_000.0), "órbita baixa: muito alta");
        assertEquals(4.0, RadiationField.levelAround(SolarSystem.JUPITER, RadiationField.JUPITER_BELT_RADIUS), 1.0e-9);
        assertEquals(1.0, RadiationField.levelAround(SolarSystem.JUPITER, 2.0 * RadiationField.JUPITER_BELT_RADIUS), 1.0e-9, "o dobro da distância: 1/4");
        assertEquals(3.0, RadiationField.levelAround(SolarSystem.IO, 40_000.0), "dentro da esfera de Io vale o nível de Io");
        assertEquals(0.0, RadiationField.levelAround(SolarSystem.EARTH, 6_000.0));
    }

    @Test
    void aTemperaturaPorCorpoSegueATabela() {
        assertEquals(-150.0, Planets.spec(Planets.IO).temperature().orElseThrow().day());
        assertEquals(-160.0, Planets.spec(Planets.EUROPA).temperature().orElseThrow().day());
        assertEquals(-160.0, Planets.spec(Planets.GANYMEDE).temperature().orElseThrow().day());
        assertEquals(-190.0, Planets.spec(Planets.CALLISTO).temperature().orElseThrow().day());
        assertEquals(-100.0, Planets.spec(Planets.CERES).temperature().orElseThrow().day());
        // os frios não fazem o calor ferir (o corte é 60 °C); o frio do vácuo é do traje completo
        for (var planet : new com.spacehorizons.planet.PlanetDefinition[] {Planets.IO, Planets.EUROPA, Planets.GANYMEDE, Planets.CALLISTO, Planets.CERES}) {
            assertTrue(Planets.spec(planet).temperature().orElseThrow().day() < SuitHeat.DANGER_CELSIUS);
        }
    }

    @Test
    void soIoTemCalorGeotermico() {
        assertEquals(1.0, Planets.spec(Planets.IO).geothermal());
        for (var planet : new com.spacehorizons.planet.PlanetDefinition[] {Planets.EARTH, Planets.MOON, Planets.MARS, Planets.VENUS, Planets.MERCURY,
                Planets.EUROPA, Planets.GANYMEDE, Planets.CALLISTO, Planets.CERES}) {
            assertEquals(0.0, Planets.spec(planet).geothermal(), planet.id().toString());
        }
    }
}
