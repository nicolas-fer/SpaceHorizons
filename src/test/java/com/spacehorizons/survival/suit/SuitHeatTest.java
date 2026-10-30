package com.spacehorizons.survival.suit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** O calor do traje térmico (F2 dos planetas distantes): temperatura do ambiente pelo sol, quem sofre e quanto dói. */
class SuitHeatTest {
    @Test
    void ambientFollowsTheSunBetweenNightAndDay() {
        assertEquals(430.0, SuitHeat.ambient(430.0, -180.0, 1.0), 1e-9, "sol a pino: a temperatura do dia");
        assertEquals(430.0, SuitHeat.ambient(430.0, -180.0, SuitHeat.SUN_DAY), 1e-9);
        assertEquals(-180.0, SuitHeat.ambient(430.0, -180.0, -0.5), 1e-9, "sol abaixo do horizonte: a da noite");
        assertEquals(-180.0, SuitHeat.ambient(430.0, -180.0, SuitHeat.SUN_NIGHT), 1e-9);
        double mid = SuitHeat.ambient(430.0, -180.0, 0.5 * (SuitHeat.SUN_NIGHT + SuitHeat.SUN_DAY));
        assertEquals(125.0, mid, 1e-9, "no meio da transição, a média");
    }

    @Test
    void venusIsTheSameAllDay() {
        for (double sun : new double[] {-1.0, 0.0, 0.2, 1.0}) {
            assertEquals(464.0, SuitHeat.ambient(464.0, 464.0, sun), 1e-9);
        }
    }

    @Test
    void onlyTheFullThermalSuitProtects() {
        SuitPieces three = new SuitPieces(true, true, true, false);
        assertTrue(SuitHeat.exposed(true, false, false, SuitPieces.NONE, 430.0));
        assertTrue(SuitHeat.exposed(true, false, false, three, 430.0), "uma peça faltando não isola");
        assertFalse(SuitHeat.exposed(true, false, false, SuitPieces.FULL, 430.0), "as quatro peças isolam");
    }

    @Test
    void shelterCreativeRuleOffAndMildWeatherAreSafe() {
        assertFalse(SuitHeat.exposed(true, false, true, SuitPieces.NONE, 464.0), "sala selada");
        assertFalse(SuitHeat.exposed(true, true, false, SuitPieces.NONE, 464.0), "criativo");
        assertFalse(SuitHeat.exposed(false, false, false, SuitPieces.NONE, 464.0), "regra de jogo desligada");
        assertFalse(SuitHeat.exposed(true, false, false, SuitPieces.NONE, -180.0), "a noite de Mercúrio não queima (o frio é do traje)");
        assertFalse(SuitHeat.exposed(true, false, false, SuitPieces.NONE, 20.0), "temperatura amena");
    }

    @Test
    void damageHitsOncePerSecondAndGrowsWithTemperature() {
        assertEquals(0.0F, SuitHeat.damageAt(464.0, 7));
        assertTrue(SuitHeat.damageAt(464.0, 40) > 0.0F);
        assertEquals(0.0F, SuitHeat.damageAt(30.0, 40));
        float hot = SuitHeat.damageAt(464.0, 20);
        float warm = SuitHeat.damageAt(100.0, 20);
        assertTrue(hot > warm, "mais quente, mais dano");
        assertTrue(warm >= SuitHeat.MIN_DAMAGE && hot <= SuitHeat.MAX_DAMAGE);
    }
}
